package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.testng.Assert.assertNotEquals;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.fail;
import static org.testng.AssertJUnit.*;
import static org.testng.internal.junit.ArrayAsserts.assertArrayEquals;

public class SheetTest {
    private Random random = new Random();

    private Sheet saveAndLoad(Sheet sheet)
    {
        SpreadSheet spreadSheet = new SpreadSheet();
        spreadSheet.appendSheet(sheet);

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try {
            spreadSheet.save(outputStream);
        } catch (IOException e) {
            fail(e.getMessage());
        }

        ByteArrayInputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());

        SpreadSheet newSpreadSheet = null;
        try {
            newSpreadSheet = new SpreadSheet(inputStream);
        } catch (IOException e) {
            fail(e.getMessage());
        }

        return newSpreadSheet.getSheet(0);
    }

    private Sheet generateASheet() {
        Sheet sheet = new Sheet("A");
        sheet.insertRowsAfter(0, 9);
        sheet.insertColumnsAfter(0, 9);

        Range range = sheet.getDataRange();

        List<Integer> integers = new ArrayList<>();

        for (int i = 0; i < range.getNumValues(); i++) {
            integers.add(random.nextInt());
        }

        range.setValues(integers.toArray());
        return sheet;
    }

    private Sheet generateDeterministicSheet() {
        Sheet sheet = new Sheet("A");
        sheet.insertRowAfter(0);
        sheet.insertColumnAfter(0);

        sheet.getRange(0, 0).setValue(1);
        sheet.getRange(1, 0).setValue(2);
        sheet.getRange(0, 1).setValue(3);
        sheet.getRange(1, 1).setValue(4);
        return sheet;
    }

    @Test
    public void construct() throws Exception {
        Sheet sheet = new Sheet("A");
        assertEquals(sheet.getMaxRows(), 1);
        assertEquals(sheet.getMaxColumns(), 1);

        sheet = new Sheet("A", 4, 6);
        assertEquals(sheet.getMaxRows(), 4);
        assertEquals(sheet.getMaxColumns(), 6);
    }

    @Test
    public void testClear() throws Exception {
        Sheet sheet = generateASheet();
        int rows = sheet.getMaxRows();
        int columns = sheet.getMaxColumns();
        sheet.clear();
        assertEquals(sheet.getMaxRows(), rows);
        assertEquals(sheet.getMaxColumns(), columns);

        Range range = sheet.getDataRange();

        for (Object o : range.getValues()) {
            assertNotNull(o);
        }
    }

    @Test
    public void testClone() throws Exception {
        Sheet sheet = generateASheet();
        Sheet other = (Sheet) sheet.clone();

        assertEquals(sheet, other);
    }

    @Test
    public void testEquals() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        Sheet other = generateDeterministicSheet();
        assertEquals(sheet, other);
        sheet.getRange(0, 0).setValue(-1);

        boolean equals = sheet.equals(other);
        assertEquals(equals, false);
    }

    @Test
    public void testDeleteColumn() throws Exception {
        Sheet sheet = new Sheet("A");
        sheet.insertColumnAfter(0);
        sheet.getDataRange().setValues(1, 2);

        sheet.setColumnWidth(1, 6.5);
        sheet.deleteColumn(0);

        assertEquals(sheet.getMaxColumns(), 1);
        assertEquals(sheet.getRange(0, 0).getValue(), 2);
        assertEquals(sheet.getColumnWidth(0), 6.5);

        sheet.insertColumnAfter(0);
        sheet.insertColumnAfter(0);
        sheet.getDataRange().setValues(1, 2, 3);

        sheet.deleteColumn(2);

        assertEquals(sheet.getMaxColumns(), 2);
        assertEquals(sheet.getRange(0, 0).getValue(), 1);
    }

    @Test
    public void testDeleteColumns() throws Exception {
        Sheet sheet = new Sheet("A");
        sheet.insertColumnAfter(0);
        sheet.insertColumnAfter(0);
        sheet.getDataRange().setValues(1, 2, 3);

        sheet.deleteColumns(1, 2);

        assertEquals(sheet.getMaxColumns(), 1);
        assertEquals(sheet.getRange(0, 0).getValue(), 1);

        sheet.appendColumns(10);
        sheet.deleteColumns(6, 2);
        assertEquals(sheet.getMaxColumns(), 9);
    }

    @Test
    public void testDeleteRow() throws Exception {
        Sheet sheet = new Sheet("A");
        sheet.insertRowAfter(0);
        sheet.getDataRange().setValues(1, 2);

        sheet.setRowHeight(1, 4.4);
        sheet.deleteRow(0);

        assertEquals(sheet.getMaxRows(), 1);
        assertEquals(sheet.getRange(0, 0).getValue(), 2);
        assertEquals(sheet.getRowHeight(0), 4.4);

        sheet.insertRowAfter(0);
        sheet.insertRowAfter(0);
        sheet.getDataRange().setValues(1, 2, 3);

        sheet.deleteRow(2);

        assertEquals(sheet.getMaxRows(), 2);
        assertEquals(sheet.getRange(0, 0).getValue(), 1);
    }

    @Test
    public void testDeleteRows() throws Exception {
        Sheet sheet = new Sheet("A");
        sheet.insertRowAfter(0);
        sheet.insertRowAfter(0);
        sheet.getDataRange().setValues(1, 2, 3);

        sheet.deleteRows(1, 2);

        assertEquals(sheet.getMaxRows(), 1);
        assertEquals(sheet.getRange(0, 0).getValue(), 1);
    }

    @Test
    public void testGetDataRange() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        Range range = sheet.getDataRange();
        Object[][] solution = new Object[2][2];
        solution[0][0] = 1;
        solution[0][1] = 3;
        solution[1][0] = 2;
        solution[1][1] = 4;
        assertArrayEquals(range.getValues(), solution);
    }

    @Test
    public void testGetMaxColumns() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        assertEquals(sheet.getMaxColumns(), 2);
    }

    @Test
    public void testGetMaxRows() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        assertEquals(sheet.getMaxRows(), 2);
    }

    @Test
    public void testGetName() throws Exception {
        Sheet sheet = new Sheet("D");
        assertEquals(sheet.getName(), "D");
    }

    @Test
    public void testGetRangeCell() throws Exception {
        Sheet sheet = generateASheet();
        Object[][] values = sheet.getDataRange().getValues();
        for (int i = 0; i < values.length; i++) {
            for (int j = 0; j < values[i].length; j++) {
                assertEquals(values[i][j], sheet.getRange(i, j).getValue());
            }
        }
    }

    @Test
    public void testGetRangeRows() throws Exception {
        Sheet sheet = generateASheet();
        Object[][] values = sheet.getDataRange().getValues();
        for (int i = 0; i < values.length - 1; i++) {
            for (int j = 0; j < values[i].length - 1; j++) {
                Range range = sheet.getRange(i, j, 2);
                Object[][] v = range.getValues();
                assertEquals(values[i][j], v[0][0]);
                assertEquals(values[i + 1][j], v[1][0]);
            }
        }
    }

    @Test
    public void testGetRangeTable() throws Exception {
        Sheet sheet = generateASheet();
        Object[][] values = sheet.getDataRange().getValues();
        for (int i = 0; i < values.length - 1; i++) {
            for (int j = 0; j < values[i].length - 1; j++) {
                Range range = sheet.getRange(i, j, 2, 2);
                Object[][] v = range.getValues();
                assertEquals(values[i][j], v[0][0]);
                assertEquals(values[i + 1][j], v[1][0]);
                assertEquals(values[i][j + 1], v[0][1]);
                assertEquals(values[i + 1][j + 1], v[1][1]);
            }
        }
    }

    @Test
    public void testInsertColumnAfter() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        sheet.insertColumnAfter(0);
        assertEquals(sheet.getMaxColumns(), 3);
        sheet.insertColumnAfter(1);
        assertEquals(sheet.getMaxColumns(), 4);

        Object[][] list = sheet.getDataRange().getValues();
        assertEquals(list[0][0], 1);
        assertEquals(list[0][1], null);
        assertEquals(list[0][2], null);
        assertEquals(list[0][3], 3);
        assertEquals(list[1][0], 2);
        assertEquals(list[1][1], null);
        assertEquals(list[1][2], null);
        assertEquals(list[1][3], 4);
    }

    @Test
    public void testInsertColumnBefore() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        sheet.insertColumnBefore(1);
        assertEquals(sheet.getMaxColumns(), 3);
        sheet.insertColumnBefore(0);
        assertEquals(sheet.getMaxColumns(), 4);
        Object[][] list = sheet.getDataRange().getValues();
        assertEquals(list[0][0], null);
        assertEquals(list[0][1], 1);
        assertEquals(list[0][2], null);
        assertEquals(list[0][3], 3);
        assertEquals(list[1][0], null);
        assertEquals(list[1][1], 2);
        assertEquals(list[1][2], null);
        assertEquals(list[1][3], 4);
    }

    @Test
    public void testInsertColumnsAfter() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        sheet.insertColumnsAfter(1, 3);
        sheet.insertColumnsAfter(0, 2);
        assertEquals(sheet.getMaxColumns(), 7);

        Object[][] list = sheet.getDataRange().getValues();
        assertEquals(list[0][0], 1);
        assertEquals(list[0][1], null);
        assertEquals(list[0][2], null);
        assertEquals(list[0][3], 3);
        assertEquals(list[0][4], null);
        assertEquals(list[0][5], null);
        assertEquals(list[0][6], null);
        assertEquals(list[1][0], 2);
        assertEquals(list[1][1], null);
        assertEquals(list[1][2], null);
        assertEquals(list[1][3], 4);
        assertEquals(list[1][4], null);
        assertEquals(list[1][5], null);
        assertEquals(list[1][6], null);
    }

    @Test
    public void testInsertColumnsBefore() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        sheet.insertColumnsAfter(1, 3);
        sheet.insertColumnsAfter(0, 2);
        assertEquals(sheet.getMaxColumns(), 7);

        Object[][] list = sheet.getDataRange().getValues();
        assertEquals(list[0][0], 1);
        assertEquals(list[0][1], null);
        assertEquals(list[0][2], null);
        assertEquals(list[0][3], 3);
        assertEquals(list[0][4], null);
        assertEquals(list[0][5], null);
        assertEquals(list[0][6], null);
        assertEquals(list[1][0], 2);
        assertEquals(list[1][1], null);
        assertEquals(list[1][2], null);
        assertEquals(list[1][3], 4);
        assertEquals(list[1][4], null);
        assertEquals(list[1][5], null);
        assertEquals(list[1][6], null);
    }

    @Test
    public void testInsertRowAfter() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        sheet.insertRowAfter(0);
        assertEquals(sheet.getMaxRows(), 3);
        sheet.insertRowAfter(1);
        assertEquals(sheet.getMaxRows(), 4);
        Object[][] list = sheet.getDataRange().getValues();
        assertEquals(list[0][0], 1);
        assertEquals(list[1][0], null);
        assertEquals(list[2][0], null);
        assertEquals(list[3][0], 2);
        assertEquals(list[0][1], 3);
        assertEquals(list[1][1], null);
        assertEquals(list[2][1], null);
        assertEquals(list[3][1], 4);
    }

    @Test
    public void testInsertRowBefore() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        sheet.insertRowBefore(1);
        assertEquals(sheet.getMaxRows(), 3);
        sheet.insertRowBefore(0);
        assertEquals(sheet.getMaxRows(), 4);
        Object[][] list = sheet.getDataRange().getValues();
        assertEquals(list[0][0], null);
        assertEquals(list[1][0], 1);
        assertEquals(list[2][0], null);
        assertEquals(list[3][0], 2);
        assertEquals(list[0][1], null);
        assertEquals(list[1][1], 3);
        assertEquals(list[2][1], null);
        assertEquals(list[3][1], 4);
    }

    @Test
    public void testInsertRowsBefore() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        sheet.insertRowsAfter(1, 3);
        sheet.insertRowsAfter(0, 2);
        assertEquals(sheet.getMaxRows(), 7);

        Object[][] list = sheet.getDataRange().getValues();
        assertEquals(list[0][0], 1);
        assertEquals(list[1][0], null);
        assertEquals(list[2][0], null);
        assertEquals(list[3][0], 2);
        assertEquals(list[4][0], null);
        assertEquals(list[5][0], null);
        assertEquals(list[6][0], null);
        assertEquals(list[0][1], 3);
        assertEquals(list[1][1], null);
        assertEquals(list[2][1], null);
        assertEquals(list[3][1], 4);
        assertEquals(list[4][1], null);
        assertEquals(list[5][1], null);
        assertEquals(list[6][1], null);
    }

    @Test
    public void testInsertRowsAfter() throws Exception {
        Sheet sheet = generateDeterministicSheet();
        sheet.insertRowsAfter(1, 3);
        sheet.insertRowsAfter(0, 2);
        assertEquals(sheet.getMaxRows(), 7);

        Object[][] list = sheet.getDataRange().getValues();
        assertEquals(list[0][0], 1);
        assertEquals(list[1][0], null);
        assertEquals(list[2][0], null);
        assertEquals(list[3][0], 2);
        assertEquals(list[4][0], null);
        assertEquals(list[5][0], null);
        assertEquals(list[6][0], null);
        assertEquals(list[0][1], 3);
        assertEquals(list[1][1], null);
        assertEquals(list[2][1], null);
        assertEquals(list[3][1], 4);
        assertEquals(list[4][1], null);
        assertEquals(list[5][1], null);
        assertEquals(list[6][1], null);
    }

    @Test
    public void testCompareTo() throws Exception {
        Sheet a = new Sheet("A");
        Sheet b = new Sheet("B");

        assertTrue(a.compareTo(b) < 0);
        assertTrue(b.compareTo(a) > 0);
    }

    @Test
    public void testAppendRow() throws Exception {
        Sheet a = new Sheet("A");
        a.getDataRange().setValue(1);
        a.appendRow();
        a.appendRow();
        a.appendRow();

        assertEquals(a.getMaxRows(), 4);
        assertEquals(a.getRange(0, 0).getValue(), 1);
    }

    @Test
    public void testAppendRows() throws Exception {
        Sheet a = new Sheet("A");
        a.getDataRange().setValue(1);
        a.appendRows(3);

        assertEquals(a.getMaxRows(), 4);
        assertEquals(a.getRange(0, 0).getValue(), 1);
    }

    @Test
    public void testAppendColumn() throws Exception {
        Sheet a = new Sheet("A");
        a.getDataRange().setValue(1);
        a.appendColumn();
        a.appendColumn();
        a.appendColumn();

        assertEquals(a.getMaxColumns(), 4);
        assertEquals(a.getRange(0, 0).getValue(), 1);
    }

    @Test
    public void testAppendColumns() throws Exception {
        Sheet a = new Sheet("A");
        a.getDataRange().setValue(1);
        a.appendColumns(3);

        assertEquals(a.getMaxColumns(), 4);
        assertEquals(a.getRange(0, 0).getValue(), 1);
    }

    @Test
    public void testSetColumnWidth() throws Exception {
        Sheet a = new Sheet("A");
        a.appendColumns(3);

        double[] widths = {23.43, 12.412, 4.31, 9.42};
        for (int i = 0; i < 4; i++)
            a.setColumnWidth(i, widths[i]);

        for (int i = 0; i < 4; i++)
            assertEquals(widths[i], a.getColumnWidth(i));

        a.setColumnWidth(1, null);
        assertNull(a.getColumnWidth(1));

        try {
            a.setColumnWidth(2, -1.0);
            fail();
        } catch (IllegalArgumentException e) {
        }

        try {
            a.setColumnWidth(-2, 3.0);
            fail();
        } catch (IndexOutOfBoundsException e) {
        }

        try {
            a.setColumnWidth(4, 3.0);
            fail();
        } catch (IndexOutOfBoundsException e) {
        }
    }

    @Test
    public void testSetColumnWidths() throws Exception {
        Sheet a = new Sheet("A");
        a.getDataRange().setValue(1);
        a.appendColumns(3);
        a.setColumnWidths(0, 3, 23.43);

        for (int i = 0; i < 3; i++)
            assertEquals(23.43, a.getColumnWidth(i));

        try {
            a.getColumnWidth(4);
            fail();
        }
        catch (IndexOutOfBoundsException e) {}
    }


    @Test
    public void testSetRowHeight() throws Exception {
        Sheet a = new Sheet("A");
        a.getDataRange().setValue(1);
        a.appendRows(3);

        double[] heights = {23.43, 12.412, 4.31, 9.42};
        for (int i = 0; i < 4; i++)
            a.setRowHeight(i, heights[i]);

        for (int i = 0; i < 4; i++)
            assertEquals(heights[i], a.getRowHeight(i));

        a.setRowHeight(1, null);
        assertNull(a.getRowHeight(1));

        try {
            a.setRowHeight(2, -1.0);
            fail();
        } catch (IllegalArgumentException e) {
        }

        try {
            a.setRowHeight(-2, 3.0);
            fail();
        } catch (IndexOutOfBoundsException e) {
        }

        try {
            a.setRowHeight(4, 3.0);
            fail();
        } catch (IndexOutOfBoundsException e) {
        }
    }

    @Test
    public void testSetRowHeights() throws Exception {
        Sheet a = new Sheet("A");
        a.getDataRange().setValue(1);
        a.appendRows(3);
        a.setRowHeights(0, 3, 23.43);

        for (int i = 0; i < 3; i++)
            assertEquals(23.43, a.getRowHeight(i));

        try {
            a.getRowHeight(4);
            fail();
        }
        catch (IndexOutOfBoundsException e) {}
    }

    @Test
    public void testIsProtected() throws Exception {
        Sheet sheet = new Sheet("A");
        assertFalse(sheet.isProtected());
        sheet.setPassword("AAA");
        assertTrue(sheet.isProtected());
    }

    @Test
    public void testSetPassword() throws Exception {
        Sheet sheet = new Sheet("A");
        assertFalse(sheet.isProtected());
        sheet.setPassword("AAA");
        sheet = saveAndLoad(sheet);
        assertTrue(sheet.isProtected());
    }

    @Test
    public void testLoadPassword() throws Exception {
        SpreadSheet spreadSheet = new SpreadSheet(new File("resources/protected.ods"));
        Sheet sheet = spreadSheet.getSheet(0);
        assertTrue(sheet.isProtected());
    }

    @Test
    public void testSaveAndLoadWithTab() throws Exception {
        String text = "test\ttest";
        SpreadSheet spread = new SpreadSheet();
        Sheet sheet = new Sheet("A");
        spread.appendSheet(sheet);
        Range cell = sheet.getRange(0, 0);
        cell.setValue(text);
        sheet = saveAndLoad(sheet);
        assertEquals(text, sheet.getRange(0,0).getValue());
    }

    @Test
    public void testSetValueOnLastRowAfterLoadingRepeatedRows() throws Exception {
        Sheet sheet = new Sheet("A", 4, 1);
        sheet.getDataRange().setValues("x", "x", "x", "x");
        sheet = saveAndLoad(sheet);
        sheet.getRange(3, 0).setValue("y");

        assertEquals("x", sheet.getRange(2, 0).getValue());
        assertEquals("y", sheet.getRange(3, 0).getValue());
    }

    @Test
    public void testClearOnLastRowAfterLoadingRepeatedRows() throws Exception {
        Sheet sheet = new Sheet("A", 4, 1);
        sheet.getDataRange().setValues("x", "x", "x", "x");
        sheet = saveAndLoad(sheet);
        sheet.getRange(3, 0).clear();

        assertEquals("x", sheet.getRange(2, 0).getValue());
        assertNull(sheet.getRange(3, 0).getValue());
    }

    @Test
    public void testSetValueOnLastRowAfterLoadingTrailingRepeatedRows() throws Exception {
        Sheet sheet = new Sheet("A", 4, 1);
        sheet.getDataRange().setValues("h", "x", "x", "x");
        sheet = saveAndLoad(sheet);
        sheet.getRange(3, 0).setValue("y");

        assertEquals("x", sheet.getRange(2, 0).getValue());
        assertEquals("y", sheet.getRange(3, 0).getValue());
    }

    @Test
    public void equalSheetsHaveEqualHashCodes() {
        Sheet a = new Sheet("A", 0, 3);
        a.appendRow(); // rows appended one by one are stored as separate runs
        a.appendRow();
        a.appendRow();
        Sheet b = new Sheet("A", 3, 3);
        a.getRange(0, 0).setValue("x");
        b.getRange(0, 0).setValue("x");

        // hash first: equals() compacts both sheets
        assertEquals(a.hashCode(), b.hashCode());
        assertEquals(a, b);
    }

    @Test
    public void indexesAndCountsOutOfRangeAreRejected() {
        Sheet sheet = new Sheet("A", 3, 3);
        assertThrows(IndexOutOfBoundsException.class, () -> sheet.deleteRows(1, Integer.MAX_VALUE));
        assertThrows(IndexOutOfBoundsException.class, () -> sheet.deleteColumns(1, Integer.MAX_VALUE));
        assertThrows(IndexOutOfBoundsException.class, () -> sheet.insertRowsBefore(-1, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> sheet.insertColumnsBefore(-1, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> sheet.insertRowsAfter(-1, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> sheet.insertRowsAfter(Integer.MAX_VALUE, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> sheet.insertColumnsAfter(Integer.MAX_VALUE, 1));
        assertThrows(IllegalArgumentException.class, () -> sheet.insertRowsBefore(0, Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> sheet.insertColumnsBefore(0, Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> sheet.appendRows(Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> sheet.appendColumns(Integer.MAX_VALUE));
        assertThrows(IndexOutOfBoundsException.class, () -> sheet.getRange(1, 0, Integer.MAX_VALUE, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> sheet.getRange(0, 1, 1, Integer.MAX_VALUE));
        assertEquals(3, sheet.getMaxRows());
        assertEquals(3, sheet.getMaxColumns());
    }

    @Test
    public void sheetsWithTheSameCellsAreEqualWhateverTheWriteOrder() {
        Sheet a = new Sheet("A", 3, 3);
        a.getDataRange().setValue("x");
        a.setColumnWidths(0, 3, 1.0);
        Sheet b = new Sheet("A", 3, 3);
        b.getRange(1, 1, 2, 2).setValue("x");
        b.setColumnWidths(1, 2, 1.0);
        b.hashCode(); // compacts rows, cells and columns into runs of two
        b.getRange(0, 0, 1, 3).setValue("x");
        b.getRange(1, 0, 2, 1).setValue("x");
        b.setColumnWidth(0, 1.0);
        assertEquals(a, b);
    }

    @Test(timeOut = 20000) // takes under 1 s; folding one item at a time took about 35 s
    public void compactingIsLinear() {
        int rows = 500000;
        Object[][] values = new Object[rows][1];
        for (Object[] row : values) {
            row[0] = "x";
        }
        Sheet sheet = new Sheet("A", rows, 1);
        sheet.getDataRange().setValues(values);
        sheet.hashCode(); // compacts
        assertEquals("x", sheet.getRange(rows - 1, 0).getValue());
    }

    @Test
    public void sheetsWithRowsOrColumnsRepeatedDifferentlyAreNotEqual() {
        Sheet a = new Sheet("A", 3, 1);
        a.getDataRange().setValues("a", "b", "b");
        Sheet b = new Sheet("A", 3, 1);
        b.getDataRange().setValues("a", "a", "b");
        assertNotEquals(a, b);

        Sheet c = new Sheet("A", 1, 3);
        c.setColumnWidth(0, 1.0);
        c.setColumnWidths(1, 2, 2.0);
        Sheet d = new Sheet("A", 1, 3);
        d.setColumnWidths(0, 2, 1.0);
        d.setColumnWidth(2, 2.0);
        assertNotEquals(c, d);
    }

    @Test
    public void eachCellOfARunKeepsItsColumnStyle() {
        Sheet sheet = new Sheet("A", 1, 4);
        Style bold = new Style();
        bold.setBold(true);
        sheet.setDefaultColumnCellStyle(2, bold);
        sheet.getRange(0, 3).setValue("x");
        Sheet read = saveAndLoad(sheet); // A1:C1 are saved as one run of empty cells
        assertFalse(read.getRange(0, 1).getStyle().isBold());
        assertTrue(read.getRange(0, 2).getStyle().isBold());
    }

    @Test
    public void aRowDefaultStyleWinsOverAColumnDefaultStyle() throws Exception {
        Sheet sheet = new Sheet("A", 2, 2);
        Style bold = new Style();
        bold.setBold(true);
        sheet.setDefaultColumnCellStyle(1, bold);
        sheet.getRange(0, 0).setFontItalic(true);
        sheet.getRange(1, 1).setValue("x"); // written without a style name
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);

        // give row 2 the italic style of A1 as its default cell style
        byte[] ods = editContentXml(out.toByteArray(), content -> {
            String italic = content.split("<table:table-cell table:style-name=\"", 2)[1].split("\"", 2)[0];
            int row2 = content.indexOf("<table:table-row", content.indexOf("<table:table-row") + 1);
            return content.substring(0, row2) + "<table:table-row table:default-cell-style-name=\"" + italic + "\""
                    + content.substring(row2 + "<table:table-row".length());
        });
        Style read = new SpreadSheet(new ByteArrayInputStream(ods)).getSheet(0).getRange(1, 1).getStyle();
        assertTrue(read.isItalic()); // ODF 1.3 part 3, 19.619
        assertFalse(read.isBold());
    }

    private static byte[] editContentXml(byte[] ods, java.util.function.UnaryOperator<String> edit) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(ods));
             ZipOutputStream out = new ZipOutputStream(result)) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    bytes.write(buffer, 0, read);
                }
                byte[] data = bytes.toByteArray();
                if (entry.getName().equals("content.xml")) {
                    data = edit.apply(new String(data, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                }
                out.putNextEntry(new ZipEntry(entry.getName()));
                out.write(data);
                out.closeEntry();
            }
        }
        return result.toByteArray();
    }

    @Test
    public void clearedCellsEqualCellsNeverWritten() {
        Sheet empty = new Sheet("A", 4, 3);
        Sheet cleared = new Sheet("A", 4, 3);
        cleared.getRange(1, 1).setValue("x");
        cleared.getRange(1, 1).clear();
        Sheet split = new Sheet("A", 4, 3);
        split.getRange(0, 0, 2, 2).merge();
        split.getRange(0, 0, 2, 2).split();
        assertEquals(cleared, empty);
        assertEquals(empty, split);
        assertEquals(cleared.hashCode(), empty.hashCode());
        assertEquals(split.hashCode(), empty.hashCode());

        empty.getRange(1, 2).setValue("end");
        cleared.getRange(1, 2).setValue("end");
        assertEquals(cleared, empty);
        assertEquals(cleared.hashCode(), empty.hashCode());
        cleared.getRange(1, 1).setFontBold(true); // a style is content
        assertNotEquals(cleared, empty);
        assertNotEquals(empty, cleared);
    }

    @Test
    public void sizesAreComparedHoweverRowsAndColumnsAreStored() {
        Sheet plain = new Sheet("A", 3, 3);
        Sheet sized = new Sheet("A", 3, 3);
        sized.setRowHeight(1, 9.0);
        assertNotEquals(sized, plain);
        sized.setRowHeight(1, null);
        sized.setColumnWidth(1, 9.0);
        assertNotEquals(sized, plain);
        sized.setColumnWidth(1, null);

        int stored = sized.columns.size();
        assertEquals(sized, plain);
        assertEquals(sized.hashCode(), plain.hashCode());
        assertEquals(sized.columns.size(), stored); // comparing only reads
    }

    @Test
    public void aValueAfterTheStoredCellsIsCompared() {
        Sheet[] sheets = {new Sheet("A", 1, 1), new Sheet("A", 1, 1)};
        for (Sheet sheet : sheets) {
            sheet.appendColumns(2);
            sheet.insertRowsAfter(0, 1); // a row without stored cells
        }
        sheets[1].getRange(1, 2).setValue("x");
        assertNotEquals(sheets[0], sheets[1]);
        assertNotEquals(sheets[1], sheets[0]);
    }

    @Test
    public void savingDoesNotChangeTheHashOfMergedCells() throws Exception {
        Sheet saved = new Sheet("A", 1, 4);
        saved.getDataRange().merge();
        Sheet unsaved = (Sheet) saved.clone();
        OdsBuilder.save(saved); // joins the covered cells into one repeated cell
        assertEquals(saved, unsaved);
        assertEquals(saved.hashCode(), unsaved.hashCode());
    }
}
