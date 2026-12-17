// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.List;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNotSame;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertSame;

public class CloneIndependenceTest {

    private static Sheet sampleSheet() {
        Sheet sheet = new Sheet("Data", 4, 4);
        sheet.getRange(0, 0).setValue("a");
        sheet.getRange(1, 1).setFontBold(true);
        sheet.getRange(2, 0, 2, 2).merge();
        sheet.setColumnWidth(0, 30.0);
        return sheet;
    }

    @Test
    public void editingACloneLeavesTheOriginal() throws Exception {
        Sheet original = sampleSheet();
        Sheet copy = (Sheet) original.clone();
        assertEquals(copy, original);

        copy.getRange(0, 0).setValue("changed");
        copy.getRange(1, 1).setFontItalic(true);
        copy.setColumnWidth(0, 10.0);
        copy.appendRow();
        copy.getRange(2, 0).setValue("merged");
        assertEquals(copy.getRange(2, 1).getValue(), "merged");
        copy.getRange(2, 0, 2, 2).split();
        assertEquals(original, sampleSheet());

        Sheet orphan = new Sheet("O", 5, 3);
        orphan.getRange(1, 0, 2, 2).merge();
        orphan.deleteRow(1); // the merge's anchor row
        ((Sheet) orphan.clone()).getRange(1, 0).setValue("x");
        assertNull(orphan.getRange(1, 0).getValue());
    }

    // the fields copy() must carry over
    private static String chartAndImage(Sheet sheet) {
        Chart chart = sheet.getCharts().get(0);
        ChartSeries series = chart.getSeries().get(0);
        SheetImage image = sheet.getImages().get(0);
        return chart.getTitle() + chart.getXAxis().getStyle().getGraphicProperties().getFill() + series.getValues()
                + series.getStyle().getGraphicProperties().getFill() + image.getWidth() + image.getAnchorRow();
    }

    @Test
    public void chartsAndImagesAreCopied() throws Exception {
        Sheet original = sampleSheet();
        Chart chart = new Chart();
        chart.setTitle("t");
        ChartStyle style = new ChartStyle();
        style.getGraphicProperties().setFill("solid");
        chart.getXAxis().setStyle(style);
        ChartSeries series = new ChartSeries();
        series.addValue(1);
        series.setStyle(style);
        chart.addSeries(series);
        original.addChart(chart);
        original.addImage(original.getRange(1, 2), new byte[]{1}, "image/png").setWidth("2cm");

        Sheet copy = (Sheet) original.clone();
        assertEquals(chartAndImage(copy), chartAndImage(original));
        assertSame(copy.getCharts().get(0).getSheet(), copy);
        assertSame(chart.getSheet(), original);
        assertNotSame(copy.getCharts().get(0).getSeries().get(0), series);
        assertNotSame(copy.getImages().get(0), original.getImages().get(0));
    }

    @Test
    public void spreadSheetCloneCopiesSheetsAndMacros() throws Exception {
        SpreadSheet original = new SpreadSheet();
        original.appendSheet(sampleSheet());
        original.addMacro(new Macro("m", "code"));

        SpreadSheet copy = (SpreadSheet) original.clone();
        copy.getSheet(0).getRange(0, 0).setValue("changed");
        copy.appendSheet(new Sheet("Other"));
        copy.getMacros().get(0).setCode("x");
        copy.addMacro(new Macro("n", "c"));

        assertEquals(original.getNumSheets(), 1);
        assertEquals(original.getSheet(0).getRange(0, 0).getValue(), "a");
        assertEquals(original.getMacros(), Collections.singletonList(new Macro("m", "code")));
    }

    // splitting a repeated run copies its cells, which must not share state
    @Test
    public void splitCellsDoNotShareStyleOrLinks() throws Exception {
        Sheet sheet = new Sheet("S", 3, 3);
        sheet.getDataRange().setFontBold(true);
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out); // equal neighbours are saved as one repeated run
        Sheet loaded = new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0);

        loaded.getRange(1, 1).setFontItalic(true);
        assertFalse(loaded.getRange(1, 2).getStyle().isItalic());
        assertFalse(loaded.getRange(2, 1).getStyle().isItalic());

        List<LinkedValue> links = Collections.singletonList(new LinkedValue("x", loaded)); // fails if shared
        for (Sheet s : new Sheet[] {sheet, loaded}) { // single cells, then a repeated run
            s.getRange(0, 0, 1, 2).setLinkedValues(links);
            s.getRange(0, 1).addLinkedValue(new LinkedValue("y", s));
            assertEquals(s.getRange(0, 0).getLinkedValues()[0][0].size(), 1);
        }
    }
}
