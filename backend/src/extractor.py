"""Protocol for text extraction via LLM."""

from typing import Protocol
from .models import GeminiExtraction


class Extractor(Protocol):
    """Sends a message to the LLM and returns structured tool output."""

    def extract(self, text: str, sent_at_iso: str) -> GeminiExtraction:
        """Extract independent tasks and their deadline information.

        Args:
            text: The message text.
            sent_at_iso: The sent timestamp in ISO 8601 format.

        Returns:
            A validated list of extracted task fields.

        Raises:
            ValueError: If the LLM output is invalid.
        """
        ...
