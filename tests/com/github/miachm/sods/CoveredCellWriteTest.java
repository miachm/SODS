// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.function.Consumer;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;

public class CoveredCellWriteTest {

    /** A write to A2:A4, where A1:A3 is merged, and the value of A4 after it. */
    @DataProvider
    public Object[][] writes() {
        return new Object[][]{
                write(Range::clear, null),
                write(range -> range.setValue("n"), "n"),
                write(range -> range.setValues("p", "q", "r"), "r"),
                write(range -> range.getCell(0, 0).setValue("n"), "w"),
                write(range -> range.getCell(0, 0).clear(), "w"),
                write(range -> range.forEach(cell -> cell.setValue("n")), "n"),
                write(range -> range.forEach(LogicalCell::clear), null),
        };
    }

    private static Object[] write(Consumer<Range> write, String lastValue) {
        return new Object[]{write, lastValue};
    }

    @Test(dataProvider = "writes")
    public void writingCoveredCellsKeepsTheMerge(Consumer<Range> write, String lastValue) {
        Sheet sheet = sheet();
        write.accept(sheet.getRange("A2:A4"));

        assertEquals(sheet.getRange("A1").getValue(), "v");
        assertEquals(sheet.getRange("A4").getValue(), lastValue);
        sheet.deleteRow(0); // removes the merge and shows the cells it covered
        assertNull(sheet.getRange("A1").getValue());
    }

    @Test
    public void aMergeTakesTheValueOfItsTopLeftCell() {
        Sheet sheet = sheet();
        sheet.getRange("A1:A3").setValues("p", null, null);
        assertEquals(sheet.getRange("A1").getValue(), "p");
        sheet.getRange("A1:A3").forEach(cell -> cell.setValue("row " + cell.getRow()));
        assertEquals(sheet.getRange("A1").getValue(), "row 0");
        sheet.getRange("A1:A2").clear();
        assertNull(sheet.getRange("A1").getValue());
        assertEquals(sheet.getDataRange().getMergedCells().length, 1);
    }

    private static Sheet sheet() {
        Sheet sheet = new Sheet("A", 4, 1);
        sheet.getRange("A1").setValue("v");
        sheet.getRange("A4").setValue("w");
        sheet.getRange("A1:A3").merge();
        return sheet;
    }
}
