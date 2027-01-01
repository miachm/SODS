// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.File;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertTrue;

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
    public void stylesOfUnstoredCellsAreDefault() {
        Sheet sheet = new Sheet("A", 1000, 3);
        sheet.getRange(1, 1).setFontBold(true);
        int storedRows = sheet.getRowsInternal().size();

        Style[][] styles = sheet.getDataRange().getStyles();
        for (int row = 0; row < 1000; row++) {
            for (int column = 0; column < 3; column++) {
                assertEquals(styles[row][column], sheet.getRange(row, column).getStyle());
            }
        }
        assertTrue(styles[1][1].isBold());
        assertEquals(sheet.getRowsInternal().size(), storedRows);
    }

    @Test
    public void stylesOfUnstoredCellsAreCopies() {
        Sheet sheet = new Sheet("A", 2, 2);
        Style[][] styles = sheet.getDataRange().getStyles();
        styles[0][0].setBold(true);
        assertFalse(styles[0][1].isBold());
        assertFalse(styles[1][0].isBold());
        assertFalse(sheet.getRange(0, 0).getStyle().isBold());
    }

    @Test
    public void everyStyleOfALoadedFileIsRead() throws Exception {
        for (Sheet sheet : new SpreadSheet(new File("resources/repeatedRows.ods")).getSheets()) {
            for (Style[] row : sheet.getDataRange().getStyles()) {
                for (Style style : row) {
                    assertNotNull(style);
                }
            }
        }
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
        Sheet sheet = new Sheet("A", 6, 1);
        sheet.getRange(3, 0).setValue("a");
        sheet.deleteRows(1, 2);
        sheet.appendRows(2);
        sheet.getRange(4, 0).getValue();
        Sheet copy = (Sheet) sheet.clone();
        copy.getRange(4, 0).setValue("b");
        copy.getRange(3, 0).setValue("c");
        assertEquals(copy.getRange(4, 0).getValue(), "b");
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
