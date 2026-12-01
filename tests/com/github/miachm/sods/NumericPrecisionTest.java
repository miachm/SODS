package com.github.miachm.sods;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.Currency;

import static org.testng.Assert.assertEquals;

public class NumericPrecisionTest {

    @DataProvider
    public Object[][] values() {
        return new Object[][]{
                {0.000015}, {1.5e-10}, {6.02214076e23}, {12345.678901}, {-0.1}, {1.0 / 3.0},
                {Double.MAX_VALUE}, {123456789012.5}, {Double.POSITIVE_INFINITY}, {Double.NEGATIVE_INFINITY},
        };
    }

    private static Object roundTrip(Object value) throws Exception {
        Sheet sheet = new Sheet("S", 1, 1);
        sheet.getRange(0, 0).setValue(value);
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        return new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0).getRange(0, 0).getValue();
    }

    @Test(dataProvider = "values")
    public void valuesRoundTripExactly(double value) throws Exception {
        assertEquals(roundTrip(value), value);
        assertEquals(((OfficePercentage) roundTrip(new OfficePercentage(value))).getValue(), value);
        assertEquals(((OfficeCurrency) roundTrip(new OfficeCurrency(Currency.getInstance("EUR"), value))).getValue(), value);
    }

    @Test
    public void officeValueIsXsdDouble() {
        assertEquals(OfficeValueType.parseDouble("1.5E-5"), 1.5e-5);
        assertEquals(OfficeValueType.parseDouble(" 42 "), 42.0);
        assertEquals(OfficeValueType.parseDouble("-INF"), Double.NEGATIVE_INFINITY);
        assertEquals(OfficeValueType.parseDouble(null), null);
        for (String bad : new String[]{"12abc", "1,5", "12,34", "1,234,", "0x1p3", "1d"})
            assertEquals(OfficeValueType.parseDouble(bad), null, bad);
        assertEquals(OfficeValueType.formatDouble(Double.POSITIVE_INFINITY), "INF");
        // written by SODS 1.10.2
        assertEquals(OfficeValueType.parseDouble("12,345.679"), 12345.679);
        assertEquals(OfficeValueType.parseDouble("-∞"), Double.NEGATIVE_INFINITY);
        assertEquals(OfficeValueType.parseDouble("Infinity"), Double.POSITIVE_INFINITY);
    }

    @Test
    public void negativeDurationsAreXsdDurations() throws Exception {
        Duration d = Duration.ofMinutes(-90);
        assertEquals(OfficeValueType.toXsdDuration(d), "-PT1H30M");
        assertEquals(roundTrip(Duration.ofMillis(-1500)), Duration.ofMillis(-1500));
        assertEquals(roundTrip(d), d);
    }
}
