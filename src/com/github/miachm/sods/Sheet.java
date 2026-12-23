package com.github.miachm.sods;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.Supplier;

/**
 * Represents a sheet in a Spreadsheet.
 *
 * You can create empty sheets and add to an existing Spreadsheet. Sheets can
 * also host charts and images that reference their cell ranges. Charts are
 * stored with range addresses that point back to this sheet, while images are
 * anchored to a specific cell with size and offset information.
 *
 * @see Chart
 * @see SheetImage
 */
public class Sheet implements Cloneable,Comparable<Sheet> {

    List<Column> columns = new ArrayList<>();
    RowList rows = new RowList();
    private RowPosition lastRead; // where the last readCell found its row
    private CellStore cellStore;
    private String name;
    private int numColumns = 0;
    private int numRows = 0;
    private Set<GroupCell> merges = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean isHidden = false;
    private boolean isProtected = false;
    private String hashed_password = null;
    private String hash_algorithm = null;
    private Color tabColor = null;
    private int frozenRows = 0;
    private int frozenColumns = 0;
    private List<Chart> charts = new ArrayList<>();
    private List<SheetImage> images = new ArrayList<>();

    private static final double DEFAULT_COLUMN_WIDTH_MM = 22.58;
    private static final double DEFAULT_ROW_HEIGHT_MM = 4.52;

    /**
     * Create an empty sheet with a given name.
     * The sheet will have a 1x1 GRID by default.
     *
     * @param name A name which identifies this sheet
     */
    public Sheet(String name)
    {
        this(name, 1, 1);
    }

    /**
     * Create an empty sheet with a given name and dimmensions
     *
     * @param name A name which identifies this sheet
     * @param rows Number of rows in the sheet
     * @param columns Number of columns in the sheet
     *
     * @throws IllegalArgumentException If the number of rows/columns are negative
     * @throws NullPointerException If the number of rows/columns are negative
     */
    public Sheet(String name, int rows, int columns)
    {
        if (rows < 0 || columns < 0)
            throw new IllegalArgumentException("Rows/Columns can't be negative");
        if (name == null)
            throw new NullPointerException("The name of the sheet can't be null");

        this.cellStore = new LegacyRleCellStore(this);
        this.name = name;
        appendColumns(columns);
        appendRows(rows);
    }

    /**
     * Append a new row at the end of the heet
     *
     * @see appendRows
     */
    public void appendRow(){
        appendRows(1);
    }

    /**
     * Append many rows at the end of the Spreadsheet
     * @param howmany The number of rows to be appended
     * @throws IllegalArgumentException if howmany is negative or would make more than Integer.MAX_VALUE rows, no changes will be done to the sheet
     */
    public void appendRows(int howmany){
        if (howmany < 0)
            throw new IllegalArgumentException("Howmany can not be negative: " + howmany);
        if (howmany > Integer.MAX_VALUE - getMaxRows()) {
            throw new IllegalArgumentException("Too many rows: " + howmany);
        }
        if (howmany == 0)
            return;
        Row row = new Row();
        row.num_repeated = howmany;
        rows.add(row);
        numRows += howmany;
    }

    /** Repeats the last row {@code times} more times. */
    void repeatLastRow(int times) {
        rows.get(rows.size() - 1).num_repeated += times;
        numRows += times;
        lastRead = null;
    }

    /**
     * Append a column at the end of the Spreadsheet
     *
     * @see appendColumns
     */
    public void appendColumn(){
        appendColumns(1);
    }

    /**
     * Append many columns at the end of the Spreadsheet.
     * @param howmany The number of columns to be appended
     * @throws IllegalArgumentException if howmany is negative or would make more than Integer.MAX_VALUE columns, no changes will be done to the sheet
     */
    public void appendColumns(int howmany){
        if (howmany < 0)
            throw new IllegalArgumentException("Howmany can not be negative: " + howmany);
        if (howmany > Integer.MAX_VALUE - getMaxColumns()) {
            throw new IllegalArgumentException("Too many columns: " + howmany);
        }
        if (howmany == 0)
            return;

        Column column = new Column();
        column.num_repeated = howmany;
        columns.add(column);
        numColumns += howmany;
        for (Row row : rows) {
            Cell cell = new Cell();
            cell.num_repeated = howmany;
            row.cells.add(cell);
        }
    }

    /**
     * Clear all the content of the sheet. This doesn't change the number of rows/columns
     */
    public void clear() {
        getDataRange().clear();
    }

    /**
     * Deep copy: cells, styles, merges, charts and images are copied.
     *
     * @throws CloneNotSupportedException never; kept for compatibility
     */
    @Override
    public Object clone() throws CloneNotSupportedException {
        Sheet copy = (Sheet) super.clone();
        copy.cellStore = new LegacyRleCellStore(copy);

        Map<Cell, Cell> mergedCellCopies = new IdentityHashMap<>(); // original -> copy
        List<Cell> merged = new ArrayList<>();
        copy.rows = new RowList();
        copy.lastRead = null;
        for (Row row : rows) {
            Row rowCopy = (Row) row.clone();
            for (int i = 0; i < row.cells.size(); i++) {
                Cell cell = rowCopy.cells.get(i);
                if (cell.getGroup() != null) {
                    mergedCellCopies.put(row.cells.get(i), cell);
                    merged.add(cell);
                }
            }
            copy.rows.add(rowCopy);
        }
        // merge groups point at their anchor cell: re-map to the copies
        Map<GroupCell, GroupCell> copiedGroups = new IdentityHashMap<>();
        for (Cell cell : merged) {
            cell.setGroup(copiedGroups.computeIfAbsent(cell.getGroup(), g -> {
                Cell anchor = mergedCellCopies.get(g.getCell());
                if (anchor == null) {
                    throw new IllegalStateException("Merge at " + g.getCord() + " has no top-left cell in the sheet");
                }
                return new GroupCell(g.getCord(), g.getLength(), anchor);
            }));
        }
        copy.merges = Collections.newSetFromMap(new IdentityHashMap<>());
        copy.merges.addAll(copiedGroups.values());

        copy.columns = new ArrayList<>(columns.size());
        for (Column column : columns) {
            copy.columns.add((Column) column.clone());
        }

        copy.charts = new ArrayList<>(charts.size());
        for (Chart chart : charts) {
            copy.addChart(chart.copy());
        }
        copy.images = new ArrayList<>(images.size());
        for (SheetImage image : images) {
            copy.images.add(image.copy());
        }
        return copy;
    }

    void addMerge(GroupCell merge)
    {
        merges.add(merge);
    }

    void removeMerge(GroupCell merge)
    {
        merges.remove(merge);
    }

    /**
     * Moves and resizes merges for rows or columns inserted (count > 0) or deleted (count < 0)
     * at index, without visiting cells. Returns the merges whose cells the caller must update,
     * sorted along the edited line: on insert the merges that grew, on delete the merges that
     * lost their top-left cell, which are removed as LibreOffice does.
     */
    private List<GroupCell> updateMerges(boolean byRows, int index, int count)
    {
        if (merges.isEmpty()) {
            return Collections.emptyList();
        }
        List<GroupCell> changed = new ArrayList<>();
        for (Iterator<GroupCell> it = merges.iterator(); it.hasNext();) {
            GroupCell merge = it.next();
            Vector cord = merge.getCord();
            Vector length = merge.getLength();
            int start = byRows ? cord.getX() : cord.getY();
            int size = byRows ? length.getX() : length.getY();
            int newStart = moveIndex(start, index, count, false);
            int newSize = moveIndex(start + size, index, count, true) - newStart;
            if (newSize == 0) {
                it.remove(); // all of it was deleted
                continue;
            }
            if (newStart == start && newSize == size) {
                continue;
            }
            if (newStart != start) {
                merge.setCord(byRows ? new Vector(newStart, cord.getY()) : new Vector(cord.getX(), newStart));
            }
            if (newSize != size) { // most edits only move a merge
                merge.setLength(byRows ? new Vector(newSize, length.getY()) : new Vector(length.getX(), newSize));
            }
            boolean grew = count > 0 && newSize != size;
            boolean anchorDeleted = count < 0 && index <= start && start < index - count;
            if (grew) {
                changed.add(merge);
            }
            else if (anchorDeleted) {
                changed.add(merge);
                it.remove();
            }
            else if (merge.isSingleCell()) {
                merge.getCell().setGroup(null);
                it.remove();
            }
        }
        changed.sort(Comparator.comparingInt(merge -> byRows ? merge.getCord().getY() : merge.getCord().getX()));
        return changed;
    }

    /** An insert at a merge's start moves it, one at its end does not grow it; a delete clamps. */
    private static int moveIndex(int boundary, int index, int count, boolean isEnd)
    {
        if (count > 0) {
            boolean moves = isEnd ? index < boundary : index <= boundary;
            return moves ? boundary + count : boundary;
        }
        return boundary <= index ? boundary : boundary - Math.min(-count, boundary - index);
    }

    /**
     * Makes the remaining cells of merges that lost their top-left cell plain cells again, in one
     * walk over their rows. A run of rows or cells never spans two merges, so nothing is split.
     */
    private void unmerge(List<GroupCell> removed)
    {
        if (removed.isEmpty()) {
            return;
        }
        Set<GroupCell> groups = Collections.newSetFromMap(new IdentityHashMap<>());
        groups.addAll(removed);
        int first = Integer.MAX_VALUE;
        int end = 0;
        for (GroupCell merge : removed) {
            first = Math.min(first, merge.getCord().getX());
            end = Math.max(end, merge.getCord().getX() + merge.getLength().getX());
        }
        int r = 0;
        for (Row row : rows) {
            if (r >= end) {
                break;
            }
            if (r + row.num_repeated > first) {
                for (Cell cell : row.cells) {
                    if (groups.contains(cell.getGroup())) {
                        cell.setGroup(null);
                    }
                }
            }
            r += row.num_repeated;
        }
    }

    private static Cell cellRun(int howmany, GroupCell group)
    {
        Cell cell = new Cell();
        cell.num_repeated = howmany;
        cell.setGroup(group);
        return cell;
    }

    private <T extends TableField> void deleteFields(List<T> fields, int index, int howmany)
    {
        Pair<Integer,Integer> pair = getIndexDelete(fields, index);
        if (pair.first == fields.size())
            return;

        if (pair.second > 0) {
            T item = fields.get(pair.first);
            T other = (T) item.clone();

            int aux = item.num_repeated;
            item.num_repeated = pair.second;
            other.num_repeated = aux - pair.second;
            fields.add(pair.first + 1, other);
            pair.first++;
            pair.second = 0;
        }

        // a row may store fewer cells than there are columns
        while (howmany > 0 && pair.first < fields.size()) {
            T item = fields.get(pair.first);
            if (howmany < item.num_repeated) {
                item.num_repeated -= howmany;
                howmany = 0;
            }
            else {
                howmany -= item.num_repeated;
                fields.remove((int)pair.first);
            }
        }
    }

    private <T extends TableField> T getFieldForEditing(List<T> fields, Supplier<T> fieldSupplier, int index)
    {
        List<T> list = getFieldForEditingRange(fields, fieldSupplier, index, 1);
        return list.get(0);
    }

    private <T extends TableField> List<T> getFieldForEditingRange(List<T> fields, Supplier<T> fieldSupplier, int index, int howmany)
    {
        Pair<Integer,Integer> pair = getIndexDelete(fields, index);

        if (pair.second > 0) {
            if (pair.first == fields.size()) {
                fields.add(fieldSupplier.get());
                T item = fields.get(pair.first);
                item.num_repeated = pair.second;
                pair.first++;
            }
            else {
                T item = fields.get(pair.first);
                T other = (T) item.clone();

                int aux = item.num_repeated;
                item.num_repeated = pair.second;
                other.num_repeated = aux - pair.second;
                fields.add(pair.first + 1, other);
                pair.first++;
            }
        }

        List<T> list = new ArrayList<>();
        while (howmany > 0 && pair.first < fields.size()) {
            T item = fields.get(pair.first);
            if (item.num_repeated == howmany) {
                list.add(item);
                return list;
            }
            else if (item.num_repeated < howmany){
                howmany -= item.num_repeated;
                list.add(item);
                pair.first++;
            }
            else {
                int aux = item.num_repeated;
                item.num_repeated -= howmany;
                T other = (T) item.clone();
                other.num_repeated = aux - item.num_repeated;
                list.add(other);
                fields.add(pair.first, other);
                pair.first++;
                howmany = 0;
            }
        }
        if (howmany > 0) {
            T item = fieldSupplier.get();
            item.num_repeated = howmany;
            fields.add(item);
            list.add(item);
        }
        return list;
    }

    private <T extends TableField> void insertField(List<T> fields, T value, int index)
    {
        for (int i = 0; i < fields.size(); i++) {
            T item = fields.get(i);
            if (index >= item.num_repeated) {
                index -= item.num_repeated;
            }
            else {
                if (index == 0) {
                    fields.add(i, value);
                    return;
                }
                // [first index entries] value [rest]
                int cnt = item.num_repeated;
                item.num_repeated = index;
                fields.add(i + 1, value);
                T rest = (T) item.clone();
                rest.num_repeated = cnt - index;
                fields.add(i + 2, rest);
                return;
            }
        }
        fields.add(value);
    }

    /**
     * Delete a specific column on the sheet
     *
     * @param column The column index to be deleted
     * @throws IndexOutOfBoundsException if the index is invalid
     * @see deleteColumns
     */

    public void deleteColumn(int column) {
        deleteColumns(column,1);
    }

    /**
     * Delete a number of columns starting in a specific index
     * <p>A merge shrinks with its deleted columns; a merge whose top-left cell is deleted is removed.
     *
     * @param column The column index to start
     * @param howmany The number of columns to be deleted
     * @throws IndexOutOfBoundsException If columns + howmany is out bounds of the sheet. No changes will be done to the sheet
     * @throws IllegalArgumentException if howmany is negative, no changes will be done to the sheet
     */

    public void deleteColumns(int column, int howmany) {
        if (column < 0)
            throw new IndexOutOfBoundsException("Column " + column + " is negative");
        if (howmany < 0)
            throw new IllegalArgumentException("The number of columns can't be negative");
        if (howmany > getMaxColumns() - column) {
            throw new IndexOutOfBoundsException("Column " + column + " plus " + howmany + " is out of bounds (" + getMaxColumns()+")");
        }
        if (howmany == 0)
            return;

        List<GroupCell> unmerged = updateMerges(false, column, -howmany);
        deleteFields(columns, column, howmany);
        for (Row row : rows) {
            deleteFields(row.cells, column, howmany);
        }
        numColumns -= howmany;
        unmerge(unmerged);
    }

    /**
     * Delete a specific row in the sheet
     *
     * @param row The row index to be deleted
     * @throws  IndexOutOfBoundsException if the index is out of bounds
     * @see deleteRows
     */
    public void deleteRow(int row) {
        deleteRows(row,1);
    }

    /**
     * Delete a number of rows starting in a specific index
     * <p>A merge shrinks with its deleted rows; a merge whose top-left cell is deleted is removed.
     *
     * @param row The row index where start
     * @param howmany How many rows will be deleted
     * @throws  IndexOutOfBoundsException if row + howmany is out of bounds, no changes will be done to the sheet
     * @throws IllegalArgumentException if howmany is negative, no changes will be done to the sheet
     */
    public void deleteRows(int row, int howmany) {
        if (row < 0)
            throw new IndexOutOfBoundsException("Row index can't be negative");
        if (howmany < 0)
            throw new IllegalArgumentException("The number of rows can't be negative");
        if (howmany > getMaxRows() - row) {
            throw new IndexOutOfBoundsException("Row " + row + " is out of bounds (" + getMaxRows()+")");
        }
        if (howmany == 0)
            return;

        List<GroupCell> unmerged = updateMerges(true, row, -howmany);
        deleteFields(rows, row, howmany);
        numRows -= howmany;
        unmerge(unmerged);
    }

    /**
     * Get the width of a column. Unit: millimeters (mm).
     *
     *
     * @param column The column index where start
     * @throws IndexOutOfBoundsException if the column index is invalid
     * @return The width of the column in millimeters, or null if not specified
     */

    public Double getColumnWidth(int column)
    {
        checkColumnRange(column);
        int index = getIndex(columns, column);
        if (index == columns.size())
            return ColumnStyle.default_style.getWidth();
        else
            return columns.get(index).column_style.getWidth();
    }

    /**
     * Get the height of a row. Unit: millimeters (mm).
     *
     * @param row The row index where start
     * @return The height of the row in millimeters, or null if not specified
     */

    public Double getRowHeight(int row) {
        checkRowRange(row);
        int index = getIndex(rows, row);
        if (index == rows.size())
            return RowStyle.default_style.getHeight();
        else
            return rows.get(index).row_style.getHeight();
    }

    /**
     * Get a @Range which contains the whole Sheet content. Its useful
     * if you want look at the entire sheet content
     *
     * @return The range which contains the whole sheet's content
     */
    public Range getDataRange() {
        return getRange(0,0,getMaxRows(),getMaxColumns());
    }

    /**
     * Get the first row with a value, formula, annotation or link. Rows that only have
     * a style, such as the empty rows a spreadsheet application writes around the data,
     * are skipped. Hidden rows count, and so does every row of a merged cell with content.
     *
     * @return The 0-based row index, or -1 if no row has content
     */
    public int getFirstRowWithContent() {
        int row = 0;
        for (Row run : rows) {
            if (hasContent(run)) {
                return row;
            }
            row += run.num_repeated;
        }
        return -1;
    }

    /**
     * Get the last row with a value, formula, annotation or link.
     *
     * @return The 0-based row index, or -1 if no row has content
     * @see #getFirstRowWithContent()
     */
    public int getLastRowWithContent() {
        int end = numRows;
        for (int i = rows.size() - 1; i >= 0; i--) {
            Row run = rows.get(i);
            if (hasContent(run)) {
                return end - 1;
            }
            end -= run.num_repeated;
        }
        return -1;
    }

    /**
     * Get the first column of a row with a value, formula, annotation or link. Cells that only have
     * a style are skipped. Every column of a merged cell with content counts.
     *
     * @param row The 0-based row index
     * @return The 0-based column index, or -1 if the row has no content
     * @throws IndexOutOfBoundsException if the row is not in the sheet
     */
    public int getFirstColumnWithContent(int row) {
        int column = 0;
        for (Cell run : storedCells(row)) {
            if (hasContent(run)) {
                return column;
            }
            column += run.num_repeated;
        }
        return -1;
    }

    /**
     * Get the last column of a row with a value, formula, annotation or link.
     *
     * @param row The 0-based row index
     * @return The 0-based column index, or -1 if the row has no content
     * @throws IndexOutOfBoundsException if the row is not in the sheet
     * @see #getFirstColumnWithContent(int)
     */
    public int getLastColumnWithContent(int row) {
        int last = -1;
        int end = 0;
        for (Cell run : storedCells(row)) {
            end += run.num_repeated;
            if (hasContent(run)) {
                last = end - 1;
            }
        }
        return last;
    }

    private List<Cell> storedCells(int row) {
        if (row < 0 || row >= numRows) {
            throw new IndexOutOfBoundsException("Row " + row + " is not in the sheet, which has " + numRows + " rows");
        }
        return readRow(row).cells;
    }

    private static boolean hasContent(Row row) {
        for (Cell cell : row.cells) {
            if (hasContent(cell)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasContent(Cell cell) {
        if (cell.getGroup() != null) {
            cell = cell.getGroup().getCell(); // content of a merged cell is in its top-left cell
        }
        return cell.getValue() != null || cell.getFormula() != null || cell.getAnnotation() != null
                || cell.hasLinkedValues();
    }

    /**
     * The number of columns created in this sheet
     *
     * @return An integer which represents the number of columns in this sheet
     */
    public int getMaxColumns() {
        return numColumns;
    }

    /**
     * The number of rows created in this sheet
     *
     * @return An integer which represents the number of rows in this sheet
     */
    public int getMaxRows() {
        return numRows;
    }

    /**
     * Obtains the name of this sheet
     *
     * @return The name of the sheet
     */
    public String getName() {
        return name;
    }

    /**
     * Return all the charts associated with this sheet.
     *
     * The list contains chart metadata that references ranges within this
     * sheet. The returned list is unmodifiable.
     *
     * @return An unmodifiable charts list.
     * @see Chart
     */
    public List<Chart> getCharts() {
        return Collections.unmodifiableList(charts);
    }

    /**
     * Adds a chart associated with this sheet.
     *
     * The chart will be linked to this sheet so its range addresses can be
     * resolved during serialization.
     *
     * @param chart The chart to add.
     * @see Chart
     */
    public void addChart(Chart chart) {
        if (chart == null) {
            throw new NullPointerException("Chart can not be null");
        }
        chart.setSheet(this);
        charts.add(chart);
    }

    /**
     * Return all the images associated with this sheet.
     *
     * The returned list is unmodifiable and contains the images anchored
     * to cells in this sheet.
     *
     * @return An unmodifiable images list.
     * @see SheetImage
     */
    public List<SheetImage> getImages() {
        return Collections.unmodifiableList(images);
    }

    /**
     * Adds an image anchored to a range in this sheet.
     *
     * The image is anchored to the top-left cell of the range and its size
     * is derived from the range dimensions. Offsets are initialized to 0cm.
     *
     * @param anchor The range used to position the image
     * @param data The image bytes
     * @param mimeType The image MIME type
     * @return The created image instance
     * @see SheetImage
     */
    public SheetImage addImage(Range anchor, byte[] data, String mimeType) {
        if (anchor == null)
            throw new NullPointerException("Anchor range cannot be null");
        if (data == null)
            throw new NullPointerException("Image data cannot be null");
        if (mimeType == null)
            throw new NullPointerException("Image mime type cannot be null");
        if (anchor.getSheet() != this)
            throw new IllegalArgumentException("Anchor range must belong to this sheet");

        getCell(anchor.getRow(), anchor.getColumn());
        SheetImage image = new SheetImage(data, mimeType);
        image.setAnchorRow(anchor.getRow());
        image.setAnchorColumn(anchor.getColumn());
        image.setX("0cm");
        image.setY("0cm");
        image.setWidth(formatSize(sumColumnWidths(anchor.getColumn(), anchor.getNumColumns())));
        image.setHeight(formatSize(sumRowHeights(anchor.getRow(), anchor.getNumRows())));
        addImage(image);
        return image;
    }

    /**
     * Adds a preconfigured image to this sheet.
     *
     * The image may already have size, offsets, and anchor set. If the
     * name is missing, a default name is assigned.
     *
     * @param image The image to add
     * @see SheetImage
     */
    public void addImage(SheetImage image) {
        if (image == null) {
            throw new NullPointerException("Image cannot be null");
        }
        if (image.getName() == null) {
            image.setName("Image " + (images.size() + 1));
        }
        images.add(image);
    }

    List<SheetImage> getImagesInternal() {
        return images;
    }

    List<Row> getRowsInternal() {
        return rows;
    }

    List<Column> getColumnsInternal() {
        return columns;
    }

    private String formatSize(double mm) {
        double cm = mm / 10.0;
        return String.format(java.util.Locale.US, "%.3fcm", cm);
    }

    private double sumColumnWidths(int start, int count) {
        double total = 0.0;
        for (int i = 0; i < count; i++) {
            total += getColumnWidthOrDefault(start + i);
        }
        return total;
    }

    private double sumRowHeights(int start, int count) {
        double total = 0.0;
        for (int i = 0; i < count; i++) {
            total += getRowHeightOrDefault(start + i);
        }
        return total;
    }

    private double getColumnWidthOrDefault(int column) {
        Double width = getColumnWidth(column);
        return width == null ? DEFAULT_COLUMN_WIDTH_MM : width;
    }

    private double getRowHeightOrDefault(int row) {
        Double height = getRowHeight(row);
        return height == null ? DEFAULT_ROW_HEIGHT_MM : height;
    }

    /**
     * Obtains a @Range which contains a specific cell of the sheet
     *
     * @param row X Coordinate of the cell
     * @param column Y Coordinate of the cell
     * @return A range which represents the cell
     * @throws IndexOutOfBoundsException if it represents a invalid range
     * */
    public Range getRange(int row, int column) {
        return getRange(row, column, 1, 1);
    }

    /**
     * Obtains a @Range which represents a number of rows starting
     * in a specific Cell. Note: This function only take the first column of every row
     *
     * @param row X Coordinate of the starting cell
     * @param column Y Coordinate of the starting cell
     * @param numRows How many rows to take
     * @return A range which represents the cell
     * @throws IndexOutOfBoundsException if it represents a invalid range
     * @see #getRange(int, int, int, int)
     **/
    public Range getRange(int row, int column, int numRows) {
        return getRange(row, column, numRows, 1);
    }

    /**
     * Obtains a @Range which represents a subset of the Sheet.
     *
     * @param row X Coordinate of the starting cell
     * @param column Y Coordinate of the starting cell
     * @param numRows How many rows to take
     * @param numColumns How many columns to take
     * @throws IndexOutOfBoundsException if it represents a invalid range
     * @return A range which represents the cell
     **/
    public Range getRange(int row, int column, int numRows, int numColumns) {
        return new Range(this, row, column, numRows, numColumns);
    }

    /**
     * Obtains a @Range using the A1 Notation format.
     * A1 notation is a string representation of a subset in a Spreadsheet where the column
     * is represented by a capital letter (starting in A) and the row by a row number (starting in 1).
     * For example, you would write: "B3" to obtain the Cell of column B and row 3.
     * You would write "A2:D2" to obtain the cells between A2 and D2 (included).
     *
     * Inconsistent ranges ("C2:A3") are reinterpreted when it's possible. In the example
     * would be ("A3:C2")
     *
     * @param a1Notation The string representation of the range in A1Notation
     * @throws NullPointerException If the argument is null
     * @throws IllegalArgumentException If the argument is not a valid A1Notation
     * @throws IndexOutOfBoundsException If it represents a invalid range
     * @return The range requested
     */

    public Range getRange(String a1Notation)
    {
        A1NotationCord cord = new A1NotationCord(a1Notation);
        int row = cord.getInitRow();
        int column = cord.getInitColumn();
        int numRows = cord.getLastRow() - cord.getInitRow() + 1;
        int numColumns = cord.getLastColumn() - cord.getInitColumn() + 1;
        return getRange(row, column, numRows, numColumns);
    }

    private Pair<Integer,Integer> getIndexDelete(List<? extends TableField> fields, int index)
    {
        if (fields.isEmpty()) {
            return new Pair<>(0, index);
        }

        final int fieldsSize = fields.size();

        int fieldIndex = 0;
        int remainingIndex = index;

        for (TableField item : fields) {
            if (remainingIndex >= item.num_repeated) {
                remainingIndex -= item.num_repeated;
                fieldIndex++;
            } else {
                return new Pair<>(fieldIndex, remainingIndex);
            }

            if (fieldIndex >= fieldsSize) {
                break;
            }
        }

        return new Pair<>(fieldIndex, remainingIndex);
    }

    private int getIndex(List<? extends TableField> fields, int index)
    {
        return getIndexDelete(fields, index).first;
    }

    CellStore getCellStore() {
        return cellStore;
    }

    Cell getCell(int row, int column) {
        Row item;
        if (row == numRows - 1) {
            int last = rows.size() - 1;
            item = rows.get(last);
            if (item.num_repeated > 1) {
                splitField(rows, last, item.num_repeated - 1);
                item = rows.get(last + 1);
            }
        }
        else {
            item = getFieldForEditing(rows, Row::new, row);
        }
        return getFieldForEditing(item.cells, Cell::new, column);
    }

    private Row readRow(int row) {
        // the stored row runs add up to numRows, so the last row is in the last run
        return row == numRows - 1 ? rows.get(rows.size() - 1) : findRow(row);
    }

    /** The cell stored at (row, column), or null if none is stored. Unlike getCell, it does not split the stored runs. */
    Cell readCell(int row, int column) {
        Row item = readRow(row);
        if (item == null) {
            return null;
        }
        Cell cell = find(item.cells, column);
        if (cell != null && cell.getGroup() != null) {
            return cell.getGroup().getCell();
        }
        return cell;
    }

    /** Finds the row run holding row, starting from the last one found while the rows are unchanged. */
    private Row findRow(int row) {
        RowPosition position = lastRead;
        int index = 0;
        int start = 0;
        boolean valid = position != null && position.version == rows.version() && position.numRows == numRows;
        if (valid && position.start <= row) {
            index = position.index;
            start = position.start;
        }
        for (; index < rows.size(); index++) {
            Row item = rows.get(index);
            if (row < start + item.num_repeated) {
                if (!valid || position.index != index) {
                    lastRead = new RowPosition(rows.version(), index, start, numRows);
                }
                return item;
            }
            start += item.num_repeated;
        }
        return null;
    }

    /**
     * Without adding or removing a run, row runs change only by deletes, which lower numRows,
     * or by repeatLastRow, which forgets lastRead. So a position holds while the version and numRows stay the same.
     */
    static final class RowList extends ArrayList<Row> {
        int version() {
            return modCount;
        }
    }

    private static final class RowPosition {
        private final int version;
        private final int index;
        private final int start;
        private final int numRows;

        private RowPosition(int version, int index, int start, int numRows) {
            this.version = version;
            this.index = index;
            this.start = start;
            this.numRows = numRows;
        }
    }

    private static <T extends TableField> T find(List<T> fields, int index) {
        for (T field : fields) {
            if (index < field.num_repeated) {
                return field;
            }
            index -= field.num_repeated;
        }
        return null;
    }

    void setRangeValueUniform(int rowStart, int numRows, int colStart, int numCols, Object value) {
        cellStore.iterateUniformWrite(rowStart, numRows, colStart, numCols, (cell, row, col) -> cell.setValue(value));
    }

    void setRangeFormulaUniform(int rowStart, int numRows, int colStart, int numCols, String formula) {
        cellStore.iterateUniformWrite(rowStart, numRows, colStart, numCols, (cell, row, col) -> cell.setFormula(formula));
    }

    void setRangeStyleUniform(int rowStart, int numRows, int colStart, int numCols, Style style) {
        cellStore.iterateUniformWrite(rowStart, numRows, colStart, numCols, (cell, row, col) -> cell.setStyle(style));
    }

    /**
     * Iterates over a rectangular cell range by walking the RLE structure sequentially,
     * without mutating it. This is O(stored_rows + stored_cols) rather than the
     * O(numRows * numCols * stored_rows) cost of calling getCell() per coordinate.
     *
     * Cells that are absent from storage (e.g. trailing empty rows/columns) are skipped;
     * the consumer is never called for them, so callers that pre-initialise their output
     * array with a default value (null, "") will see the correct result automatically.
     */
    void iterateCellsSequentially(int rowStart, int numRows, int colStart, int numCols, RangeIterator consumer) {
        final int rowEnd = rowStart + numRows;
        final int colEnd = colStart + numCols;
        int logicalRow = 0;

        for (Row row : rows) {
            if (logicalRow >= rowEnd) break;
            final int rowBlockEnd = logicalRow + row.num_repeated;

            if (rowBlockEnd > rowStart) {
                final int rStart = Math.max(logicalRow, rowStart);
                final int rEnd   = Math.min(rowBlockEnd, rowEnd);

                for (int r = rStart; r < rEnd; r++) {
                    int logicalCol = 0;
                    for (Cell cell : row.cells) {
                        if (logicalCol >= colEnd) break;
                        final int colBlockEnd = logicalCol + cell.num_repeated;

                        if (colBlockEnd > colStart) {
                            final int cStart = Math.max(logicalCol, colStart);
                            final int cEnd   = Math.min(colBlockEnd, colEnd);

                            Cell actualCell = cell;
                            GroupCell groupCell = cell.getGroup();
                            if (groupCell != null) actualCell = groupCell.getCell();

                            for (int c = cStart; c < cEnd; c++) {
                                consumer.call(actualCell, r - rowStart, c - colStart);
                            }
                        }
                        logicalCol = colBlockEnd;
                    }
                    // columns beyond stored cells are implicitly empty — skipped
                }
            }
            logicalRow = rowBlockEnd;
        }
    }

    /**
     * Applies a mutation once per <em>physical</em> {@link Cell} RLE block that intersects the
     * range (not once per logical row/column), when the range fully covers that block. Partial
     * overlaps delegate to {@link #iterateCellsForWriting} in a second pass so the row list is
     * not mutated while iterating it.
     */
    void iterateCellsForUniformWriting(int rowStart, int numRows, int colStart, int numCols, RangeIterator consumer) {
        if (numRows <= 0 || numCols <= 0) {
            return;
        }
        if (handleUniformWriteFastPaths(rowStart, numRows, colStart, numCols, consumer)) {
            return;
        }
        final int rowEnd = rowStart + numRows;
        final int colEnd = colStart + numCols;
        List<int[]> partialRects = new ArrayList<>();

        collectUniformWriteRects(rowStart, rowEnd, colStart, colEnd, consumer, partialRects);
        applyUniformWriteRects(rowStart, colStart, consumer, partialRects);
    }

    /**
     * Visits each logical cell in a rectangle for mutation, advancing through the row/column
     * RLE lists with a cursor. This avoids {@link #getCell(int, int)} which calls
     * {@link #getIndexDelete(List, int)} from scratch for every coordinate; after repeated
     * splits that becomes O(n²) for n rows.
     */
    void iterateCellsForWriting(int rowStart, int numRows, int colStart, int numCols, RangeIterator consumer) {
        if (numRows <= 0 || numCols <= 0) {
            return;
        }
        final int rowEnd = rowStart + numRows;
        RowCursor cursor = alignRowCursor(rowStart);

        for (int r = rowStart; r < rowEnd; r++) {
            Row rowObj = acquireWritableRowAt(r, cursor);
            iterateRowCellsForWriting(rowObj, r - rowStart, colStart, numCols, consumer);
            cursor.index++;
            cursor.begin = r + 1;
        }
    }

    private void iterateRowCellsForWriting(Row row, int relRow, int colStart, int numCols, RangeIterator consumer) {
        final int colEnd = colStart + numCols;
        List<Cell> cells = row.cells;
        ColCursor cursor = new ColCursor();
        for (int c = colStart; c < colEnd; c++) {
            Cell cellEntry = acquireWritableCellAt(cells, colEnd, c, cursor);
            if (cellEntry.num_repeated > 1) {
                splitField(cells, cursor.index, 1);
                cellEntry = cells.get(cursor.index);
            }

            Cell actual = cellEntry.getGroup() != null ? cellEntry.getGroup().getCell() : cellEntry;
            consumer.call(actual, relRow, c - colStart);
            cursor.index++;
            cursor.begin = c + 1;
        }
    }

    private boolean handleUniformWriteFastPaths(int rowStart, int numRows, int colStart, int numCols, RangeIterator consumer) {
        if (numRows == 1 && numCols == 1) {
            Cell cell = getCell(rowStart, colStart);
            consumer.call(cell.getGroup() != null ? cell.getGroup().getCell() : cell, 0, 0);
            return true;
        }
        if (numRows == 1 && rowStart == this.numRows - 1) {
            int lastIdx = rows.size() - 1;
            Row lastRow = rows.get(lastIdx);
            if (lastRow.num_repeated > 1) {
                splitField(rows, lastIdx, lastRow.num_repeated - 1);
                lastIdx++;
                lastRow = rows.get(lastIdx);
            }
            iterateRowCellsForWriting(lastRow, 0, colStart, numCols, consumer);
            return true;
        }
        return false;
    }

    private void collectUniformWriteRects(int rowStart, int rowEnd, int colStart, int colEnd,
                                          RangeIterator consumer, List<int[]> partialRects) {
        int logicalRow = 0;
        int rIdx = 0;
        while (rIdx < rows.size() && logicalRow < rowEnd) {
            Row row = rows.get(rIdx);
            int rowWidth = row.num_repeated;
            if (rowWidth <= 0) {
                rows.remove(rIdx);
                continue;
            }
            int rowBlockEnd = logicalRow + rowWidth;
            processUniformRowBlock(row, logicalRow, rowBlockEnd, rowStart, rowEnd, colStart, colEnd, consumer, partialRects);
            logicalRow = rowBlockEnd;
            rIdx++;
        }
    }

    private void processUniformRowBlock(Row row, int logicalRow, int rowBlockEnd, int rowStart, int rowEnd,
                                        int colStart, int colEnd, RangeIterator consumer, List<int[]> partialRects) {
        if (rowBlockEnd <= rowStart) {
            return;
        }
        int rStart = Math.max(logicalRow, rowStart);
        int rEnd = Math.min(rowBlockEnd, rowEnd);
        if (rStart >= rEnd) {
            return;
        }
        int logicalCol = processUniformCellsInRow(row, logicalRow, rowBlockEnd, rStart, rEnd, colStart, colEnd, rowStart, consumer, partialRects);
        if (logicalCol < colEnd) {
            int cStart = Math.max(logicalCol, colStart);
            if (cStart < colEnd) {
                partialRects.add(new int[] { rStart, rEnd, cStart, colEnd });
            }
        }
    }

    private int processUniformCellsInRow(Row row, int logicalRow, int rowBlockEnd, int rStart, int rEnd, int colStart,
                                         int colEnd, int rowStart, RangeIterator consumer, List<int[]> partialRects) {
        int logicalCol = 0;
        for (int cIdx = 0; cIdx < row.cells.size(); cIdx++) {
            Cell cell = row.cells.get(cIdx);
            int colWidth = cell.num_repeated;
            if (colWidth <= 0) {
                row.cells.remove(cIdx--);
                continue;
            }
            int colBlockEnd = logicalCol + colWidth;
            if (logicalCol >= colEnd) {
                break;
            }
            addUniformCellOrRect(cell, logicalRow, rowBlockEnd, logicalCol, colBlockEnd, rStart, rEnd, colStart, colEnd, rowStart, consumer, partialRects);
            logicalCol = colBlockEnd;
        }
        return logicalCol;
    }

    private void addUniformCellOrRect(Cell cell, int logicalRow, int rowBlockEnd, int logicalCol, int colBlockEnd, int rStart,
                                      int rEnd, int colStart, int colEnd, int rowStart, RangeIterator consumer, List<int[]> partialRects) {
        if (colBlockEnd <= colStart) {
            return;
        }
        int cStart = Math.max(logicalCol, colStart);
        int cEnd = Math.min(colBlockEnd, colEnd);
        if (cStart >= cEnd) {
            return;
        }
        Cell actualCell = cell.getGroup() != null ? cell.getGroup().getCell() : cell;
        boolean fullRowRun = rStart == logicalRow && rEnd == rowBlockEnd;
        boolean fullColRun = cStart == logicalCol && cEnd == colBlockEnd;
        if (fullRowRun && fullColRun) {
            consumer.call(actualCell, rStart - rowStart, cStart - colStart);
        } else {
            partialRects.add(new int[] { rStart, rEnd, cStart, cEnd });
        }
    }

    private void applyUniformWriteRects(int rowStart, int colStart, RangeIterator consumer, List<int[]> partialRects) {
        for (int[] rect : partialRects) {
            int r0 = rect[0];
            int r1 = rect[1];
            int c0 = rect[2];
            int c1 = rect[3];
            iterateCellsForWriting(r0, r1 - r0, c0, c1 - c0,
                    (cell, rr, cc) -> consumer.call(cell, rr + (r0 - rowStart), cc + (c0 - colStart)));
        }
    }

    private RowCursor alignRowCursor(int rowStart) {
        RowCursor cursor = new RowCursor();
        while (cursor.index < rows.size()) {
            int width = rows.get(cursor.index).num_repeated;
            if (width <= 0) {
                rows.remove(cursor.index);
                continue;
            }
            if (cursor.begin + width > rowStart) {
                break;
            }
            cursor.begin += width;
            cursor.index++;
        }
        if (cursor.index < rows.size() && cursor.begin < rowStart) {
            splitField(rows, cursor.index, rowStart - cursor.begin);
            cursor.index++;
            cursor.begin = rowStart;
        }
        return cursor;
    }

    private Row acquireWritableRowAt(int targetRow, RowCursor cursor) {
        while (cursor.index < rows.size()) {
            int width = rows.get(cursor.index).num_repeated;
            if (width <= 0) {
                rows.remove(cursor.index);
                continue;
            }
            if (cursor.begin + width > targetRow) {
                break;
            }
            cursor.begin += width;
            cursor.index++;
        }
        if (cursor.index >= rows.size()) {
            Row row = new Row();
            row.num_repeated = 1;
            rows.add(row);
            cursor.index = rows.size() - 1;
            cursor.begin = targetRow;
            return row;
        }
        if (cursor.begin < targetRow) {
            splitField(rows, cursor.index, targetRow - cursor.begin);
            cursor.index++;
            cursor.begin = targetRow;
        }
        Row rowObj = rows.get(cursor.index);
        if (rowObj.num_repeated > 1) {
            splitField(rows, cursor.index, 1);
            rowObj = rows.get(cursor.index);
        }
        return rowObj;
    }

    private Cell acquireWritableCellAt(List<Cell> cells, int colEnd, int targetCol, ColCursor cursor) {
        while (cursor.index < cells.size()) {
            int width = cells.get(cursor.index).num_repeated;
            if (width <= 0) {
                cells.remove(cursor.index);
                continue;
            }
            if (cursor.begin + width > targetCol) {
                break;
            }
            cursor.begin += width;
            cursor.index++;
        }
        if (cursor.index >= cells.size()) {
            if (cursor.begin < targetCol) {
                Cell pad = new Cell();
                pad.num_repeated = targetCol - cursor.begin;
                cells.add(pad);
                cursor.begin = targetCol;
            }
            Cell tail = new Cell();
            tail.num_repeated = colEnd - targetCol;
            cells.add(tail);
            cursor.index = cells.size() - 1;
            return tail;
        }
        if (cursor.begin < targetCol) {
            splitField(cells, cursor.index, targetCol - cursor.begin);
            cursor.index++;
            cursor.begin = targetCol;
        }
        return cells.get(cursor.index);
    }

    private static final class RowCursor {
        private int index;
        private int begin;
    }

    private static final class ColCursor {
        private int index;
        private int begin;
    }

    /**
     * Splits fields[idx] into two entries: [0, splitPoint) and [splitPoint, num_repeated).
     */
    private <T extends TableField> void splitField(List<T> fields, int idx, int splitPoint) {
        T entry = fields.get(idx);
        T tail = (T) entry.clone();
        tail.num_repeated = entry.num_repeated - splitPoint;
        entry.num_repeated = splitPoint;
        fields.add(idx + 1, tail);
    }

    /**
     * Transitional cell-store adapter: keeps current RLE storage internals while
     * allowing parser/range paths to depend on a storage abstraction.
     */
    private static final class LegacyRleCellStore implements CellStore {
        private final Sheet sheet;

        private LegacyRleCellStore(Sheet sheet) {
            this.sheet = sheet;
        }

        @Override
        public Cell getCell(int row, int column) {
            return sheet.getCell(row, column);
        }

        @Override
        public void iterateReadOnly(int rowStart, int numRows, int colStart, int numCols, RangeIterator consumer) {
            sheet.iterateCellsSequentially(rowStart, numRows, colStart, numCols, consumer);
        }

        @Override
        public void iterateUniformWrite(int rowStart, int numRows, int colStart, int numCols, RangeIterator consumer) {
            sheet.iterateCellsForUniformWriting(rowStart, numRows, colStart, numCols, consumer);
        }

        @Override
        public void iterateWrite(int rowStart, int numRows, int colStart, int numCols, RangeIterator consumer) {
            sheet.iterateCellsForWriting(rowStart, numRows, colStart, numCols, consumer);
        }
    }

    /**
     * Hides a row specified by his index
     * @param row The index of the row
     * @throws IndexOutOfBoundsException if the index is invalid
     */
    public void hideRow(int row)
    {
        checkRowRange(row);
        Row item = getFieldForEditing(rows, Row::new, row);
        item.row_style.setHidden(true);
    }

    /**
     * Hides a row specified by a range
     * @param row The index of the row
     * @param howmany The number of different rows to hide
     * @throws IndexOutOfBoundsException if the index is invalid
     */
    public void hideRows(int row, int howmany)
    {
        toggleRows(row, howmany, true);
    }

    private void toggleRows(int row, int howmany, boolean hidden)
    {
        if (howmany < 0)
            throw new IllegalArgumentException("howmany needs to be positive");
        if (howmany == 0)
            return;

        checkRowRange(row);
        checkRowRange(row + howmany - 1);

        List<Row> list = getFieldForEditingRange(rows, Row::new, row, howmany);
        for (Row item : list)
            item.row_style.setHidden(hidden);
    }

    /**
     * Hides a column specified by his index
     * @param column The index of the row
     * @throws IndexOutOfBoundsException if the index is invalid
     */
    public void hideColumn(int column)
    {
        checkColumnRange(column);
        Column item = getFieldForEditing(columns, Column::new, column);
        item.column_style.setHidden(true);
    }

    /**
     * Hides a column specified by a range
     * @param column The index of the row
     * @param howmany The number of columns
     * @throws IndexOutOfBoundsException if the index is invalid
     */
    public void hideColumns(int column, int howmany)
    {
        toggleColumns(column, howmany, true);
    }

    private void toggleColumns(int column, int howmany, boolean hidden)
    {
        if (howmany < 0)
            throw new IllegalArgumentException("howmany needs to be positive");
        if (howmany == 0)
            return;

        checkColumnRange(column);
        checkColumnRange(column + howmany - 1);

        List<Column> list = getFieldForEditingRange(columns, Column::new, column, howmany);
        for (Column item : list)
            item.column_style.setHidden(hidden);
    }

    /**
     * Insert a column after a specific position
     * @param afterPosition The index where insert
     * @throws IndexOutOfBoundsException if the index is invalid
     */
    public void insertColumnAfter(int afterPosition) {
        insertColumnsAfter(afterPosition, 1);
    }

    /**
     * Insert a column before a specific position
     * @param beforePosition The index where insert
     * @throws IndexOutOfBoundsException if the index is invalid
     */
    public void insertColumnBefore(int beforePosition) {
        insertColumnsBefore(beforePosition, 1);
    }

    /**
     * Insert a number of columns after a specific position
     * <p>A merge moves right with columns inserted before it and grows with columns inserted inside it.
     * @param columnIndex The index where insert
     * @param howmany How many columns to insert
     * @throws IndexOutOfBoundsException if the columnIndex is out of bounds, no changes will be done
     * @throws IllegalArgumentException if howmany is negative or would make more than Integer.MAX_VALUE columns, no changes will be done
     */
    public void insertColumnsAfter(int columnIndex, int howmany) {
        checkColumnRange(columnIndex);
        insertColumnsBefore(columnIndex+1, howmany);
    }

    /**
     * Insert a number of columns before a specific position
     * <p>A merge moves right with columns inserted before it and grows with columns inserted inside it.
     * @param columnIndex The index where insert
     * @param howmany How many columns to insert
     * @throws IndexOutOfBoundsException if the columnIndex is out of bounds, no changes will be done
     * @throws IllegalArgumentException if howmany is negative or would make more than Integer.MAX_VALUE columns, no changes will be done
     */
    public void insertColumnsBefore(int columnIndex, int howmany) {
        if (columnIndex < 0 || columnIndex > getMaxColumns())
            throw new IndexOutOfBoundsException("Column " + columnIndex + " is out of bounds (" + getMaxColumns()+")");
        if (howmany < 0)
            throw new IllegalArgumentException("Number of columns can't be negative");
        if (howmany > Integer.MAX_VALUE - getMaxColumns()) {
            throw new IllegalArgumentException("Too many columns: " + howmany);
        }
        if (howmany == 0)
            return;

        Column column = new Column();
        column.num_repeated = howmany;
        insertField(columns, column, columnIndex);
        numColumns += howmany;

        List<GroupCell> grown = updateMerges(false, columnIndex, howmany);
        int r = 0;
        int i = 0;
        for (Row row : rows) {
            while (i < grown.size() && grown.get(i).getCord().getX() + grown.get(i).getLength().getX() <= r) {
                i++;
            }
            boolean inMerge = i < grown.size() && grown.get(i).getCord().getX() <= r;
            insertField(row.cells, cellRun(howmany, inMerge ? grown.get(i) : null), columnIndex);
            r += row.num_repeated;
        }
    }

    /**
     * Insert a row after a specific position
     * @param afterPosition The index where insert
     * @throws IndexOutOfBoundsException if the index is invalid
     */
    public void insertRowAfter(int afterPosition) {
        insertRowsAfter(afterPosition, 1);
    }

    /**
     * Insert a row before a specific position
     * @param beforePosition The index where insert
     * @throws IndexOutOfBoundsException if the index is invalid
     */
    public void insertRowBefore(int beforePosition) {
        insertRowsBefore(beforePosition, 1);
    }

    /**
     * Insert a row before a specific position
     * <p>A merge moves down with rows inserted before it and grows with rows inserted inside it.
     * @param rowIndex The index where insert
     * @param howmany How many rows to insert
     * @throws IndexOutOfBoundsException if the index is out bounds, no changes will be done to the sheet
     * @throws IllegalArgumentException if howmany is negative or would make more than Integer.MAX_VALUE rows, no changes will be done to the sheet
     */
    public void insertRowsBefore(int rowIndex, int howmany) {
        if (rowIndex < 0 || rowIndex > getMaxRows())
            throw new IndexOutOfBoundsException("Row " + rowIndex + " is out of bounds (" + getMaxRows()+")");
        if (howmany < 0)
            throw new IllegalArgumentException("Number of rows can't be negative");
        if (howmany > Integer.MAX_VALUE - getMaxRows()) {
            throw new IllegalArgumentException("Too many rows: " + howmany);
        }
        if (howmany == 0)
            return;

        Row row = new Row();
        row.num_repeated = howmany;
        int column = 0;
        for (GroupCell merge : updateMerges(true, rowIndex, howmany)) {
            int start = merge.getCord().getY();
            if (start > column) {
                row.cells.add(cellRun(start - column, null));
            }
            row.cells.add(cellRun(merge.getLength().getY(), merge));
            column = start + merge.getLength().getY();
        }
        insertField(rows, row, rowIndex);
        numRows += howmany;
    }

    /**
     * Insert a row after a specific position
     * <p>A merge moves down with rows inserted before it and grows with rows inserted inside it.
     * @param rowIndex The index where insert
     * @param howmany How many rows to insert
     * @throws IndexOutOfBoundsException if the index is out bounds, no changes will be done to sheet
     * @throws IllegalArgumentException if howmany is negative or would make more than Integer.MAX_VALUE rows, no changes will be done to the sheet
     */
    public void insertRowsAfter(int rowIndex, int howmany) {
        checkRowRange(rowIndex);
        insertRowsBefore(rowIndex+1,howmany);
    }

    /**
     * Set a specific column width to a specific column. Unit: millimeters (mm).
     *
     * @param column The index of the column
     * @param width The width of the column in millimeters. It can be null to "unset" the width
     * @throws IndexOutOfBoundsException if the column is negative or &gt;= numColumns
     * @throws IllegalArgumentException Width has to be positive
     */

    public void setColumnWidth(int column, Double width)
    {
        checkColumnRange(column);

        if (width != null) {
            if (width < 0.0)
                throw new IllegalArgumentException("Width can't be negative!");
        }
        Column item = getFieldForEditing(columns, Column::new, column);
        item.column_style.setWidth(width);
    }

    /**
     * Set a column width to a specific set of columns. Unit: millimeters (mm).
     *
     * @param column The index of the column
     * @param numColumns The number of columns to be modified, starting on index.
     * @param width The width of the column in millimeters. It can be null to "unset" the width
     * @throws IndexOutOfBoundsException if the column is negative or &gt;= numColumns
     * @throws IllegalArgumentException Width and numColumns has to be positive
     */

    public void setColumnWidths(int column, int numColumns, Double width)
    {
        if (numColumns < 0)
            throw new IllegalArgumentException("Numcolumns needs to be positive");
        if (numColumns == 0)
            return;
        checkColumnRange(column);
        checkColumnRange(column + numColumns - 1);

        List<Column> list = getFieldForEditingRange(columns, Column::new, column, numColumns);
        for (Column item : list)
            item.column_style.setWidth(width);
    }

    /**
     * Set a specific row height to a specific row. Unit: millimeters (mm).
     *
     * @param row The index of the row
     * @param height The height of the row in millimeters. It can be null to "unset" the height
     * @throws IndexOutOfBoundsException if the row is negative or &gt;= numRows
     * @throws IllegalArgumentException Height has to be positive
     */
    public void setRowHeight(int row, Double height)
    {
        checkRowRange(row);

        if (height != null) {
            if (height < 0.0)
                throw new IllegalArgumentException("Height can't be negative!");
        }
        Row item = getFieldForEditing(rows, Row::new, row);
        item.row_style.setHeight(height);
    }

    /**
     * Set a row height to a specific set of rows. Unit: millimeters (mm).
     *
     * @param row The index of the row
     * @param numRows The number of rows to be modified, starting on index.
     * @param height The height of the row in millimeters. It can be null to "unset" the row
     * @throws IndexOutOfBoundsException if the row is negative or &gt;= numRows
     * @throws IllegalArgumentException Height has to be positive
     */
    public void setRowHeights(int row, int numRows, Double height)
    {
        if (numRows < 0)
            throw new IllegalArgumentException("numRows needs to be positive");
        if (numRows == 0)
            return;
        checkRowRange(row);
        checkRowRange(row + numRows - 1);
        if (numRows == 1 && row == this.numRows - 1) {
            // fast path for the last row
            int last = rows.size() - 1;
            Row item = rows.get(last);
            if (item.num_repeated > 1) {
                splitField(rows, last, item.num_repeated - 1);
                item = rows.get(last + 1);
            }
            item.row_style.setHeight(height);
        }
        else {
            List<Row> list = getFieldForEditingRange(rows, Row::new, row, numRows);
            for (Row item : list)
                item.row_style.setHeight(height);
        }
    }

    /**
     * Unhides the row at the given index. If the row wasn't hidden, this method would not have any effect
     * @param row The index of the row
     * @throws IndexOutOfBoundsException  if the row is negative or &gt;= numRows
     *
     */

    public void showRow(int row)
    {
        checkRowRange(row);
        Row item = getFieldForEditing(rows, Row::new, row);
        item.row_style.setHidden(false);
    }

    /**
     * Unhides the columns at the given index. If the column wasn't hidden, this method would not have any effect
     * @param column The index of the row
     * @throws IndexOutOfBoundsException  if the column is negative or &gt;= numColumns
     *
     */
    public void showColumn(int column)
    {
        checkColumnRange(column);
        Column item = getFieldForEditing(columns, Column::new, column);
        item.column_style.setHidden(false);
    }

    /**
     * Determinies if a specific row is hidden or not
     * @param row The index of the row
     * @throws IndexOutOfBoundsException  if the row is negative or &gt;= numRows
     * @return True if the row is hidden
     */
    public boolean rowIsHidden(int row)
    {
        checkRowRange(row);
        int index = getIndex(rows, row);
        if (index == rows.size())
            return RowStyle.default_style.isHidden();
        else {
            return rows.get(index).row_style.isHidden();
        }
    }

    private void checkRowRange(int row) {
        if (row < 0 || row >= getMaxRows())
            throw new IndexOutOfBoundsException("Row is not a valid position: " + row);
    }

    /**
     * Determinies if a specific column is hidden or not
     * @param column The index of the row
     * @throws IndexOutOfBoundsException  if the row is negative or &gt;= numRows
     * @return True if the row is hidden
     */
    public boolean columnIsHidden(int column)
    {
        checkColumnRange(column);
        int index = getIndex(columns, column);
        if (index == columns.size())
            return ColumnStyle.default_style.isHidden();
        else {
            return columns.get(index).column_style.isHidden();
        }
    }

    private void checkColumnRange(int column) {
        if (column < 0 || column >= getMaxColumns())
            throw new IndexOutOfBoundsException("Column is not a valid position: " + column);
    }

    /**
     * Determinies if the sheet is marked as hidden or not
     * @return True if the sheet is hidden
     */

    public boolean isHidden() {
        return isHidden;
    }

    /**
     * Mark this sheet as hidden
     */

    public void hideSheet() {
        isHidden = true;
    }

    /**
     * Mark this sheet as visible
    */
    public void showSheet() {
        isHidden = false;
    }

    /**
     * Returns the tab color of this sheet, or null if none is set.
     *
     * @return The tab color, or null
     */
    public Color getTabColor() {
        return tabColor;
    }

    /**
     * Sets the tab color displayed on the sheet tab at the bottom of the spreadsheet.
     * Pass null to remove the tab color.
     *
     * @param tabColor The color to apply to the tab, or null to clear it
     */
    public void setTabColor(Color tabColor) {
        this.tabColor = tabColor;
    }

    /**
     * Returns the number of frozen rows at the top of this sheet (0 = no freeze).
     *
     * @return Number of frozen rows
     */
    public int getFrozenRows() {
        return frozenRows;
    }

    /**
     * Freezes the top N rows so they remain visible when scrolling.
     * Pass 0 to remove the row freeze.
     *
     * @param rows Number of rows to freeze. Must be &gt;= 0.
     * @throws IllegalArgumentException if rows is negative
     */
    public void freezeRows(int rows) {
        if (rows < 0)
            throw new IllegalArgumentException("Number of frozen rows cannot be negative");
        this.frozenRows = rows;
    }

    /**
     * Returns the number of frozen columns at the left of this sheet (0 = no freeze).
     *
     * @return Number of frozen columns
     */
    public int getFrozenColumns() {
        return frozenColumns;
    }

    /**
     * Freezes the left N columns so they remain visible when scrolling.
     * Pass 0 to remove the column freeze.
     *
     * @param columns Number of columns to freeze. Must be &gt;= 0.
     * @throws IllegalArgumentException if columns is negative
     */
    public void freezeColumns(int columns) {
        if (columns < 0)
            throw new IllegalArgumentException("Number of frozen columns cannot be negative");
        this.frozenColumns = columns;
    }

    /**
     * Gets the default cell style of a specific column.
     * The default style is used as a fallback whenever a cell in the column doesn't specify its own style.
     * It's safe to manipulate the returned style object since it is a copy of the original one.
     *
     * @param column The index of the column
     * @throws IndexOutOfBoundsException if the column index is invalid
     * @return The default cell style of the column. It cannot be null.
     */
    public Style getDefaultColumnCellStyle(int column) {
        checkColumnRange(column);
        int index = getIndex(columns, column);
        if (index == columns.size())
            return ColumnStyle.default_style.getDefaultCellStyleCopy();
        else {
            return columns.get(index).column_style.getDefaultCellStyleCopy();
        }
    }

    /**
     * Sets the default cell style of a specific column.
     * The default style is used as a fallback whenever a cell in the column doesn't specify its own style.
     *
     * @param column The index of the column
     * @param defaultColumnCellStyle The default cell style of the column. A clone of this object will be stored.
     * @throws IndexOutOfBoundsException if the column is negative or &gt;= numColumns
     * @throws IllegalArgumentException if the style is null
     */
    public void setDefaultColumnCellStyle(int column, Style defaultColumnCellStyle) {
        checkColumnRange(column);
        Column item = getFieldForEditing(columns, Column::new, column);
        item.column_style.setDefaultCellStyle(defaultColumnCellStyle);
    }

    /**
     * Return the number of rows in this sheet, like getMaxRows().
     *
     * @deprecated Use {@link #getMaxRows()}, or {@link #getLastRowWithContent()} for the last row with data
     * @return The number of rows
     */
    public int getLastRow()
    {
        return getMaxRows();
    }

    /**
     * Return the number of columns in this sheet, like getMaxColumns().
     *
     * @deprecated Use {@link #getMaxColumns()}, or {@link #getLastColumnWithContent(int)} for the last column with data
     * @return The number of columns
     */
    public int getLastColumn()
    {
        return getMaxColumns();
    }

    /**
     * Trim the sheet removing unused rows/columns
     * @deprecated This function should not be called since it won't make any visible difference to the user. This is going to be moved to private visibility
     *
    */
    @Deprecated
    public void trim()
    {
        compact();
    }

    /** Merges adjacent identical rows, columns and cells; content is unchanged. */
    void compact()
    {
        compact(columns, Column::contentEquals);
        for (Row row : rows) {
            compact(row.cells, Cell::contentEquals);
        }
        compact(rows, Row::contentEquals); // rows compare their compacted cells
    }

    /** Folds each run of neighbours that are the same into its first item. */
    private static <T extends TableField> void compact(List<T> fields, BiPredicate<T, T> same)
    {
        int kept = 0;
        for (int i = 0; i < fields.size(); i++) {
            T item = fields.get(i);
            if (kept > 0 && same.test(fields.get(kept - 1), item)) {
                fields.get(kept - 1).num_repeated += item.num_repeated;
            }
            else {
                if (kept != i) {
                    fields.set(kept, item);
                }
                kept++;
            }
        }
        fields.subList(kept, fields.size()).clear();
    }

    /**
     * Determines if this sheet is protected, with or without a password
     * @return True if it's protected
     */
    public boolean isProtected()
    {
        return this.isProtected;
    }

    /**
     * Sets a password for a sheet (only the sheet, not the document!). SODS will ignore this setting but other consumers will ask for a password to the user
     * in order to access this specific sheet. In contrast with the global Spreadsheet method, this doesn't encrypt anything.
     * @param key the password. Set it to null to remove the protection of the sheet
     * @throws IllegalArgumentException if the password parameter is empty
     * @throws NoSuchAlgorithmException if your java installation doesn't have SHA-256 hash encryption
     */
    public void setPassword(String key) throws NoSuchAlgorithmException {
        if (key == null) {
            this.isProtected = false;
            this.hashed_password = null;
            this.hash_algorithm = null;
            return;
        }
        if (key.isEmpty())
            throw new IllegalArgumentException("Key is empty");

        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        this.hashed_password = Base64.getEncoder().encodeToString(digest.digest(
                key.getBytes(StandardCharsets.UTF_8)));

        this.hash_algorithm = "http://www.w3.org/2000/09/xmldsig#sha256";
        this.isProtected = true;
    }

    /** Marks the sheet as protected; a null password means protected without one. */
    void setRawPassword(String hashed_password, String algorithm) {
        if (algorithm == null)
            algorithm = "http://www.w3.org/2000/09/xmldsig#sha1";

        this.isProtected = true;
        this.hashed_password = hashed_password;
        this.hash_algorithm = algorithm;
    }

    String getHashedPassword()
    {
        return this.hashed_password;
    }

    String getHashedAlgorithm()
    {
        return this.hash_algorithm;
    }

    /**
     * Rename this sheet
     * @param newName The new name of the sheet
     */
    public void setName(String newName) {
        this.name = newName;
    }

    /**
         * Equals method, two sheets are considered the same if have the same name and the same content (include formatting)
         * @param o The object to compare
         */

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        Sheet sheet = (Sheet) o;
        if (!name.equals(sheet.name)) return false;
        if (numColumns != sheet.numColumns) return false;
        if (numRows != sheet.numRows) return false;
        if (isHidden != sheet.isHidden) return false;
        if (tabColor == null ? sheet.tabColor != null : !tabColor.equals(sheet.tabColor)) return false;
        if (frozenRows != sheet.frozenRows) return false;
        if (frozenColumns != sheet.frozenColumns) return false;

        compact();
        sheet.compact();

        if (!rows.equals(sheet.rows)) return false;
        return columns.equals(sheet.columns);
    }

    @Override
    public int hashCode() {
        // equals() compares the compacted form
        compact();
        int result = rows.hashCode();
        result = 31 * result + columns.hashCode();
        result = 31 * result + name.hashCode();
        result = 31 * result + numColumns;
        result = 31 * result + numRows;
        result = 31 * result + (isHidden ? 1 : 0);
        result = 31 * result + (tabColor != null ? tabColor.hashCode() : 0);
        result = 31 * result + frozenRows;
        result = 31 * result + frozenColumns;
        return result;
    }

    /**
     * compareTo method, this comparator only compare the names
     * Note: this class has a natural ordering that is inconsistent with equals.
     * @param o The object to compare
     */
    @Override
    public int compareTo(Sheet o) {
        return name.compareTo(o.getName());
    }

    @Override
    public String toString() {
        return "Sheet{" +
                "\ndimensions=" + getLastRow() + "x" + getLastColumn() +
                ",\nname='" + name + '\'' +
                ",\nishidden=" + isHidden +
                '}';
    }
}
