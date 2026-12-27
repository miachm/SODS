// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.net.URI;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;

public class ColumnsWithContentTest {

    @Test
    public void valuesFormulasAnnotationsAndLinksAreContent() throws Exception {
        Sheet sheet = new Sheet("A", 7, 9);
        sheet.getDataRange().setFontBold(true); // a style alone is not content
        sheet.getRange(1, 3).setValue("x");
        sheet.getRange(2, 0, 1, 9).setValue("x");
        sheet.getRange(3, 2).setFormula("=1+1");
        sheet.getRange(3, 5).setAnnotation(new OfficeAnnotation("note", null));
        sheet.getRange(4, 8).addLinkedValue(new LinkedValue("site", URI.create("http://example.com/")));
        sheet.getRange(5, 1).setValue("x");
        sheet.getRange(5, 1, 2, 3).merge(); // the covered cells count too

        for (Sheet s : new Sheet[]{sheet, OdsBuilder.roundTrip(sheet)}) {
            assertContent(s, 0, -1, -1);
            assertContent(s, 1, 3, 3);
            assertContent(s, 2, 0, 8);
            assertContent(s, 3, 2, 5);
            assertContent(s, 4, 8, 8);
            assertContent(s, 5, 1, 3);
            assertContent(s, 6, 1, 3);
        }
    }

    @Test
    public void aRowOutsideTheSheetIsRejected() {
        Sheet sheet = new Sheet("A", 2, 2);
        assertContent(sheet, 1, -1, -1);
        for (int row : new int[]{-1, 2}) {
            assertThrows(IndexOutOfBoundsException.class, () -> sheet.getFirstColumnWithContent(row));
            assertThrows(IndexOutOfBoundsException.class, () -> sheet.getLastColumnWithContent(row));
        }
    }

    private static void assertContent(Sheet sheet, int row, int first, int last) {
        assertEquals(sheet.getFirstColumnWithContent(row), first, "row " + row);
        assertEquals(sheet.getLastColumnWithContent(row), last, "row " + row);
    }
}
