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
    public void onlyTheCellsUnderAMergeAreCovered() throws Exception {
        Sheet sheet = new Sheet("A", 3, 4);
        sheet.getRange(0, 1, 2, 2).merge(); // B1:C2
        assertEquals(coveredCells(sheet), "C1 B2 C2");
        assertEquals(coveredCells(OdsBuilder.roundTrip(sheet)), "C1 B2 C2");
        assertTrue(sheet.getRange(1, 1, 1, 2).isCovered()); // B2:C2
        assertFalse(sheet.getRange(0, 1, 2, 2).isCovered()); // with the top-left cell
        assertFalse(sheet.getRange(1, 2, 2, 1).isCovered()); // C3 is not merged
        assertFalse(sheet.getRange(1, 2, 1, 2).isCovered()); // D2 is not merged
        assertFalse(sheet.getRange(1, 1, 0, 0).isCovered()); // no cells

        sheet.insertRowBefore(0);
        assertEquals(coveredCells(sheet), "C2 B3 C3");
        sheet.getDataRange().split();
        assertEquals(coveredCells(sheet), "");
    }

    private static String coveredCells(Sheet sheet) {
        StringBuilder result = new StringBuilder();
        for (int row = 0; row < sheet.getMaxRows(); row++) {
            for (int column = 0; column < sheet.getMaxColumns(); column++) {
                if (sheet.getRange(row, column).isCovered()) {
                    result.append((char) ('A' + column)).append(row + 1).append(' ');
                }
            }
        }
        return result.toString().trim();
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
    public void mergedAreaMovesWithInsertedAndDeletedRowsAndColumns() {
        Sheet sheet = new Sheet("S", 8, 8);
        sheet.getRange(3, 2, 2, 2).merge();
        sheet.deleteRow(0);
        assertEquals("2,2 2x2", merges(sheet));
        sheet.insertRowsBefore(0, 3);
        assertEquals("5,2 2x2", merges(sheet));
        sheet.deleteColumn(0);
        assertEquals("5,1 2x2", merges(sheet));
        sheet.insertColumnsBefore(0, 2);
        assertEquals("5,3 2x2", merges(sheet));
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

    @Test
    public void splitClonedAndLoadedMergesMoveOnTheirOwnSheet() throws Exception {
        Sheet sheet = new Sheet("S", 8, 4);
        sheet.getRange(0, 0, 2, 2).merge();
        sheet.getRange(4, 0, 2, 2).merge();
        sheet.getRange(0, 0, 2, 2).split();
        sheet.insertRowsBefore(1, 1); // inside the split area
        Sheet copy = (Sheet) sheet.clone();
        copy.insertRowsBefore(0, 1);
        assertEquals("5,0 2x2", merges(sheet));
        assertEquals("6,0 2x2", merges(copy));

        Sheet read = saveAndLoad(sheet);
        read.deleteRows(5, 2);
        read.getRange(5, 0, 2, 2).merge();
        read.insertRowsBefore(0, 1);
        assertEquals("6,0 2x2", merges(read));
    }

    @Test
    public void mergedAreaGrowsAndShrinksWithRowsAndColumnsInsideIt() {
        Sheet sheet = new Sheet("S", 6, 6);
        sheet.getRange(1, 1).setValue("m");
        sheet.getRange(1, 1, 2, 2).merge();
        sheet.insertRowsBefore(2, 2);
        sheet.insertColumnsBefore(3, 1); // at the merge's end: outside it
        sheet.insertColumnsBefore(2, 1);
        assertEquals("1,1 4x3", merges(sheet));
        assertEquals("m", sheet.getRange(4, 3).getValue());
        assertEquals("m", sheet.getRange(2, 1).getValue()); // inserted row
        assertEquals("m", sheet.getRange(1, 2).getValue()); // inserted column
        assertFalse(sheet.getRange(0, 0, 1, 7).isPartOfMerge()); // the row above the merge

        sheet.deleteRows(2, 2);
        assertEquals("1,1 2x3", merges(sheet));
        sheet.getRange(1, 1).setValue("n");
        assertEquals("n", sheet.getRange(2, 3).getValue());
        sheet.deleteColumns(2, 4);
        assertEquals("1,1 2x1", merges(sheet));
        sheet.deleteRows(2, 1); // the merge's last row leaves one cell
        assertEquals("", merges(sheet));
    }

    @Test
    public void oneEditResizesEveryMergeItCrosses() throws Exception {
        Sheet sheet = new Sheet("S", 6, 6);
        sheet.getRange(0, 2).setValue("a");
        sheet.getRange(1, 0).setValue("b");
        sheet.getRange(0, 2, 3, 2).merge();
        sheet.getRange(1, 0, 3, 2).merge();
        sheet.getRange(4, 0, 2, 2).merge(); // touches the one above
        sheet.insertRowsBefore(2, 2);
        sheet.insertColumnsBefore(2, 1); // at a merge's start: moves it
        assertEquals("0,3 5x2 1,0 5x2 6,0 2x2", merges(sheet));
        assertEquals("b", sheet.getRange(2, 1).getValue()); // inserted row
        assertNull(sheet.getRange(2, 2).getValue());
        assertEquals("a", sheet.getRange(2, 4).getValue());

        sheet.compact();
        Sheet read = saveAndLoad(sheet);
        read.deleteRows(1, 4); // the second merge loses its top row
        assertEquals("0,3 1x2 2,0 2x2", merges(read));
    }

    @Test
    public void insertBetweenTouchingMergesMovesOnlyTheSecond() {
        Sheet sheet = new Sheet("S", 4, 2);
        sheet.getRange(0, 0, 2, 2).merge();
        sheet.getRange(2, 0, 2, 2).merge();
        sheet.insertRowBefore(2);
        assertEquals("0,0 2x2 3,0 2x2", merges(sheet));
        sheet.deleteRows(3, 2); // the whole second merge
        assertEquals("0,0 2x2", merges(sheet));
    }

    @Test
    public void deletingTheTopLeftCellRemovesTheMerge() throws Exception {
        Sheet sheet = new Sheet("S", 4, 4);
        sheet.getRange(1, 1, 3, 3).merge(); // B2:D4
        sheet.compact();
        sheet.deleteRow(1);
        assertEquals("", merges(sheet));
        sheet.getRange(1, 2).setValue("x"); // was covered
        assertEquals("x", sheet.getRange(1, 2).getValue());
        sheet.getRange(0, 0, 2, 2).merge();
        sheet.deleteColumn(0);
        assertEquals("", merges(saveAndLoad(sheet)));
    }

    @Test(timeOut = 20000) // takes about 2 s
    public void insertsAndDeletesDoNotVisitEveryCell() {
        Sheet sheet = distinctRows(20000, 20);
        sheet.getRange(10, 0, 3, 2).merge();
        for (int i = 0; i < 2500; i++) {
            sheet.insertRowBefore(1); // moves it
            sheet.insertRowBefore(12); // grows it
            sheet.deleteRow(12);
            sheet.deleteRow(1);
        }
        assertEquals("10,0 3x2", merges(sheet));
        for (int row = 0; row < 20000; row += 2) {
            sheet.getRange(row, 2, 2, 2).merge();
        }
        sheet.deleteColumn(2); // removes 10000 merges at once
        assertEquals("10,0 3x2", merges(sheet));
    }

    @Test
    public void loadingAddsTheRowsAndColumnsOfMerges() throws Exception {
        String wideMerge = "<table:table-row><table:table-cell table:number-columns-spanned=\"4\"/></table:table-row>";
        Sheet sheet = loadMerges(wideMerge, "3x1", "2x1");
        assertEquals("0,0 1x4 1,0 3x1 1,1 2x1", merges(sheet));
        assertEquals(4, sheet.getMaxRows());
        assertEquals(4, sheet.getMaxColumns());

        sheet = loadMerges("", "3x2");
        assertEquals("0,0 3x2", merges(sheet));
        assertEquals("x", sheet.getRange(2, 1).getValue());
        assertEquals("0,0 3x2", merges(saveAndLoad(sheet)));

        // up to the sheet limits; the last merge is too much
        assertEquals("0,0 1048576x1", merges(loadMerges("", "1048576x1", "2x1")));
        assertEquals("0,0 1048570x1 0,1 2x1 0,2 2x1", merges(loadMerges("", "1048570x1", "2x1", "2x1", "3x1")));
        assertEquals("0,0 2x1", merges(loadMerges("", "2x1", "1048576x1")));
        assertEquals("0,0 1x16384", merges(loadMerges("", "1x16384")));
    }

    @Test
    public void loadingIgnoresAMergeThatGoesTooFar() throws Exception {
        for (String size : new String[]{"1048577x1", "1x16385", "61681x17", "262144x16384", "2147483647x2147483647"}) {
            Sheet sheet = loadMerges("", size);
            assertEquals("", merges(sheet));
            assertEquals(1, sheet.getMaxRows());
            assertEquals(1, sheet.getMaxColumns());
            assertEquals("x", sheet.getRange(0, 0).getValue());
        }
        String emptyRows = "<table:table-row table:number-rows-repeated=\"20000\"><table:table-cell/></table:table-row>";
        for (String size : new String[]{"1048576x1", "2147483647x1"}) {
            Sheet sheet = loadMerges(emptyRows, size);
            assertEquals("", merges(sheet));
            assertEquals(20001, sheet.getMaxRows());
            assertEquals("x", sheet.getRange(20000, 0).getValue());
        }
        assertEquals("", merges(loadMerges("", "1x1", "1x2147483647")));
    }

    /** Loads the rows, then a row where each cell has a merge of this size, such as 3x2 for 3 rows and 2 columns. */
    private static Sheet loadMerges(String rows, String... sizes) throws Exception {
        StringBuilder cells = new StringBuilder();
        for (String size : sizes) {
            String[] length = size.split("x");
            cells.append("<table:table-cell office:value-type=\"string\" table:number-rows-spanned=\"").append(length[0])
                    .append("\" table:number-columns-spanned=\"").append(length[1])
                    .append("\"><text:p>x</text:p></table:table-cell>");
        }
        return OdsBuilder.load("", "", rows + "<table:table-row>" + cells + "</table:table-row>");
    }

    private static Sheet saveAndLoad(Sheet sheet) throws Exception {
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        return new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0);
    }

    private static Sheet distinctRows(int rows, int columns) {
        Object[][] values = new Object[rows][columns];
        for (int row = 0; row < rows; row++) {
            Arrays.fill(values[row], row);
        }
        Sheet sheet = new Sheet("S", rows, columns);
        sheet.getDataRange().setValues(values);
        return sheet;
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
