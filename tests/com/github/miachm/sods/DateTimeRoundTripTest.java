// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/** Dates, times and durations keep their value and a readable format when written, saved and loaded. */
public class DateTimeRoundTripTest {
    private static final String ISO = "YYYY-MM-DD";
    private static final String[] FORMATS = {null, "@", ISO, "DD/MM/YYYY", "D MMMM YYYY", "YYYY-MM-DD HH:MM", "HH:MM:SS",
            "[HH]:MM:SS", "0.00"};

    @DataProvider
    public static Object[][] values() {
        return new Object[][]{
                {LocalDate.of(2026, 10, 5), "date-value=\"2026-10-05\""},
                {LocalDate.of(2024, 2, 29), "date-value=\"2024-02-29\""},
                {LocalDate.of(1899, 12, 30), "date-value=\"1899-12-30\""}, // day 0 of LibreOffice
                {LocalDate.of(9999, 12, 31), "date-value=\"9999-12-31\""},
                {LocalDateTime.of(2026, 10, 5, 14, 7, 9), "date-value=\"2026-10-05T14:07:09\""},
                {LocalDateTime.of(2026, 10, 5, 0, 0, 1, 120_000_000), "date-value=\"2026-10-05T00:00:01.12"},
                {LocalDateTime.of(1999, 12, 31, 23, 59, 59), "date-value=\"1999-12-31T23:59:59\""},
                {LocalDateTime.of(2026, 10, 5, 0, 0), "date-value=\"2026-10-05T00:00"},
                {Duration.ZERO, "time-value=\"PT0S\""},
                {Duration.ofHours(25).plusMinutes(7), "time-value=\"PT25H7M\""},
                {Duration.ofMillis(1500), "time-value=\"PT1.5S\""},
                {Duration.ofMinutes(-90), "time-value=\"-PT1H30M\""},
        };
    }

    @Test(dataProvider = "values")
    public void valuesAndFormatsAreKept(Object value, String saved) throws IOException {
        for (String format : FORMATS) {
            Sheet sheet = new Sheet("A", 1, 1);
            Style style = new Style();
            style.setDataStyle(format);
            sheet.getRange(0, 0).setValue("text");
            sheet.getRange(0, 0).setStyle(style);

            check(sheet, value, saved, format);
            check(OdsBuilder.roundTrip(sheet), value, saved, format);
        }
    }

    private static void check(Sheet sheet, Object value, String saved, String format) throws IOException {
        sheet.getRange(0, 0).setValue(value);
        String content = OdsBuilder.readEntry(OdsBuilder.save(sheet), "content.xml");
        assertTrue(content.contains(saved), content);
        Range loaded = OdsBuilder.roundTrip(sheet).getRange(0, 0);
        assertEquals(loaded.getValue(), value, format);
        boolean replaced = format == null || format.equals("@") || format.equals(ISO);
        String expected = !replaced ? format : value instanceof LocalDate ? ISO : null;
        assertEquals(loaded.getStyle().getDataStyle(), expected, format + " after writing " + value);
    }

    @Test(dataProvider = "values")
    public void theLocaleDoesNotChangeTheFile(Object value, String saved) throws IOException {
        Locale original = Locale.getDefault();
        try {
            for (String tag : new String[]{"th-TH-u-ca-buddhist-nu-thai", "ar-EG", "tr-TR"}) {
                Locale.setDefault(Locale.forLanguageTag(tag));
                valuesAndFormatsAreKept(value, saved);
            }
        } finally {
            Locale.setDefault(original);
        }
    }
}
