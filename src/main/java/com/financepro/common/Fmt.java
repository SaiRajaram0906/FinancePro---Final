package com.financepro.common;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Formatting helpers for templates, used as ${@fmt.money(x)} and ${@fmt.date(d)}.
 * Same output as format_currency() and format_date() in the PHP includes/functions.php.
 */
@Component("fmt")
public class Fmt {

    public static final String CURRENCY = "Rs.";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    /** 45000 -> "Rs. 45,000.00" */
    public String money(Number amount) {
        BigDecimal v = amount == null ? BigDecimal.ZERO : new BigDecimal(amount.toString());
        return CURRENCY + " " + new DecimalFormat("#,##0.00").format(v);
    }

    /** 2026-06-01 -> "01 Jun 2026". Takes a LocalDate, or a java.sql.Date from a JdbcTemplate query. */
    public String date(Object d) {
        if (d == null) return "";
        if (d instanceof LocalDate ld) return ld.format(DATE);
        if (d instanceof java.sql.Date sd) return sd.toLocalDate().format(DATE);
        if (d instanceof java.time.LocalDateTime ldt) return ldt.toLocalDate().format(DATE);
        return d.toString();
    }

    /** "13 Dec 2026, 07:45 PM" for TIMESTAMP columns */
    public String dateTime(Object d) {
        if (d == null) return "";
        java.time.LocalDateTime t = d instanceof java.sql.Timestamp ts ? ts.toLocalDateTime()
                : d instanceof java.time.LocalDateTime l ? l : null;
        return t == null ? d.toString() : t.format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH));
    }

    /** 12.5 -> "12.5%" ; null -> "0%" */
    public String pct(Number n) {
        return n == null ? "0%" : new DecimalFormat("#,##0.#").format(n) + "%";
    }

    public String today() {
        return date((Object) LocalDate.now());
    }

    public String longToday() {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy", Locale.ENGLISH));
    }
}
