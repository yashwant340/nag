package com.yaswanth.nag;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** A checked deadline. The time is null when only a date was said. */
public record Deadline(Reading.Boundary boundary, LocalDate date, LocalTime time) {

    /** The first moment that is too late. */
    public ZonedDateTime end(ZoneId zone) {
        if (time != null) {
            return date.atTime(time).atZone(zone);
        }
        LocalDate day = boundary == Reading.Boundary.BEFORE ? date : date.plusDays(1);
        return day.atStartOfDay(zone);
    }
}
