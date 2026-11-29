"""Protocol for text extraction via LLM."""

from typing import Protocol
from .models import ToolInput


class Extractor(Protocol):
    """Sends a message to the LLM and returns structured tool output."""

    def extract(self, text: str, sent_at_iso: str) -> ToolInput:
        """Extract deadline information from a message.

        Args:
            text: The message text.
            sent_at_iso: The sent timestamp in ISO 8601 format.

        Returns:
            ToolInput with the extracted fields.

        Raises:
            ValueError: If the LLM output is invalid.
        """
        ...
