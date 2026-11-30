from datetime import datetime
from typing import Optional
from enum import Enum
from pydantic import BaseModel, ConfigDict, Field, field_validator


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
    model_config = ConfigDict(extra="forbid")

    action: Action
    type: Optional[TaskType] = None
    course: Optional[str] = Field(default=None, max_length=80)
    title: Optional[str] = Field(default=None, max_length=160)
    dateKind: DateKind = DateKind.NONE
    weekday: Optional[Weekday] = None
    day: Optional[int] = Field(default=None, ge=1, le=31)
    month: Optional[int] = Field(default=None, ge=1, le=12)
    year: Optional[int] = Field(default=None, ge=2000, le=2200)
    hour: Optional[int] = Field(default=None, ge=0, le=23)
    minute: Optional[int] = Field(default=None, ge=0, le=59)
    amPm: AmPm = AmPm.UNKNOWN


class GeminiExtraction(BaseModel):
    """Validated list of independent tasks returned by Gemini."""
    model_config = ConfigDict(extra="forbid")

    tasks: list[ToolInput] = Field(max_length=8)


class ExtractionRequest(BaseModel):
    """Incoming request from the app."""
    model_config = ConfigDict(extra="forbid")

    text: str = Field(max_length=2000)
    sentAt: datetime

    @field_validator("text")
    @classmethod
    def text_not_empty(cls, v: str) -> str:
        if not v.strip():
            raise ValueError("text must not be empty")
        return v

    @field_validator("sentAt")
    @classmethod
    def sent_at_must_have_timezone(cls, v: datetime) -> datetime:
        if v.tzinfo is None or v.utcoffset() is None:
            raise ValueError("sentAt must include a timezone")
        return v


class ExtractionItem(BaseModel):
    """One extracted academic task with a resolved due date."""
    action: str
    type: Optional[str] = None
    course: Optional[str] = None
    title: Optional[str] = None
    dueDate: Optional[str] = None  # YYYY-MM-DD
    dueTime: Optional[str] = None  # HH:MM
    needsConfirmation: bool = False
    reasons: list[str] = Field(default_factory=list)


class ExtractionResponse(ExtractionItem):
    """Primary extraction plus every independently detected task."""
    tasks: list[ExtractionItem] = Field(default_factory=list)
