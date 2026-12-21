// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.File;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;

public class CellReadTest {

    @Test
    public void readingACellKeepsRepeatedRows() throws Exception {
        Sheet sheet = new SpreadSheet(new File("resources/longRepeatRuns.ods")).getSheet("Rows");
        int storedRows = sheet.getRowsInternal().size(); // "x" in 20001 repeated rows, then "y"

        assertEquals(sheet.getRange(10000, 0).getValue(), "x");
        assertNull(sheet.getRange(10000, 0).getFormula());
        assertEquals(sheet.getRange(20001, 1).getValue(), "y");
        assertEquals(sheet.getRowsInternal().size(), storedRows);
    }

    @Test
    public void lastRowsAndUnstoredCellsAreRead() {
        Sheet sheet = new Sheet("A", 10, 4);
        sheet.getRange(9, 1).setValue("x");
        assertNull(sheet.getRange(10, 0, 0, 1).getValue()); // an empty range just past the end
        assertEquals(sheet.getRange(9, 1).getValue(), "x");
        sheet.deleteRows(0, 5);
        sheet.appendRow();
        assertEquals(sheet.getRange(4, 1).getValue(), "x");
        assertNull(sheet.getRange(4, 3).getValue()); // after the stored cells of a row
        assertEquals(sheet.getRange(4, 3).getStyle(), new Style());
        assertNull(sheet.getRange(5, 1).getAnnotation()); // the appended last row

        sheet.getRange(5, 2).setValue("y");
        assertEquals(sheet.getRange(5, 2).getValue(), "y");
    }

    @Test
    public void aCoveredCellReadsItsMerge() {
        Sheet sheet = new Sheet("A", 4, 2);
        sheet.getRange(0, 0).setValue("v");
        sheet.getRange(1, 0).setValue("hidden by the merge");
        sheet.getRange(0, 0, 2, 1).merge();
        assertEquals(sheet.getRange(1, 0).getValue(), "v");
    }
}
