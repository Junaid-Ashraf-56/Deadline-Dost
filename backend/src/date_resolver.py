"""Pure-function date resolver. No LLM, no network."""

import calendar
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo
try:
    from .models import ToolInput, DateKind, AmPm, ExtractionItem
except ImportError:
    from models import ToolInput, DateKind, AmPm, ExtractionItem

TZ = ZoneInfo("Asia/Karachi")

WEEKDAY_MAP = {
    "MONDAY": 0, "TUESDAY": 1, "WEDNESDAY": 2, "THURSDAY": 3,
    "FRIDAY": 4, "SATURDAY": 5, "SUNDAY": 6
}


def resolve(tool_input: ToolInput, sent_at_iso: datetime | str) -> ExtractionItem:
    """Resolve dates from tool_input relative to sent_at.

    Args:
        tool_input: Validated LLM output.
        sent_at_iso: ISO 8601 timestamp with timezone.

    Returns:
        ExtractionResponse with resolved dates.
    """
    sent_at = (
        datetime.fromisoformat(sent_at_iso)
        if isinstance(sent_at_iso, str)
        else sent_at_iso
    ).astimezone(TZ)
    reasons: list[str] = []
    needs_confirmation = False
    due_date: str | None = None
    due_time: str | None = None

    # Resolve date
    dk = tool_input.dateKind
    if dk == DateKind.TODAY:
        d = sent_at.date()
        due_date = d.isoformat()
    elif dk == DateKind.TOMORROW:
        d = sent_at.date() + timedelta(days=1)
        due_date = d.isoformat()
    elif dk == DateKind.DAY_AFTER:
        d = sent_at.date() + timedelta(days=2)
        due_date = d.isoformat()
    elif dk == DateKind.WEEKDAY:
        if tool_input.weekday is None:
            due_date = None
            needs_confirmation = True
            reasons.append("INVALID_DATE")
        else:
            target_wd = WEEKDAY_MAP[tool_input.weekday.value]
            sent_wd = sent_at.weekday()
            days_ahead = (target_wd - sent_wd) % 7
            if days_ahead == 0:
                days_ahead = 7
                needs_confirmation = True
                reasons.append("WEEKDAY_ROLLED")
            d = sent_at.date() + timedelta(days=days_ahead)
            due_date = d.isoformat()
    elif dk == DateKind.ABSOLUTE:
        day = tool_input.day
        month = tool_input.month
        year = tool_input.year

        if day is None or month is None:
            due_date = None
            needs_confirmation = True
            reasons.append("INVALID_DATE")
        else:
            if year is not None:
                # Use the provided year as-is
                try:
                    # Validate the date
                    if month < 1 or month > 12 or day < 1 or day > calendar.monthrange(year, month)[1]:
                        due_date = None
                        needs_confirmation = True
                        reasons.append("INVALID_DATE")
                    else:
                        from datetime import date
                        d = date(year, month, day)
                        due_date = d.isoformat()
                except (ValueError, OverflowError):
                    due_date = None
                    needs_confirmation = True
                    reasons.append("INVALID_DATE")
            else:
                # No year: nearest date not before sent date
                from datetime import date
                sent_date = sent_at.date()
                try:
                    # Try this year
                    candidate = date(sent_date.year, month, day)
                    if candidate < sent_date:
                        # Try next year
                        candidate = date(sent_date.year + 1, month, day)
                    due_date = candidate.isoformat()
                except ValueError:
                    # Invalid date (e.g., Feb 30)
                    due_date = None
                    needs_confirmation = True
                    reasons.append("INVALID_DATE")
    elif dk == DateKind.NONE:
        due_date = None
        if tool_input.action.value == "CREATE":
            needs_confirmation = True
            reasons.append("MISSING_DATE")

    # Resolve time
    hour = tool_input.hour
    minute = tool_input.minute
    am_pm = tool_input.amPm

    if hour is not None:
        if minute is None:
            minute = 0

        # Handle AM/PM conversion
        if hour == 0 or (13 <= hour <= 23):
            # 24-hour clock, ignore amPm
            resolved_hour = hour
        elif 1 <= hour <= 12:
            if am_pm == AmPm.AM:
                resolved_hour = 0 if hour == 12 else hour  # 12 AM = 00:00
            elif am_pm == AmPm.PM:
                resolved_hour = hour if hour == 12 else hour + 12  # 12 PM = 12:00
            else:
                # UNKNOWN: apply heuristic
                if 1 <= hour <= 7:
                    resolved_hour = hour + 12  # Assume PM
                elif 8 <= hour <= 11:
                    resolved_hour = hour  # Assume AM
                else:  # hour == 12
                    resolved_hour = 12  # Assume noon
                needs_confirmation = True
                reasons.append("AMPM_ASSUMED")
        else:
            resolved_hour = hour  # Shouldn't happen, but pass through

        due_time = f"{resolved_hour:02d}:{minute:02d}"
    else:
        due_time = None

    # Check if resolved datetime is in the past
    if due_date is not None and due_time is not None:
        from datetime import date as date_cls
        d = date_cls.fromisoformat(due_date)
        h, m = map(int, due_time.split(":"))
        resolved_dt = datetime(d.year, d.month, d.day, h, m, tzinfo=TZ)
        if resolved_dt < sent_at:
            needs_confirmation = True
            if "PAST_DATETIME" not in reasons:
                reasons.append("PAST_DATETIME")

    return ExtractionItem(
        action=tool_input.action.value,
        type=tool_input.type.value if tool_input.type else None,
        course=tool_input.course,
        title=tool_input.title,
        dueDate=due_date,
        dueTime=due_time,
        needsConfirmation=needs_confirmation,
        reasons=reasons
    )
