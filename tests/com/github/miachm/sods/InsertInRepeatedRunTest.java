// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.testng.Assert.assertEquals;

public class InsertInRepeatedRunTest {
    @Test
    public void widthsAndHeightsStayInPlace() throws Exception {
        Sheet sheet = new Sheet("S", 4, 4);
        sheet.setColumnWidths(1, 3, 10.0);
        sheet.setRowHeights(1, 3, 5.0);
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out); // reload stores equal widths and heights as one run
        Sheet read = new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0);
        read.insertColumnsBefore(2, 1);
        read.insertRowsBefore(2, 1);
        for (int i = 0; i < 5; i++) {
            boolean unsized = i == 0 || i == 2; // 0 was never sized and 2 is the inserted one
            Double width = unsized ? null : 10.0;
            Double height = unsized ? null : 5.0;
            assertEquals(read.getColumnWidth(i), width, "width " + i);
            assertEquals(read.getRowHeight(i), height, "height " + i);
        }
    }
}
