// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.testng.Assert.assertEquals;

/**
 * Random edits to a Sheet and a plain model must agree, also after save/load.
 * -Dfuzz.seeds=N runs N seeds (default 200); -Dfuzz.seed=N replays one.
 */
public class RandomizedSheetModelTest {

    private static final class Model {
        final List<List<Object>> cells = new ArrayList<>();
        final List<Double> widths = new ArrayList<>();
        final List<Double> heights = new ArrayList<>();

        int rows() {
            return cells.size();
        }

        int cols() {
            return widths.size();
        }

        void insertRows(int at, int n) {
            for (int i = 0; i < n; i++) {
                List<Object> row = new ArrayList<>();
                for (int c = 0; c < cols(); c++) {
                    row.add(null);
                }
                cells.add(at, row);
                heights.add(at, null);
            }
        }

        void insertCols(int at, int n) {
            for (int i = 0; i < n; i++) {
                for (List<Object> row : cells) {
                    row.add(at, null);
                }
                widths.add(at, null);
            }
        }
    }

    @Test
    public void sheetMatchesModel() throws Exception {
        Integer only = Integer.getInteger("fuzz.seed");
        if (only != null) {
            run(only);
        } else {
            for (long seed = 0; seed < Integer.getInteger("fuzz.seeds", 200); seed++) {
                run(seed);
            }
        }
    }

    private static Object randomValue(Random random) {
        switch (random.nextInt(4)) {
            case 0:
                return null;
            case 1:
                return (double) random.nextInt(3);
            case 2:
                return "s" + random.nextInt(3);
            default:
                return random.nextBoolean();
        }
    }

    private static Double randomSize(Random random) {
        return random.nextInt(3) == 0 ? null : (double) (1 + random.nextInt(2));
    }

    private static void run(long seed) throws Exception {
        Random random = new Random(seed);
        int startRows = 1 + random.nextInt(6);
        int startCols = 1 + random.nextInt(6);
        Sheet sheet = new Sheet("S", startRows, startCols);
        Model model = new Model();
        model.insertCols(0, startCols);
        model.insertRows(0, startRows);
        List<String> log = new ArrayList<>();
        try {
            for (int step = 0; step < 60; step++) {
                log.add(step(random, sheet, model));
                assertMatchesModel(sheet, model);
            }
            SpreadSheet spread = new SpreadSheet();
            spread.appendSheet(sheet);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            spread.save(out);
            log.add("save/load");
            assertLoaded(new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0), model);
        } catch (Exception | AssertionError e) {
            throw new AssertionError("seed " + seed + " after " + log, e);
        }
    }

    private static String step(Random random, Sheet sheet, Model model) {
        int rows = model.rows(); // deletes keep at least one row and column
        int cols = model.cols();
        switch (random.nextInt(9)) {
            case 0:
            case 1: {
                int r = random.nextInt(rows);
                int c = random.nextInt(cols);
                int h = 1 + random.nextInt(rows - r);
                int w = 1 + random.nextInt(cols - c);
                Object v = randomValue(random);
                sheet.getRange(r, c, h, w).setValue(v);
                for (int i = r; i < r + h; i++) {
                    for (int j = c; j < c + w; j++) {
                        model.cells.get(i).set(j, v);
                    }
                }
                return "fill " + r + "," + c + " " + h + "x" + w + "=" + v;
            }
            case 2: {
                int r = random.nextInt(rows);
                int c = random.nextInt(cols);
                Object v = randomValue(random);
                sheet.getRange(r, c).forEach(cell -> cell.setValue(v));
                model.cells.get(r).set(c, v);
                return "forEach " + r + "," + c + "=" + v;
            }
            case 3: {
                int r = random.nextInt(rows + 1);
                int n = 1 + random.nextInt(3);
                sheet.insertRowsBefore(r, n);
                model.insertRows(r, n);
                return "insertRows " + r + " " + n;
            }
            case 4: {
                int c = random.nextInt(cols + 1);
                int n = 1 + random.nextInt(3);
                sheet.insertColumnsBefore(c, n);
                model.insertCols(c, n);
                return "insertCols " + c + " " + n;
            }
            case 5: {
                if (rows == 1) {
                    return "skip deleteRows";
                }
                int r = random.nextInt(rows);
                int n = 1 + random.nextInt(Math.min(rows - r, rows - 1));
                sheet.deleteRows(r, n);
                for (int i = 0; i < n; i++) {
                    model.cells.remove(r);
                    model.heights.remove(r);
                }
                return "deleteRows " + r + " " + n;
            }
            case 6: {
                if (cols == 1) {
                    return "skip deleteCols";
                }
                int c = random.nextInt(cols);
                int n = 1 + random.nextInt(Math.min(cols - c, cols - 1));
                sheet.deleteColumns(c, n);
                for (int i = 0; i < n; i++) {
                    for (List<Object> row : model.cells) {
                        row.remove(c);
                    }
                    model.widths.remove(c);
                }
                return "deleteCols " + c + " " + n;
            }
            case 7: {
                int c = random.nextInt(cols);
                int n = 1 + random.nextInt(cols - c);
                Double w = randomSize(random);
                sheet.setColumnWidths(c, n, w);
                for (int i = c; i < c + n; i++) {
                    model.widths.set(i, w);
                }
                return "widths " + c + " " + n + "=" + w;
            }
            default: {
                int r = random.nextInt(rows);
                int n = 1 + random.nextInt(rows - r);
                Double h = randomSize(random);
                sheet.setRowHeights(r, n, h);
                for (int i = r; i < r + n; i++) {
                    model.heights.set(i, h);
                }
                return "heights " + r + " " + n + "=" + h;
            }
        }
    }

    private static void assertMatchesModel(Sheet sheet, Model model) {
        assertEquals(sheet.getMaxRows(), model.rows(), "rows");
        assertEquals(sheet.getMaxColumns(), model.cols(), "columns");
        Object[][] values = sheet.getDataRange().getValues();
        for (int r = 0; r < model.rows(); r++) {
            assertEquals(sheet.getRowHeight(r), model.heights.get(r), "height of row " + r);
            for (int c = 0; c < model.cols(); c++) {
                assertEquals(values[r][c], model.cells.get(r).get(c), "value at " + r + "," + c);
            }
        }
        for (int c = 0; c < model.cols(); c++) {
            assertEquals(sheet.getColumnWidth(c), model.widths.get(c), "width of column " + c);
        }
    }

    /** Save/load may drop trailing empty rows and columns, so only values are compared. */
    private static void assertLoaded(Sheet sheet, Model model) {
        for (int r = 0; r < model.rows(); r++) {
            for (int c = 0; c < model.cols(); c++) {
                boolean inside = r < sheet.getMaxRows() && c < sheet.getMaxColumns();
                Object actual = inside ? sheet.getRange(r, c).getValue() : null;
                assertEquals(actual, model.cells.get(r).get(c), "loaded value at " + r + "," + c);
            }
        }
    }
}
