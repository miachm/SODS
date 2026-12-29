// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.Arrays;
import java.util.function.Consumer;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;

public class CoveredCellWriteTest {

    /** One write for each way that Range visits its cells. */
    @DataProvider
    public Object[] writes() {
        return Arrays.<Consumer<Range>>asList(
                range -> range.setValue("n"),
                range -> range.setValues("n", "n", "n"),
                range -> range.forEach(cell -> cell.setValue("n")),
                range -> {
                    range.getCell(0, 0).setValue("n");
                    range.getCell(2, 0).setValue("n");
                }).toArray();
    }

    @Test(dataProvider = "writes")
    public void aMergeTakesOnlyWritesToItsTopLeftCell(Consumer<Range> write) {
        Sheet sheet = sheet();
        write.accept(sheet.getRange("A2:A4"));
        assertEquals(sheet.getRange("A1").getValue(), "v");
        assertEquals(sheet.getRange("A4").getValue(), "n");
        sheet.deleteRow(0); // removes the merge and shows the cells it covered
        assertNull(sheet.getRange("A1").getValue());

        sheet = sheet();
        write.accept(sheet.getRange("A1:A3"));
        assertEquals(sheet.getRange("A1").getValue(), "n");
    }

    @Test
    public void clearingKeepsTheMerge() {
        Sheet sheet = sheet();
        sheet.getRange("A2:A4").clear();
        assertEquals(sheet.getRange("A1").getValue(), "v");
        sheet.getRange("A1:A2").clear();
        assertNull(sheet.getRange("A1").getValue());
        assertEquals(sheet.getDataRange().getMergedCells().length, 1);
    }

    private static Sheet sheet() {
        Sheet sheet = new Sheet("A", 4, 1);
        sheet.getRange("A1").setValue("v");
        sheet.getRange("A1:A3").merge();
        return sheet;
    }
}
