package com.queueease.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Business-day and opening-hours rules. Numbering resets at the organization's
 * configured reset time, which may be later than midnight.
 */
public final class OrgCalendar {

    public enum ClosedReason {
        NONE,
        QUEUE_CLOSED,
        OUTSIDE_WORKING_HOURS
    }

    private OrgCalendar() {
    }

    public static LocalDate businessDate(Instant now, ZoneId zone, LocalTime resetTime) {
        ZonedDateTime local = now.atZone(zone);
        LocalDate date = local.toLocalDate();
        if (local.toLocalTime().isBefore(resetTime)) {
            date = date.minusDays(1);
        }
        return date;
    }

    public static ClosedReason check(
            boolean queueOpen,
            LocalTime open,
            LocalTime close,
            String workingDays,
            LocalTime now,
            DayOfWeek day
    ) {
        if (!queueOpen) {
            return ClosedReason.QUEUE_CLOSED;
        }
        String code = day.name().substring(0, 3);
        if (workingDays == null || !workingDays.toUpperCase().contains(code)) {
            return ClosedReason.OUTSIDE_WORKING_HOURS;
        }
        if (open.equals(close)) {
            return ClosedReason.OUTSIDE_WORKING_HOURS;
        }
        if (close.isAfter(open)) {
            if (now.isBefore(open) || !now.isBefore(close)) {
                return ClosedReason.OUTSIDE_WORKING_HOURS;
            }
            return ClosedReason.NONE;
        }
        boolean insideOvernight = !now.isBefore(open) || now.isBefore(close);
        return insideOvernight ? ClosedReason.NONE : ClosedReason.OUTSIDE_WORKING_HOURS;
    }
}
