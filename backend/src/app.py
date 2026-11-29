"""Lambda handler for the extraction endpoint."""

import json
import os
import logging
try:
    from .models import ExtractionRequest, ExtractionResponse
    from .bedrock_extractor import BedrockExtractor
    from .date_resolver import resolve
except ImportError:
    from models import ExtractionRequest, ExtractionResponse
    from bedrock_extractor import BedrockExtractor
    from date_resolver import resolve

logger = logging.getLogger()
logger.setLevel(logging.INFO)

# Never log message text or the token
extractor = None


def get_extractor() -> BedrockExtractor:
    global extractor
    if extractor is None:
        extractor = BedrockExtractor()
    return extractor


def handler(event: dict, context) -> dict:
    """AWS Lambda handler for the extraction endpoint."""

    # Parse request
    try:
        method = event.get("requestContext", {}).get("http", {}).get("method", "")
        if method == "OPTIONS":
            return _response(200, {"status": "ok"})

        # Check token
        headers = event.get("headers", {})
        token = headers.get("x-app-token", "")
        expected_token = os.environ.get("APP_TOKEN", "")

        if not expected_token or token != expected_token:
            return _response(401, {"error": "Unauthorized"})

        # Parse body
        body = event.get("body", "")
        if event.get("isBase64Encoded", False):
            import base64
            body = base64.b64decode(body).decode("utf-8")

        try:
            request = ExtractionRequest.model_validate_json(body)
        except Exception as e:
            logger.info("Bad request: validation failed")
            return _response(400, {"error": f"Bad request: {str(e)}"})

        # Extract using Bedrock
        try:
            tool_input = get_extractor().extract(request.text, request.sentAt)
        except Exception as e:
            logger.error(f"Extraction failed: {type(e).__name__}")
            return _response(502, {"error": "Extraction failed"})

        # Resolve dates
        try:
            result = resolve(tool_input, request.sentAt)
        except Exception as e:
            logger.error(f"Date resolution failed: {type(e).__name__}")
            return _response(502, {"error": "Date resolution failed"})

        return _response(200, result.model_dump())

    except Exception as e:
        logger.error(f"Unexpected error: {type(e).__name__}")
        return _response(502, {"error": "Internal error"})


def _response(status_code: int, body: dict) -> dict:
    return {
        "statusCode": status_code,
        "headers": {
            "Content-Type": "application/json"
        },
        "body": json.dumps(body)
    }
