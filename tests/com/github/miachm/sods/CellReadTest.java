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

    @Test
    public void readsFollowRowsThatMove() throws Exception {
        Sheet sheet = new Sheet("A", 12, 1);
        for (int row = 2; row < 12; row++) {
            sheet.getRange(row, 0).setValue(row);
        }
        assertEquals(sheet.getRange(8, 0).getValue(), 8);
        sheet.deleteRows(0, 1); // shortens the repeated empty rows
        assertEquals(sheet.getRange(8, 0).getValue(), 9);
        sheet.deleteRows(2, 1);
        assertEquals(sheet.getRange(8, 0).getValue(), 10);
        sheet.insertRowBefore(0);
        assertEquals(sheet.getRange(8, 0).getValue(), 9);
        assertEquals(sheet.getRange(2, 0).getValue(), 2); // before the last read
        sheet.getRange(1, 0, 3, 1).setValue(0);
        sheet.trim();
        assertEquals(sheet.getRange(4, 0).getValue(), 5);
        Sheet copy = (Sheet) sheet.clone();
        copy.deleteRow(0);
        assertEquals(copy.getRange(4, 0).getValue(), 6);
        assertEquals(sheet.getRange(4, 0).getValue(), 5);
    }

    @Test
    public void aCloneDoesNotUseTheReadPositionOfTheOriginal() throws Exception {
        Sheet sheet = new Sheet("A", 5, 1);
        sheet.insertRowsBefore(2, 2);
        sheet.insertRowsBefore(5, 1);
        sheet.getRange(7, 0).setValue("x");
        sheet.deleteRows(4, 2);
        sheet.getRange(3, 0).getValue();
        Sheet copy = (Sheet) sheet.clone();
        copy.trim();
        copy.getRange(5, 0).setValue("y");
        copy.getRange(1, 0).setValue("z");
        assertNull(copy.getRange(2, 0).getValue());
    }

    @Test(timeOut = 10000)
    public void readingEveryCellOfDistinctRowsIsLinear() {
        int rows = 100000;
        Object[][] values = new Object[rows][1];
        for (int row = 0; row < rows; row++) {
            values[row][0] = row;
        }
        Sheet sheet = new Sheet("A", rows, 1);
        sheet.getDataRange().setValues(values);
        for (int row = 0; row < rows; row++) {
            assertEquals(sheet.getRange(row, 0).getValue(), row);
        }
    }
}
