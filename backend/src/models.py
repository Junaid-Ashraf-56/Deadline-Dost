from pydantic import BaseModel, field_validator
from typing import Optional
from enum import Enum


class Action(str, Enum):
    CREATE = "CREATE"
    UPDATE = "UPDATE"
    CANCEL = "CANCEL"
    NONE = "NONE"


class TaskType(str, Enum):
    ASSIGNMENT = "ASSIGNMENT"
    QUIZ = "QUIZ"
    EXAM = "EXAM"
    PROJECT = "PROJECT"
    OTHER = "OTHER"


class DateKind(str, Enum):
    TODAY = "TODAY"
    TOMORROW = "TOMORROW"
    DAY_AFTER = "DAY_AFTER"
    WEEKDAY = "WEEKDAY"
    ABSOLUTE = "ABSOLUTE"
    NONE = "NONE"


class Weekday(str, Enum):
    MONDAY = "MONDAY"
    TUESDAY = "TUESDAY"
    WEDNESDAY = "WEDNESDAY"
    THURSDAY = "THURSDAY"
    FRIDAY = "FRIDAY"
    SATURDAY = "SATURDAY"
    SUNDAY = "SUNDAY"


class AmPm(str, Enum):
    AM = "AM"
    PM = "PM"
    UNKNOWN = "UNKNOWN"


class ToolInput(BaseModel):
    """Raw output from the LLM tool call."""
    action: Action
    type: Optional[TaskType] = None
    course: Optional[str] = None
    title: Optional[str] = None
    dateKind: DateKind = DateKind.NONE
    weekday: Optional[Weekday] = None
    day: Optional[int] = None
    month: Optional[int] = None
    year: Optional[int] = None
    hour: Optional[int] = None
    minute: Optional[int] = None
    amPm: AmPm = AmPm.UNKNOWN


class ExtractionRequest(BaseModel):
    """Incoming request from the app."""
    text: str
    sentAt: str  # ISO 8601 with timezone

    @field_validator("text")
    @classmethod
    def text_not_empty(cls, v: str) -> str:
        if not v.strip():
            raise ValueError("text must not be empty")
        return v

    @field_validator("text")
    @classmethod
    def text_not_too_long(cls, v: str) -> str:
        if len(v) > 2000:
            raise ValueError("text exceeds 2000 character limit")
        return v


class ExtractionResponse(BaseModel):
    """Response sent back to the app."""
    action: str
    type: Optional[str] = None
    course: Optional[str] = None
    title: Optional[str] = None
    dueDate: Optional[str] = None  # YYYY-MM-DD
    dueTime: Optional[str] = None  # HH:MM
    needsConfirmation: bool = False
    reasons: list[str] = []
