// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.util.Random;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;

public class UsedRangeTest {

    private static String bounds(Range range) {
        return range == null ? null : range.getRow() + "," + range.getColumn() + " "
                + range.getNumRows() + "x" + range.getNumColumns();
    }

    private static Sheet reload(Sheet sheet) throws Exception {
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        return new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0);
    }

    @Test
    public void stylesAloneAreNotContent() {
        Sheet sheet = new Sheet("S", 8, 6);
        sheet.getRange(0, 0, 8, 6).setFontBold(true);
        assertNull(sheet.getUsedRange());

        sheet.getRange(2, 1).setValue(1);
        sheet.getRange(4, 3).setFormula("1+1");
        sheet.getRange(5, 2).setAnnotation(new OfficeAnnotation("note", null));
        assertEquals(bounds(sheet.getUsedRange()), "2,1 4x3");

        Sheet link = new Sheet("L", 1, 1);
        link.getRange(0, 0).addLinkedValue(new LinkedValue("link", URI.create("https://example.org")));
        assertEquals(bounds(link.getUsedRange()), "0,0 1x1");
    }

    @Test
    public void mergedAreaCountsInFull() {
        Sheet sheet = new Sheet("S", 4, 4);
        sheet.getRange(1, 1, 2, 3).merge();
        assertNull(sheet.getUsedRange());
        sheet.getRange(1, 1).setValue("m");
        assertEquals(bounds(sheet.getUsedRange()), "1,1 2x3");
        assertEquals(bounds(sheet.getRange(2, 2, 2, 2).getUsedRange()), "2,2 1x2");
    }

    @Test
    public void matchesACellByCellScan() throws Exception {
        for (long seed = 0; seed < 300; seed++) {
            Random random = new Random(seed);
            Sheet sheet = new Sheet("S", 1 + random.nextInt(8), 1 + random.nextInt(8));
            for (int i = random.nextInt(8); i > 0; i--) {
                Range range = randomRange(sheet, random);
                switch (random.nextInt(7)) {
                    case 0:
                        range.setValue(random.nextBoolean() ? "v" : null);
                        break;
                    case 1:
                        range.setFormula("1+1");
                        break;
                    case 2:
                        range.setAnnotation(new OfficeAnnotation("note", null));
                        break;
                    case 3:
                        range.setFontBold(true);
                        break;
                    case 4:
                        if (range.getNumValues() > 1 && !range.isPartOfMerge()) {
                            range.merge();
                        }
                        break;
                    case 5:
                        sheet.insertRowsBefore(range.getRow(), 1 + random.nextInt(3));
                        break;
                    default:
                        sheet.insertColumnsBefore(range.getColumn(), 1 + random.nextInt(3));
                }
            }
            // saving folds equal neighbours into repeated runs
            for (Sheet s : new Sheet[] {sheet, reload(sheet)}) {
                for (int i = 0; i < 5; i++) {
                    Range range = randomRange(s, random);
                    assertEquals(bounds(range.getUsedRange()), bounds(scan(range)), "seed " + seed);
                }
            }
        }
    }

    private static Range randomRange(Sheet sheet, Random random) {
        int r = random.nextInt(sheet.getMaxRows());
        int c = random.nextInt(sheet.getMaxColumns());
        return sheet.getRange(r, c, 1 + random.nextInt(sheet.getMaxRows() - r),
                1 + random.nextInt(sheet.getMaxColumns() - c));
    }

    private static Range scan(Range range) {
        int firstRow = -1;
        int lastRow = -1;
        int firstColumn = Integer.MAX_VALUE;
        int lastColumn = -1;
        Object[][] values = range.getValues();
        String[][] formulas = range.getFormulas();
        OfficeAnnotation[][] annotations = range.getAnnotations();
        for (int i = 0; i < range.getNumRows(); i++) {
            for (int j = 0; j < range.getNumColumns(); j++) {
                if (values[i][j] != null || formulas[i][j] != null || annotations[i][j] != null) {
                    if (firstRow < 0) {
                        firstRow = i;
                    }
                    lastRow = i;
                    firstColumn = Math.min(firstColumn, j);
                    lastColumn = Math.max(lastColumn, j);
                }
            }
        }
        return firstRow < 0 ? null : range.getSheet().getRange(range.getRow() + firstRow,
                range.getColumn() + firstColumn, lastRow - firstRow + 1, lastColumn - firstColumn + 1);
    }
}
