"""Tests for date_resolver using sentAt 2026-11-28T21:00:00+05:00 (Saturday)."""

import pytest
import sys
import os

# Add src to path
sys.path.insert(0, os.path.join(os.path.dirname(__file__), '..', 'src'))

from models import ToolInput, Action, TaskType, DateKind, Weekday, AmPm
from date_resolver import resolve


SENT_AT = "2026-11-28T21:00:00+05:00"  # Saturday 9 PM PKT


class TestTomorrow:
    """kal = tomorrow = 2026-11-29."""

    def test_tomorrow_with_time(self):
        """'DB assignment kal 5 baje tak' → 29 Nov 17:00, AMPM_ASSUMED."""
        ti = ToolInput(
            action=Action.CREATE,
            type=TaskType.ASSIGNMENT,
            course="DB",
            title="DB assignment",
            dateKind=DateKind.TOMORROW,
            hour=5,
            amPm=AmPm.UNKNOWN,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueDate == "2026-11-29"
        assert r.dueTime == "17:00"
        assert r.needsConfirmation is True
        assert "AMPM_ASSUMED" in r.reasons

    def test_tomorrow_no_time(self):
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueDate == "2026-11-29"
        assert r.dueTime is None


class TestDayAfter:
    """parson = day after tomorrow = 2026-11-30."""

    def test_day_after(self):
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.DAY_AFTER,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueDate == "2026-11-30"


class TestWeekday:
    """Weekday resolution."""

    def test_monday_from_saturday(self):
        """'Deadline ab Monday hai' → Monday 30 Nov."""
        ti = ToolInput(
            action=Action.UPDATE,
            dateKind=DateKind.WEEKDAY,
            weekday=Weekday.MONDAY,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueDate == "2026-11-30"
        assert r.needsConfirmation is False

    def test_same_weekday_rolls_to_next_week(self):
        """Saturday from Saturday → next Saturday (+7), WEEKDAY_ROLLED."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.WEEKDAY,
            weekday=Weekday.SATURDAY,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueDate == "2026-12-05"
        assert r.needsConfirmation is True
        assert "WEEKDAY_ROLLED" in r.reasons

    def test_friday_from_saturday(self):
        """Friday from Saturday → next Friday (6 days ahead)."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.WEEKDAY,
            weekday=Weekday.FRIDAY,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueDate == "2026-12-04"


class TestAbsoluteDate:
    """Absolute date resolution."""

    def test_future_date_this_year(self):
        """5 December → 2026-12-05."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.ABSOLUTE,
            day=5,
            month=12,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueDate == "2026-12-05"
        assert r.needsConfirmation is False

    def test_past_date_rolls_to_next_year(self):
        """15 November (already past) → 2027-11-15."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.ABSOLUTE,
            day=15,
            month=11,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueDate == "2027-11-15"

    def test_explicit_year(self):
        """With explicit year, use as given."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.ABSOLUTE,
            day=5,
            month=12,
            year=2026,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueDate == "2026-12-05"

    def test_invalid_date(self):
        """Feb 30 → null dueDate, INVALID_DATE."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.ABSOLUTE,
            day=30,
            month=2,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueDate is None
        assert r.needsConfirmation is True
        assert "INVALID_DATE" in r.reasons


class TestAmPm:
    """AM/PM and time resolution."""

    def test_explicit_pm(self):
        """11:59 PM → 23:59."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.ABSOLUTE,
            day=5,
            month=12,
            hour=11,
            minute=59,
            amPm=AmPm.PM,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueTime == "23:59"
        assert r.needsConfirmation is False

    def test_explicit_am(self):
        """8 AM → 08:00."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
            hour=8,
            amPm=AmPm.AM,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueTime == "08:00"

    def test_12_am(self):
        """12 AM → 00:00."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
            hour=12,
            amPm=AmPm.AM,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueTime == "00:00"

    def test_12_pm(self):
        """12 PM → 12:00."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
            hour=12,
            amPm=AmPm.PM,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueTime == "12:00"

    def test_unknown_ampm_hour_5(self):
        """Hour 5, UNKNOWN → 17:00 (PM assumed), AMPM_ASSUMED."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
            hour=5,
            amPm=AmPm.UNKNOWN,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueTime == "17:00"
        assert "AMPM_ASSUMED" in r.reasons
        assert r.needsConfirmation is True

    def test_unknown_ampm_hour_9(self):
        """Hour 9, UNKNOWN → 09:00 (AM assumed), AMPM_ASSUMED."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
            hour=9,
            amPm=AmPm.UNKNOWN,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueTime == "09:00"
        assert "AMPM_ASSUMED" in r.reasons

    def test_unknown_ampm_hour_12(self):
        """Hour 12, UNKNOWN → 12:00 (noon assumed), AMPM_ASSUMED."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
            hour=12,
            amPm=AmPm.UNKNOWN,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueTime == "12:00"
        assert "AMPM_ASSUMED" in r.reasons

    def test_24_hour_clock(self):
        """Hour 17 → 17:00, amPm ignored."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
            hour=17,
            minute=30,
            amPm=AmPm.AM,  # Should be ignored for 24h
        )
        r = resolve(ti, SENT_AT)
        assert r.dueTime == "17:30"

    def test_hour_0(self):
        """Hour 0 → 00:00, 24-hour clock."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
            hour=0,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueTime == "00:00"


class TestMissingTime:
    """Missing time scenarios."""

    def test_no_hour(self):
        """No hour → dueTime null."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueTime is None

    def test_hour_no_minute(self):
        """Hour set, minute missing → minute is 0."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
            hour=5,
            amPm=AmPm.PM,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueTime == "17:00"


class TestPastTime:
    """Past datetime detection."""

    def test_past_datetime(self):
        """sentAt is Sat 21:00. Today 15:00 is in the past → PAST_DATETIME."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TODAY,
            hour=3,
            amPm=AmPm.PM,
        )
        r = resolve(ti, SENT_AT)
        assert r.dueDate == "2026-11-28"
        assert r.dueTime == "15:00"
        assert r.needsConfirmation is True
        assert "PAST_DATETIME" in r.reasons

    def test_future_datetime_no_past_flag(self):
        """Tomorrow 17:00 is not in the past."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.TOMORROW,
            hour=5,
            amPm=AmPm.PM,
        )
        r = resolve(ti, SENT_AT)
        assert "PAST_DATETIME" not in r.reasons


class TestNone:
    """NONE action."""

    def test_none_action(self):
        ti = ToolInput(action=Action.NONE)
        r = resolve(ti, SENT_AT)
        assert r.action == "NONE"
        assert r.dueDate is None
        assert r.dueTime is None


class TestMultipleReasons:
    """Multiple reasons can appear."""

    def test_weekday_rolled_and_ampm_assumed(self):
        """Same weekday + unknown AM/PM → both reasons."""
        ti = ToolInput(
            action=Action.CREATE,
            dateKind=DateKind.WEEKDAY,
            weekday=Weekday.SATURDAY,
            hour=5,
            amPm=AmPm.UNKNOWN,
        )
        r = resolve(ti, SENT_AT)
        assert "WEEKDAY_ROLLED" in r.reasons
        assert "AMPM_ASSUMED" in r.reasons
        assert r.needsConfirmation is True
