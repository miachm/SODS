// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertTrue;

public class UniformWriteTest {

    @Test
    public void writingPartOfRepeatedRowsSplitsThemOnlyAtTheEdges() {
        Sheet sheet = new Sheet("A", 100000, 5);
        Color grey = new Color("#cccccc");
        sheet.getDataRange().setBackgroundColor(grey);
        sheet.getRange(10, 1, 50000, 3).setValue("x");
        sheet.getRange(20, 2, 10, 1).setFontBold(true);

        assertEquals(sheet.getRowsInternal().size(), 5); // edges at rows 10, 20, 30 and 50010
        int cells = 0;
        for (Row row : sheet.getRowsInternal()) {
            cells += row.cells.size();
        }
        assertEquals(cells, 13); // 1, 3, 5, 3 and 1 per stored row
        assertNull(sheet.getRange(9, 1).getValue());
        assertNull(sheet.getRange(10, 0).getValue());
        assertEquals(sheet.getRange(10, 1).getValue(), "x");
        assertEquals(sheet.getRange(50009, 3).getValue(), "x");
        assertNull(sheet.getRange(50009, 4).getValue());
        assertNull(sheet.getRange(50010, 3).getValue());
        assertTrue(sheet.getRange(29, 2).getStyle().isBold());
        assertFalse(sheet.getRange(30, 2).getStyle().isBold());
        assertFalse(sheet.getRange(20, 1).getStyle().isBold());
        assertFalse(sheet.getRange(20, 3).getStyle().isBold());
        assertEquals(sheet.getRange(20, 2).getStyle().getBackgroundColor(), grey);

        sheet.getRange(25, 1, 10, 1).setValue("y"); // ends inside another stored row
        assertEquals(sheet.getRange(24, 1).getValue(), "x");
        assertEquals(sheet.getRange(34, 1).getValue(), "y");
        assertEquals(sheet.getRange(35, 1).getValue(), "x");
    }

    @Test
    public void writingTheLastRowKeepsItsCellsTogether() {
        Sheet sheet = new Sheet("A", 2, 1000);
        sheet.getRange(1, 0, 1, 1000).setValue("x");
        assertEquals(sheet.getRowsInternal().get(1).cells.size(), 1);
        assertNull(sheet.getRange(0, 0).getValue());
        assertEquals(sheet.getRange(1, 999).getValue(), "x");
    }

    @Test
    public void writingACoveredCellChangesTheTopLeftCell() {
        Sheet sheet = new Sheet("A", 3, 3);
        sheet.getRange(0, 0, 2, 2).merge();
        sheet.getRange(1, 1, 2, 2).setValue("x");
        sheet.getRange(0, 0, 2, 2).split();
        assertEquals(sheet.getRange(0, 0).getValue(), "x");
        assertNull(sheet.getRange(1, 1).getValue());
        assertEquals(sheet.getRange(2, 2).getValue(), "x");
    }
}
