package com.yaswanth.nag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.DateTimeException;
import java.time.ZonedDateTime;

import com.yaswanth.nag.Reading.Boundary;
import com.yaswanth.nag.Reading.Type;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DeadlineResolverTest {
    /** A Monday evening. */
    private static final ZonedDateTime NOW = ZonedDateTime.parse("2026-12-21T20:40:00Z[Europe/Dublin]");

    private static Deadline resolve(String sentence, Boundary boundary, String day, String time) {
        return DeadlineResolver.resolve(new Reading("x", Type.TASK, boundary, day, time), sentence, NOW);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(textBlock = """
            before 10pm,              BEFORE, '',                 22:00, 2026-12-21, 22:00
            before 10th,              BEFORE, 10th,               '',    2027-01-10,
            before the 10th,          BEFORE, the 10th,           '',    2027-01-10,
            by the 21st,              BY,     21st,               '',    2026-12-21,
            before the 21st,          BEFORE, 21st,               '',    2027-01-21,
            on the 31st,              AT,     31st,               '',    2026-12-31,
            by 5 January,             BY,     5 January,          '',    2027-01-05,
            by the 5th of January,    BY,     5th of January,     '',    2027-01-05,
            by Jan 5th,               BY,     Jan 5th,            '',    2027-01-05,
            on 29 February,           AT,     29 February,        '',    2028-02-29,
            on Saturday,              AT,     Saturday,           '',    2026-12-26,
            on Monday,                AT,     Monday,             '',    2026-12-28,
            this Friday,              AT,     this Friday,        '',    2026-12-25,
            next Friday,              AT,     next Friday,        '',    2027-01-01,
            tomorrow,                 NONE,   tomorrow,           '',    2026-12-22,
            the day after tomorrow,   AT,     day after tomorrow, '',    2026-12-23,
            tonight,                  AT,     tonight,            '',    2026-12-21,
            in 20 minutes,            AT,     in 20 minutes,      '',    2026-12-21, 21:00
            in half an hour,          AT,     in half an hour,    '',    2026-12-21, 21:10
            in two days,              AT,     in two days,        '',    2026-12-23,
            in a week,                AT,     in a week,          '',    2026-12-28,
            at 9 in the morning,      AT,     '',                 09:00, 2026-12-22, 09:00
            at 10,                    AT,     '',                 10:00, 2026-12-21, 22:00
            at 8,                     AT,     '',                 08:00, 2026-12-22, 08:00
            Friday at 5,              AT,     Friday,             05:00, 2026-12-25, 17:00
            Friday at 5am,            AT,     Friday,             05:00, 2026-12-25, 05:00
            Friday at 10,             AT,     Friday,             10:00, 2026-12-25, 10:00
            call before 10th,         BEFORE, 10th,               10:00, 2027-01-10,
            email Tesco tomorrow,     AT,     tomorrow,           00:00, 2026-12-22,
            quarter to 7 tomorrow evening, AT, tomorrow,          18:45, 2026-12-22, 18:45
            quarter past 3 pm tomorrow, AT, tomorrow,             15:45, 2026-12-22, 15:15
            half six pm tomorrow,     AT,     tomorrow,           18:00, 2026-12-22, 18:30
            in an hour,               AT,     in 1 hour,          '',    2026-12-21, 21:40
            in an hour,               AT,     in an hour,         '',    2026-12-21, 21:40
            in two hours,             AT,     in 2 hours,         '',    2026-12-21, 22:40
            Sunday evening at 6,      BY,     sunday evening,     18:00, 2026-12-27, 18:00
            Sunday evening at 6,      BY,     sunday,             06:00, 2026-12-27, 18:00
            tomorrow morning at 9,    AT,     tomorrow,           21:00, 2026-12-22, 09:00
            tomorrow morning,         AT,     tomorrow morning,   '',    2026-12-22, 09:00
            this evening,             AT,     this evening,       '',    2026-12-21,
            tonight at 9,             AT,     tonight,            09:00, 2026-12-21, 21:00
            next week,                AT,     next week,          '',    2026-12-28,
            at the weekend,           AT,     the weekend,        '',    2026-12-26,
            before Christmas,         BEFORE, Christmas,          '',    2026-12-25,
            tomorrow at noon,         AT,     tomorrow,           12:00, 2026-12-22, 12:00
            Friday at 1800,           AT,     Friday,             18:00, 2026-12-25, 18:00
            Friday at seven pm,       AT,     Friday,             19:00, 2026-12-25, 19:00
            at 7pm,                   AT,     today,              19:00, 2026-12-22, 19:00
            """)
    void findsTheDate(String sentence, Boundary boundary, String day, String time, String date, String expectedTime) {
        Deadline deadline = resolve(sentence, boundary, day, time);
        assertEquals(date, deadline.date().toString());
        assertEquals(expectedTime, deadline.time() == null ? null : deadline.time().toString());
    }

    @Test
    void tonightIsEightUntilThatHasPassed() {
        var reading = new Reading("x", Type.TASK, Boundary.AT, "tonight", "");
        assertEquals("20:00", DeadlineResolver.resolve(reading, "tonight", NOW.withHour(15)).time().toString());
        assertNull(DeadlineResolver.resolve(reading, "tonight", NOW).time());
    }

    @Test
    void noDeadline() {
        assertNull(resolve("buy milk", Boundary.NONE, "", ""));
    }

    @ParameterizedTest(name = "{0}: {2} {3}")
    @CsvSource(textBlock = """
            before the exam,  BEFORE, the exam,  ''
            on the 32nd,      AT,     32nd,      ''
            on 30 February,   AT,     30 February, ''
            buy milk,         AT,     friday,    ''
            buy milk,         BEFORE, '',        ''
            buy 2 tickets tomorrow, AT, tomorrow, 09:00
            at 25,            AT,     '',        25:00
            in many days,     AT,     in many days, ''
            """)
    void refusesToGuess(String sentence, Boundary boundary, String day, String time) {
        assertThrows(DateTimeException.class, () -> resolve(sentence, boundary, day, time));
    }
}
