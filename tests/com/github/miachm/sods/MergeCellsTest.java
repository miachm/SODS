package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.stream.Collectors;

import static org.testng.AssertJUnit.*;

public class MergeCellsTest {
    @Test
    public void testGetMergedCells() {
        Sheet sheet = new Sheet("A");
        sheet.appendRows(4);
        sheet.appendColumns(4);

        Range range = sheet.getRange(1,1);
        assertEquals(range.getMergedCells().length, 0);

        range = sheet.getRange(0,0,2,2);
        range.merge();
        range = sheet.getRange(2,2,2,2);
        range.merge();

        range = sheet.getRange(1,1);
        Range[] group = range.getMergedCells();
        assertEquals(group.length, 1);

        range = sheet.getDataRange();
        checkMergedCells(range);
    }


    @Test
    public void testMerge() {
        Sheet sheet = new Sheet("A");
        sheet.appendRows(4);
        sheet.appendColumns(4);

        Range range = sheet.getRange(0,0,2,2);
        range.merge();
        range = sheet.getRange(2,2,2,2);
        range.merge();

        Range[] group = range.getMergedCells();
        assertEquals(group.length, 1);

        range = sheet.getDataRange();
        checkMergedCells(range);

        try {
            range.merge();
        }
        catch (AssertionError e) {}

        range = sheet.getDataRange();
        checkMergedCells(range);
    }

    private void checkMergedCells(Range range)
    {
        Range[] group = range.getMergedCells();
        assertEquals(group.length, 2);
        assertEquals(group[0].getRow(), 0);
        assertEquals(group[0].getColumn(), 0);
        assertEquals(group[0].getLastRow(), 1);
        assertEquals(group[0].getLastColumn(), 1);

        assertEquals(group[1].getRow(), 2);
        assertEquals(group[1].getColumn(), 2);
        assertEquals(group[1].getLastRow(), 3);
        assertEquals(group[1].getLastColumn(), 3);
    }

    @Test
    public void split()
    {
        Sheet sheet = new Sheet("A");
        sheet.appendRows(4);
        sheet.appendColumns(4);

        Range range = sheet.getRange(0,0,2,2);
        range.merge();
        range = sheet.getRange(2,2,2,2);
        range.merge();

        range = sheet.getRange(0,0,2,2);
        range.split();
        assertEquals(sheet.getDataRange().getMergedCells().length, 1);

        range = sheet.getRange(0,0,2,2);
        range.merge();
        range = sheet.getRange(0,0,4,4);
        range.split();
        assertEquals(sheet.getDataRange().getMergedCells().length, 0);
    }

    @Test
    public void isPartOfMerge()
    {
        Sheet sheet = new Sheet("A");
        sheet.appendRows(4);
        sheet.appendColumns(4);

        Range range = sheet.getRange(0,0,2,2);
        range.merge();

        assertTrue(sheet.getDataRange().isPartOfMerge());
        assertFalse(sheet.getRange(2, 2, 2, 2).isPartOfMerge());

        assertTrue(sheet.getRange(1, 1).isPartOfMerge());
        assertTrue(sheet.getRange(1, 1, 2, 2).isPartOfMerge());
    }

    @Test
    public void mergeEmptiesTheCoveredCells() {
        Sheet sheet = new Sheet("A", 3, 2);
        sheet.getRange(1, 0).setValue("x");
        sheet.getRange(0, 0, 2, 2).merge();
        assertNull(sheet.getCell(1, 0).getValue()); // the stored cell, not the top-left one
        sheet.deleteRow(0);
        sheet.getRange(0, 0, 2, 2).split();
        assertNull(sheet.getRange(0, 0).getValue());
    }

    @Test
    public void eachMergeIsReportedOnceInRowOrder() {
        Sheet sheet = new Sheet("S", 4, 4);
        sheet.getRange(0, 2, 1, 2).merge(); // C1:D1
        sheet.getRange(0, 1, 3, 1).merge(); // B1:B3
        sheet.getRange(1, 2, 3, 1).merge(); // C2:C4
        String merges = Arrays.stream(sheet.getDataRange().getMergedCells())
                .map(range -> range.getRow() + "," + range.getColumn())
                .collect(Collectors.joining(" "));
        assertEquals("0,1 0,2 1,2", merges); // B1:B3, C1:D1, C2:C4
    }

    @Test
    public void mergesAndTheirNeighboursSurviveSaveAndLoad() throws Exception {
        Sheet sheet = new Sheet("S", 6, 5);
        sheet.getRange(1, 3).setValue("z");
        sheet.getRange(0, 0, 2, 3).merge();
        sheet.getRange(3, 0, 2, 2).merge();
        Sheet read = saveAndLoad(sheet);
        assertEquals("z", read.getRange(1, 3).getValue());
        assertEquals("0,0 2x3 3,0 2x2", merges(read));
    }

    @Test
    public void rowsInsideAMergeAreNotRepeated() throws Exception {
        Sheet sheet = new Sheet("S", 4, 1);
        sheet.getDataRange().merge();
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        String content = OfficeAnnotationsTest.readContentXml(out.toByteArray());
        assertFalse(content.contains("number-rows-repeated"));
        assertEquals("0,0 4x1", merges(saveAndLoad(sheet)));
    }

    private static Sheet saveAndLoad(Sheet sheet) throws Exception {
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        return new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0);
    }

    private static String merges(Sheet sheet) {
        StringBuilder result = new StringBuilder();
        for (Range range : sheet.getDataRange().getMergedCells()) { // in row order
            result.append(range.getRow()).append(',').append(range.getColumn()).append(' ')
                    .append(range.getNumRows()).append('x').append(range.getNumColumns()).append(' ');
        }
        return result.toString().trim();
    }
}
