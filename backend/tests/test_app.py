"""HTTP-handler tests with a deterministic fake extractor."""

import json
import sys
from pathlib import Path
from types import SimpleNamespace

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "src"))

import app
from gemini_extractor import ExtractionConfigurationError, ProviderUnavailableError
from models import Action, DateKind, GeminiExtraction, TaskType, ToolInput, Weekday


SENT_AT = "2026-11-28T21:00:00+05:00"


class FakeExtractor:
    def __init__(self, tasks):
        self.tasks = tasks

    def extract(self, text, sent_at_iso):
        return GeminiExtraction(tasks=self.tasks)


def event(text, sent_at=SENT_AT):
    return {
        "requestContext": {"http": {"method": "POST", "path": "/extract"}},
        "body": json.dumps({"text": text, "sentAt": sent_at}),
    }


def http_api_v2_event(route_key, path, body=""):
    method = route_key.split(" ", 1)[0]
    return {
        "version": "2.0",
        "routeKey": route_key,
        "rawPath": path,
        "rawQueryString": "",
        "headers": {
            "accept": "application/json",
            "content-type": "application/json",
            "host": "abc123.execute-api.us-east-1.amazonaws.com",
        },
        "requestContext": {
            "accountId": "123456789012",
            "apiId": "abc123",
            "domainName": "abc123.execute-api.us-east-1.amazonaws.com",
            "domainPrefix": "abc123",
            "http": {
                "method": method,
                "path": path,
                "protocol": "HTTP/1.1",
                "sourceIp": "192.0.2.1",
                "userAgent": "pytest",
            },
            "requestId": "test-request",
            "routeKey": route_key,
            "stage": "prod",
            "time": "01/Dec/2026:02:15:00 +0000",
            "timeEpoch": 1796091300000,
        },
        "body": body,
        "isBase64Encoded": False,
    }


def invoke(monkeypatch, extraction):
    monkeypatch.setattr(app, "get_extractor", lambda: extraction)
    result = app.handler(event("Quiz tomorrow"), SimpleNamespace(aws_request_id="test-id"))
    return result["statusCode"], json.loads(result["body"])


def test_http_api_v2_prod_stage_health_route(monkeypatch):
    monkeypatch.setattr(app, "startup_configuration_error", None)
    health_event = http_api_v2_event("GET /health", "/prod/health")

    result = app.handler(health_event, SimpleNamespace(aws_request_id="test-id"))

    assert result["statusCode"] == 200
    assert json.loads(result["body"]) == {"status": "ok"}


def test_http_api_v2_prod_stage_extract_route_uses_route_key(monkeypatch):
    fake = FakeExtractor([
        ToolInput(
            action=Action.CREATE,
            type=TaskType.QUIZ,
            title="Database quiz",
            dateKind=DateKind.TOMORROW,
        )
    ])
    monkeypatch.setattr(app, "get_extractor", lambda: fake)
    api_event = http_api_v2_event(
        "POST /extract",
        "/prod/extract",
        json.dumps({"text": "Quiz tomorrow", "sentAt": SENT_AT}),
    )

    result = app.handler(api_event, SimpleNamespace(aws_request_id="test-id"))

    assert result["statusCode"] == 200
    assert json.loads(result["body"])["tasks"][0]["title"] == "Database quiz"


def test_extract_returns_multiple_independent_deadlines(monkeypatch):
    fake = FakeExtractor([
        ToolInput(
            action=Action.CREATE,
            type=TaskType.QUIZ,
            title="Database quiz",
            dateKind=DateKind.TOMORROW,
        ),
        ToolInput(
            action=Action.CREATE,
            type=TaskType.ASSIGNMENT,
            title="Networks assignment",
            dateKind=DateKind.WEEKDAY,
            weekday=Weekday.FRIDAY,
        ),
    ])

    status, body = invoke(monkeypatch, fake)

    assert status == 200
    assert [task["title"] for task in body["tasks"]] == [
        "Database quiz",
        "Networks assignment",
    ]
    assert [task["dueDate"] for task in body["tasks"]] == [
        "2026-11-29",
        "2026-12-04",
    ]


def test_ambiguous_missing_date_is_never_invented(monkeypatch):
    fake = FakeExtractor([
        ToolInput(
            action=Action.CREATE,
            type=TaskType.ASSIGNMENT,
            title="Database assignment",
            dateKind=DateKind.NONE,
        )
    ])

    status, body = invoke(monkeypatch, fake)

    assert status == 200
    assert body["tasks"][0]["dueDate"] is None
    assert body["tasks"][0]["needsConfirmation"] is True
    assert "MISSING_DATE" in body["tasks"][0]["reasons"]


def test_invalid_request_is_safe_and_does_not_call_provider(monkeypatch):
    def fail_if_called():
        pytest.fail("provider must not be called for invalid requests")

    monkeypatch.setattr(app, "get_extractor", fail_if_called)
    invalid_event = event("   ", "2026-11-28T21:00:00")

    result = app.handler(invalid_event, SimpleNamespace(aws_request_id="test-id"))

    assert result["statusCode"] == 400
    assert json.loads(result["body"]) == {
        "error": "invalid_message",
        "message": "Please check the message and try again.",
    }


def test_oversized_request_is_rejected(monkeypatch):
    large_event = event("x" * 13_000)

    result = app.handler(large_event, SimpleNamespace(aws_request_id="test-id"))

    assert result["statusCode"] == 413


def test_provider_unavailable_returns_retryable_safe_error(monkeypatch):
    class Unavailable:
        def extract(self, text, sent_at_iso):
            raise ProviderUnavailableError("sensitive provider details")

    status, body = invoke(monkeypatch, Unavailable())

    assert status == 503
    assert body["error"] == "ai_provider_unavailable"
    assert "sensitive provider details" not in json.dumps(body)


def test_missing_backend_key_returns_safe_configuration_error(monkeypatch):
    monkeypatch.delenv("GEMINI_API_KEY", raising=False)
    monkeypatch.setenv("AI_PROVIDER", "gemini")
    monkeypatch.setattr(app, "extractor", None)

    result = app.handler(
        event("Quiz tomorrow"),
        SimpleNamespace(aws_request_id="test-id"),
    )

    assert result["statusCode"] == 503
    assert "key" not in json.dumps(json.loads(result["body"])).lower()


def test_health_reports_missing_startup_configuration(monkeypatch):
    monkeypatch.setattr(
        app,
        "startup_configuration_error",
        ExtractionConfigurationError("private configuration detail"),
    )
    health_event = {
        "requestContext": {"http": {"method": "GET", "path": "/health"}},
    }

    result = app.handler(health_event, SimpleNamespace(aws_request_id="test-id"))

    assert result["statusCode"] == 503
    assert json.loads(result["body"]) == {"status": "unavailable"}
