// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Currency;

import static org.testng.Assert.assertEquals;

public class OfficeValueObjectsTest {
    private static final Currency EUR = Currency.getInstance("EUR");

    @Test
    public void missingValuesPrintAsEmpty() {
        assertEquals(new OfficeCurrency(EUR, null).toString(), "");
        assertEquals(OfficeCurrency.ofCode("BTC", null).toString(), "");
        assertEquals(new OfficePercentage((Double) null).toString(), "");
    }

    @Test
    public void missingValuesAreSavedAndLoaded() throws Exception {
        Object[][] values = {{new OfficeCurrency(EUR, null), new OfficePercentage((Double) null)}};
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(new Sheet("A", 1, 2));
        spread.getSheet(0).getDataRange().setValues(values);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        SpreadSheet loaded = new SpreadSheet(new ByteArrayInputStream(out.toByteArray()));
        assertEquals(loaded.getSheet(0).getDataRange().getValues(), values);
    }
}
