package com.github.miachm.sods;

import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;

/**
 * Date/time helpers for serializing temporal values to the OpenDocument format.
 */
final class Dates {

    /**
     * Formatter for {@code xsd:dateTime} values.
     *
     * <p>Behaves like {@link DateTimeFormatter#ISO_LOCAL_DATE_TIME} except the seconds component is
     * always written. {@code LocalDateTime::toString} and {@code ISO_LOCAL_DATE_TIME} omit the seconds
     * (and nanoseconds) when both are zero, producing values such as {@code 2000-01-01T00:00} that
     * LibreOffice fails to parse, causing it to substitute the current timestamp.</p>
     */
    static final DateTimeFormatter ISO_LOCAL_DATE_TIME_WITH_SECONDS = new DateTimeFormatterBuilder()
            .append(DateTimeFormatter.ISO_LOCAL_DATE)
            .appendLiteral('T')
            .appendValue(ChronoField.HOUR_OF_DAY, 2)
            .appendLiteral(':')
            .appendValue(ChronoField.MINUTE_OF_HOUR, 2)
            .appendLiteral(':')
            .appendValue(ChronoField.SECOND_OF_MINUTE, 2)
            .optionalStart()
            .appendFraction(ChronoField.NANO_OF_SECOND, 0, 9, true)
            .optionalEnd()
            .toFormatter();

    private Dates() {
    }
}
