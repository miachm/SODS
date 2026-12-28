// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.net.URI;

import static org.testng.Assert.assertEquals;

public class LinkOverMergeTest {

    @Test
    public void addingALinkOverMergedCellsAddsItOnceToEach() {
        Sheet sheet = new Sheet("A", 5, 3);
        sheet.getRange(0, 0, 2, 2).merge();
        sheet.getRange(2, 0, 2, 3).merge();
        LinkedValue link = new LinkedValue("text", URI.create("https://example.com/"));
        sheet.getDataRange().addLinkedValue(link);
        sheet.getDataRange().addLinkedValue(link);

        assertEquals(links(sheet, 0, 0), 2);
        assertEquals(links(sheet, 2, 0), 2);
        assertEquals(links(sheet, 0, 2), 2); // not merged
        assertEquals(links(sheet, 4, 2), 2);
    }

    private static int links(Sheet sheet, int row, int column) {
        return sheet.getRange(row, column).getLinkedValues()[0][0].size();
    }
}
