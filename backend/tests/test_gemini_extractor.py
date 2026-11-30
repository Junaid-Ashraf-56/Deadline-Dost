"""Gemini adapter tests using mocked provider responses."""

import json
import sys
from pathlib import Path
from urllib.error import URLError

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "src"))

import gemini_extractor
from gemini_extractor import (
    ExtractionConfigurationError,
    GeminiExtractor,
    InvalidProviderResponseError,
    ProviderUnavailableError,
)


class FakeResponse:
    def __init__(self, value):
        self.value = json.dumps(value).encode("utf-8")

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc_value, traceback):
        return False

    def read(self, size):
        return self.value[:size]


def candidate(text):
    return {
        "candidates": [{
            "content": {"parts": [{"text": json.dumps(text)}]},
        }]
    }


def test_gemini_response_is_validated_and_parsed(monkeypatch):
    monkeypatch.setenv("GEMINI_API_KEY", "test-only-not-a-real-key")
    monkeypatch.setattr(
        gemini_extractor,
        "urlopen",
        lambda request, timeout: FakeResponse(candidate({
            "tasks": [
                {"action": "CREATE", "type": "QUIZ", "dateKind": "TOMORROW"},
                {"action": "CREATE", "type": "ASSIGNMENT", "dateKind": "NONE"},
            ]
        })),
    )

    tasks = GeminiExtractor().extract("Quiz and assignment tomorrow", "2026-11-28T21:00:00+05:00")

    assert [task.action.value for task in tasks.tasks] == ["CREATE", "CREATE"]
    assert tasks.tasks[1].dateKind.value == "NONE"


def test_invalid_provider_payload_is_not_accepted(monkeypatch):
    monkeypatch.setenv("GEMINI_API_KEY", "test-only-not-a-real-key")
    monkeypatch.setattr(gemini_extractor, "urlopen", lambda request, timeout: FakeResponse({}))

    with pytest.raises(InvalidProviderResponseError):
        GeminiExtractor().extract("Quiz tomorrow", "2026-11-28T21:00:00+05:00")


def test_provider_network_error_is_retryable(monkeypatch):
    monkeypatch.setenv("GEMINI_API_KEY", "test-only-not-a-real-key")

    def fail(request, timeout):
        raise URLError("private network diagnostic")

    monkeypatch.setattr(gemini_extractor, "urlopen", fail)

    with pytest.raises(ProviderUnavailableError):
        GeminiExtractor().extract("Quiz tomorrow", "2026-11-28T21:00:00+05:00")


def test_key_is_required_only_on_the_backend(monkeypatch):
    monkeypatch.delenv("GEMINI_API_KEY", raising=False)

    with pytest.raises(ExtractionConfigurationError):
        GeminiExtractor()
