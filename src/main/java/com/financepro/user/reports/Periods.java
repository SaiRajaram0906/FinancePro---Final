package com.financepro.user.reports;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/** Small date helpers for the month / year pickers on report pages. */
public final class Periods {

    private Periods() {}

    public static LocalDate monthStart(int year, int month) { return LocalDate.of(year, month, 1); }

    public static LocalDate monthEnd(int year, int month) { return monthStart(year, month).withDayOfMonth(monthStart(year, month).lengthOfMonth()); }

    public static String monthName(int m) { return Month.of(m).getDisplayName(TextStyle.FULL, Locale.ENGLISH); }

    public static String shortMonth(int m) { return Month.of(m).getDisplayName(TextStyle.SHORT, Locale.ENGLISH); }

    /** "January".."December" */
    public static List<String> monthNames() { return IntStream.rangeClosed(1, 12).mapToObj(Periods::monthName).toList(); }

    /** This year and the 4 before it, newest first. */
    public static List<Integer> recentYears() {
        int y = LocalDate.now().getYear();
        return IntStream.rangeClosed(0, 4).map(n -> y - n).boxed().toList();
    }
}
