package com.github.miachm.sods;

import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;

public class SetRowHeightsTest {
    private static Double[] heights(Sheet sheet) {
        Double[] h = new Double[sheet.getMaxRows()];
        for (int r = 0; r < h.length; r++) h[r] = sheet.getRowHeight(r);
        return h;
    }

    @Test
    public void middleRowAfterInsert() {
        Sheet sheet = new Sheet("A", 5, 1);
        sheet.insertRowBefore(1);
        sheet.setRowHeights(2, 1, 4.0);
        assertEquals(heights(sheet), new Double[]{null, null, 4.0, null, null, null});
    }

    @Test
    public void lastRowOfRepeatedRows() {
        Sheet sheet = new Sheet("A", 3, 1);
        sheet.setRowHeights(2, 1, 4.0);
        assertEquals(heights(sheet), new Double[]{null, null, 4.0});
    }
}
