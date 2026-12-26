package com.github.miachm.sods;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

class Row extends TableField {
    private static final Cell NEVER_WRITTEN = new Cell();

    RowStyle row_style = new RowStyle();
    List<Cell> cells = new ArrayList<>();

    @Override
    public Object clone()
    {
        Row row = (Row) super.clone();
        row.row_style = (RowStyle) row_style.clone();
        // Force list clone
        row.cells = new ArrayList<>(cells.size());
        for (Cell cell : cells) row.cells.add((Cell)cell.clone());
        return row;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Row row = (Row) o;
        return num_repeated == row.num_repeated && contentEquals(row);
    }

    /** Equal apart from how many times the row is repeated. */
    boolean contentEquals(Row row) {
        return row_style.equals(row.row_style) && cells.equals(row.cells);
    }

    /** Like contentEquals, but a cell that was cleared equals one that was never written. */
    boolean looksEqual(Row row) {
        return row_style.equals(row.row_style) && sameItems(cells, row.cells, NEVER_WRITTEN, Cell::contentEquals);
    }

    /** A hash that agrees with looksEqual. */
    int looksHash() {
        return 31 * row_style.hashCode()
                + hashItems(cells, cell -> cell.contentEquals(NEVER_WRITTEN) ? 0 : cell.hashCode());
    }

    @Override
    public int hashCode() {
        return Objects.hash(row_style, cells, num_repeated);
    }
}
