package com.yaswanth.nag;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Month;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import com.yaswanth.nag.Reading.Boundary;

/** Turns the spoken day and time into a real date. Throws DateTimeException if it can't be sure. */
public final class DeadlineResolver {
    /** Used when only a part of the day was said, as in "tomorrow morning". */
    private static final Map<String, LocalTime> PARTS = Map.of("morning", LocalTime.of(9, 0),
            "afternoon", LocalTime.of(14, 0), "evening", LocalTime.of(18, 0), "night", LocalTime.of(20, 0));
    private static final Pattern PART_OF_DAY = Pattern.compile("(.+) (morning|afternoon|evening|night)");
    private static final List<String> NUMBERS = List.of("zero", "one", "two", "three", "four", "five", "six",
            "seven", "eight", "nine", "ten", "eleven", "twelve");

    private static final Pattern WAIT = Pattern.compile("in (?:about )?(\\w+|half an) (minute|hour|day|week)s?");
    private static final Pattern WEEKDAY = Pattern.compile(
            "(this |next )?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)");
    private static final Pattern DAY_OF_MONTH = Pattern.compile("(\\d{1,2})(?:st|nd|rd|th)?");
    private static final Pattern DAY_MONTH = Pattern.compile("(\\d{1,2})(?:st|nd|rd|th)?(?: of)? ([a-z]{3,9})");
    private static final Pattern MONTH_DAY = Pattern.compile("([a-z]{3,9}) (?:the )?(\\d{1,2})(?:st|nd|rd|th)?");
    private static final Pattern SAID_PM = Pattern.compile("\\bp ?m\\b|\\dpm\\b|afternoon|evening|night");
    private static final Pattern SAID_AM = Pattern.compile("\\ba ?m\\b|\\dam\\b|morning|midnight");
    /** Words or digits that settle whether 10 means morning or night. */
    private static final Pattern HALF_OF_DAY = Pattern.compile(
            "[ap]\\.?m\\b|morning|afternoon|evening|night|noon|midday|\\b(?:0\\d|1[3-9]|2[0-3]):?\\d\\d\\b", Pattern.CASE_INSENSITIVE);

    private DeadlineResolver() {
    }

    /** Returns null when no deadline was said. */
    public static Deadline resolve(Reading reading, String sentence, ZonedDateTime now) {
        String day = tidy(reading.day());
        LocalTime time = reading.time() == null || reading.time().isBlank()
                ? null : LocalTime.parse(reading.time().strip());
        if (!day.isEmpty() && !tidy(sentence).contains(day)) {
            if (!day.equals("today")) {
                throw new DateTimeException("That day was never said");
            }
            day = "";
        }
        if (time != null && !timeWasSaid(time, tidy(sentence).replaceFirst(Pattern.quote(day), " "))) {
            time = null;
        }
        if (time != null) {
            time = withSpokenHalfOfDay(withSpokenMinutes(time, tidy(sentence)), tidy(sentence));
        }
        if (day.isEmpty() && time == null) {
            if (reading.boundary() != Boundary.NONE) {
                throw new DateTimeException("A deadline word but no day or time");
            }
            return null;
        }
        // Small models sometimes answer NONE although they found a day.
        Boundary boundary = reading.boundary() == null || reading.boundary() == Boundary.NONE
                ? Boundary.AT : reading.boundary();

        Matcher wait = WAIT.matcher(day);
        if (wait.matches()) {
            return afterWaiting(wait, boundary, time, now);
        }
        boolean vagueTime = time != null && time.getHour() >= 1 && time.getHour() < 12
                && !HALF_OF_DAY.matcher(sentence).find();
        if (day.isEmpty()) {
            return nextTime(boundary, time, vagueTime, now);
        }
        if (vagueTime && time.getHour() < 8) {
            time = time.plusHours(12);
        }
        if (day.equals("tonight")) {
            day = "today night";
        }
        Matcher part = PART_OF_DAY.matcher(day);
        if (part.matches()) {
            day = part.group(1).equals("this") ? "today" : part.group(1);
            LocalTime usual = PARTS.get(part.group(2));
            // Said at 20:40, "tonight" still means later today, not 20:00.
            boolean tooLate = day.equals("today") && !now.toLocalTime().isBefore(usual);
            time = time == null && !tooLate ? usual : time;
        }
        return new Deadline(boundary, date(day, boundary, time, now), time);
    }

    /**
     * Small models invent times, such as 10:00 for "before 10th". False means no time was said at all.
     * Throws if one was said but the model's answer doesn't fit it.
     */
    private static boolean timeWasSaid(LocalTime time, String rest) {
        if (rest.matches(".*\\b(noon|midday|midnight)\\b.*")) {
            return true;
        }
        boolean anyNumber = false;
        for (String word : rest.replaceAll("(\\d)([a-z])", "$1 $2").split(" ")) {
            int n = word.matches("\\d{1,4}") ? Integer.parseInt(word) : NUMBERS.indexOf(word);
            if (n < 0) {
                continue;
            }
            anyNumber = true;
            int hour = n >= 100 ? n / 100 : n;
            // One more is allowed for "quarter to 7", which is 18:45.
            if (hour % 12 == time.getHour() % 12 || (time.getMinute() > 30 && hour % 12 == (time.getHour() + 1) % 12)) {
                return true;
            }
        }
        if (anyNumber) {
            throw new DateTimeException("That time was never said");
        }
        return false;
    }

    /** "Quarter past 3" always means 15 minutes past, whatever the model made of it. */
    private static LocalTime withSpokenMinutes(LocalTime time, String sentence) {
        if (sentence.contains("quarter past")) {
            return time.withMinute(15);
        }
        if (sentence.matches(".*\\bhalf (past )?(\\d{1,2}|" + String.join("|", NUMBERS) + ")\\b.*")) {
            return time.withMinute(30);
        }
        return time;
    }

    /** "Sunday evening at 6" is 18:00, even if the model answered 06:00. */
    private static LocalTime withSpokenHalfOfDay(LocalTime time, String sentence) {
        boolean pm = SAID_PM.matcher(sentence).find();
        boolean am = SAID_AM.matcher(sentence).find();
        if (pm && !am && time.getHour() >= 1 && time.getHour() < 12) {
            return time.plusHours(12);
        }
        return am && !pm && time.getHour() > 12 ? time.minusHours(12) : time;
    }

    /** Lower case, no punctuation, and numbers as digits, so the model's words can be compared with the sentence. */
    private static String tidy(String words) {
        String tidy = words == null ? "" : words.toLowerCase(Locale.ENGLISH).replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ").strip().replaceFirst("^(on|the|on the) (?=.)", "").replaceFirst("^the ", "");
        for (int n = 1; n < NUMBERS.size(); n++) {
            tidy = tidy.replaceAll("\\b" + NUMBERS.get(n) + "\\b", String.valueOf(n));
        }
        return tidy.replaceAll("\\bin an? (?=minute|hour|day|week)", "in 1 ");
    }

    private static Deadline afterWaiting(Matcher wait, Boundary boundary, LocalTime time, ZonedDateTime now) {
        String amount = wait.group(1);
        String unit = wait.group(2);
        if (unit.equals("day") || unit.equals("week")) {
            int days = number(amount) * (unit.equals("week") ? 7 : 1);
            return new Deadline(boundary, now.toLocalDate().plusDays(days), time);
        }
        int minutes = amount.equals("half an") ? 30 : number(amount) * (unit.equals("hour") ? 60 : 1);
        ZonedDateTime then = now.plusMinutes(minutes).truncatedTo(ChronoUnit.MINUTES);
        return new Deadline(boundary, then.toLocalDate(), then.toLocalTime());
    }

    private static int number(String word) {
        if (word.equals("a") || word.equals("an")) {
            return 1;
        }
        int n = word.matches("\\d{1,3}") ? Integer.parseInt(word) : NUMBERS.indexOf(word);
        if (n < 1) {
            throw new DateTimeException("Unknown number");
        }
        return n;
    }

    /** The next time the clock shows this. A bare "10" can mean either 10:00 or 22:00. */
    private static Deadline nextTime(Boundary boundary, LocalTime time, boolean vague, ZonedDateTime now) {
        LocalDate today = now.toLocalDate();
        for (LocalTime t : vague ? List.of(time, time.plusHours(12)) : List.of(time)) {
            Deadline deadline = new Deadline(boundary, today, t);
            if (deadline.end(now.getZone()).isAfter(now)) {
                return deadline;
            }
        }
        return new Deadline(boundary, today.plusDays(1), time);
    }

    private static LocalDate date(String day, Boundary boundary, LocalTime time, ZonedDateTime now) {
        LocalDate today = now.toLocalDate();
        switch (day) {
            case "today":
                return today;
            case "tomorrow":
                return today.plusDays(1);
            case "day after tomorrow":
                return today.plusDays(2);
            case "next week":
                return today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
            case "weekend", "this weekend":
                return today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
            case "christmas", "christmas day":
                return dayAndMonth("25", "december", boundary, time, now);
            default:
        }
        Matcher m = WEEKDAY.matcher(day);
        if (m.matches()) {
            DayOfWeek weekday = DayOfWeek.valueOf(m.group(2).toUpperCase(Locale.ENGLISH));
            // "Next Friday" is the Friday of next week, not the one coming up.
            return "next ".equals(m.group(1))
                    ? today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).with(TemporalAdjusters.nextOrSame(weekday))
                    : today.with(TemporalAdjusters.next(weekday));
        }
        m = DAY_OF_MONTH.matcher(day);
        if (m.matches()) {
            int dayOfMonth = Integer.parseInt(m.group(1));
            return firstAhead(i -> today.withDayOfMonth(1).plusMonths(i), dayOfMonth, boundary, time, now);
        }
        m = DAY_MONTH.matcher(day);
        if (m.matches()) {
            return dayAndMonth(m.group(1), m.group(2), boundary, time, now);
        }
        m = MONTH_DAY.matcher(day);
        if (m.matches()) {
            return dayAndMonth(m.group(2), m.group(1), boundary, time, now);
        }
        throw new DateTimeException("Unknown day");
    }

    private static LocalDate dayAndMonth(String day, String name, Boundary boundary, LocalTime time, ZonedDateTime now) {
        Month month = IntStream.rangeClosed(1, 12).mapToObj(Month::of)
                .filter(m -> m.name().toLowerCase(Locale.ENGLISH).startsWith(name))
                .findFirst().orElseThrow(() -> new DateTimeException("Unknown month"));
        LocalDate first = LocalDate.of(now.getYear(), month, 1);
        return firstAhead(first::plusYears, Integer.parseInt(day), boundary, time, now);
    }

    /** The first of these months that has the day and where the deadline is still ahead. */
    private static LocalDate firstAhead(IntFunction<LocalDate> months, int day, Boundary boundary, LocalTime time,
            ZonedDateTime now) {
        return IntStream.rangeClosed(0, 12).mapToObj(months)
                .filter(month -> day >= 1 && day <= month.lengthOfMonth())
                .map(month -> month.withDayOfMonth(day))
                .filter(date -> new Deadline(boundary, date, time).end(now.getZone()).isAfter(now))
                .findFirst().orElseThrow(() -> new DateTimeException("No such day"));
    }
}
