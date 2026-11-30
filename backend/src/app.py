"""AWS Lambda handler for the Deadline Dost extraction API."""

import base64
import binascii
import json
import logging
import os
from typing import Any

from pydantic import ValidationError

try:
    from .date_resolver import resolve
    from .gemini_extractor import (
        ExtractionConfigurationError,
        GeminiExtractor,
        InvalidProviderResponseError,
        ProviderUnavailableError,
    )
    from .models import (
        Action,
        ExtractionRequest,
        ExtractionResponse,
        ToolInput,
    )
except ImportError:
    from date_resolver import resolve
    from gemini_extractor import (
        ExtractionConfigurationError,
        GeminiExtractor,
        InvalidProviderResponseError,
        ProviderUnavailableError,
    )
    from models import Action, ExtractionRequest, ExtractionResponse, ToolInput

logger = logging.getLogger()
logger.setLevel(logging.INFO)

MAX_BODY_BYTES = 12_288
extractor: GeminiExtractor | None
startup_configuration_error: ExtractionConfigurationError | None = None


def _create_extractor() -> GeminiExtractor:
    if os.environ.get("AI_PROVIDER", "gemini").strip().lower() != "gemini":
        raise ExtractionConfigurationError("Unsupported AI provider")
    return GeminiExtractor()


try:
    extractor = _create_extractor()
except ExtractionConfigurationError as exc:
    extractor = None
    startup_configuration_error = exc
    logger.error(
        "Backend startup configuration invalid error_type=%s",
        type(exc).__name__,
    )


class RequestTooLargeError(Exception):
    pass


def get_extractor() -> GeminiExtractor:
    global extractor
    if startup_configuration_error is not None:
        raise startup_configuration_error
    if extractor is None:
        extractor = _create_extractor()
    return extractor


def handler(event: dict[str, Any], context: Any) -> dict[str, Any]:
    """Validate a request, extract each task, and return Karachi-resolved dates."""
    request_id = getattr(context, "aws_request_id", "local")
    route_key = event.get("routeKey")
    if isinstance(route_key, str) and " " in route_key:
        method, path = route_key.split(" ", 1)
    else:
        http_context = event.get("requestContext", {}).get("http", {})
        method = http_context.get("method", "")
        path = http_context.get("path", event.get("path", ""))

    if method == "OPTIONS":
        return _response(204, {})
    if method == "GET" and path.rstrip("/") == "/health":
        if startup_configuration_error is not None:
            return _response(503, {"status": "unavailable"})
        return _response(200, {"status": "ok"})
    if method != "POST" or path.rstrip("/") not in ("", "/extract"):
        return _response(404, {"error": "not_found", "message": "Endpoint not found."})

    try:
        body = _read_body(event)
    except RequestTooLargeError:
        return _response(413, {
            "error": "message_too_large",
            "message": "This message is too long to process.",
        })
    except (ValueError, UnicodeDecodeError, binascii.Error):
        return _response(400, {
            "error": "invalid_request",
            "message": "Please check the message and try again.",
        })
    if len(body) > MAX_BODY_BYTES:
        return _response(413, {
            "error": "message_too_large",
            "message": "This message is too long to process.",
        })

    try:
        request = ExtractionRequest.model_validate_json(body)
    except ValidationError as exc:
        logger.info(
            "Extraction request invalid request_id=%s error_type=%s",
            request_id,
            type(exc).__name__,
        )
        return _response(400, {
            "error": "invalid_message",
            "message": "Please check the message and try again.",
        })

    logger.info(
        "Extraction started request_id=%s text_length=%d",
        request_id,
        len(request.text),
    )
    try:
        extracted = get_extractor().extract(request.text, request.sentAt.isoformat())
    except ExtractionConfigurationError as exc:
        logger.error(
            "Extraction configuration unavailable request_id=%s error_type=%s",
            request_id,
            type(exc).__name__,
        )
        return _response(503, {
            "error": "service_unavailable",
            "message": "Couldn't connect right now. Your message is saved and will retry.",
        }, retry_after=30)
    except ProviderUnavailableError as exc:
        logger.warning(
            "AI provider unavailable request_id=%s error_type=%s",
            request_id,
            type(exc).__name__,
        )
        return _response(503, {
            "error": "ai_provider_unavailable",
            "message": "Couldn't process this message right now. It is saved and will retry.",
        }, retry_after=30)
    except InvalidProviderResponseError as exc:
        logger.warning(
            "AI provider response invalid request_id=%s error_type=%s",
            request_id,
            type(exc).__name__,
        )
        return _response(502, {
            "error": "invalid_extraction_response",
            "message": "Couldn't process this message right now. It is saved and will retry.",
        }, retry_after=30)
    except Exception as exc:
        logger.error(
            "Extraction failed request_id=%s error_type=%s",
            request_id,
            type(exc).__name__,
        )
        return _response(502, {
            "error": "extraction_unavailable",
            "message": "Couldn't process this message right now. It is saved and will retry.",
        }, retry_after=30)

    try:
        items = [resolve(task, request.sentAt) for task in extracted.tasks]
        if not items:
            items = [resolve(ToolInput(action=Action.NONE), request.sentAt)]
        primary = next(
            (item for item in items if item.needsConfirmation or item.dueDate is None),
            items[0],
        )
        response = ExtractionResponse(
            **primary.model_dump(),
            tasks=items,
        )
    except Exception as exc:
        logger.error(
            "Date resolution failed request_id=%s error_type=%s",
            request_id,
            type(exc).__name__,
        )
        return _response(502, {
            "error": "invalid_extraction_response",
            "message": "Couldn't process this message right now. It is saved and will retry.",
        }, retry_after=30)

    logger.info(
        "Extraction completed request_id=%s task_count=%d primary_action=%s",
        request_id,
        len(items),
        response.action,
    )
    return _response(200, response.model_dump())


def _read_body(event: dict[str, Any]) -> str:
    body = event.get("body", "")
    if not isinstance(body, str):
        raise ValueError("Request body must be text")
    if len(body) > (MAX_BODY_BYTES * 4 // 3) + 8:
        raise RequestTooLargeError()
    if event.get("isBase64Encoded", False):
        body = base64.b64decode(body, validate=True).decode("utf-8")
    if len(body.encode("utf-8")) > MAX_BODY_BYTES:
        raise RequestTooLargeError()
    return body


def _response(
    status_code: int,
    body: dict[str, Any],
    retry_after: int | None = None,
) -> dict[str, Any]:
    headers = {"Content-Type": "application/json"}
    if retry_after is not None:
        headers["Retry-After"] = str(retry_after)
    return {
        "statusCode": status_code,
        "headers": headers,
        "body": json.dumps(body),
    }
