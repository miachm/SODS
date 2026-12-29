package com.github.miachm.sods;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

class Cell extends TableField {
    private Object value;
    private String formula;
    private Style style = Style.default_style;
    private GroupCell group;
    private OfficeAnnotation annotation;
    private List<LinkedValue> linkedValues;

    Cell()
    {
        linkedValues = new ArrayList<>();
    }

    /** Copies style and linked values; the merge group is shared (callers re-map it). */
    @Override
    public Object clone() {
        Cell copy = (Cell) super.clone();
        if (!style.isDefault()) {
            try {
                copy.style = (Style) style.clone();
            } catch (CloneNotSupportedException e) {
                throw new AssertionError("Style is not cloneable", e);
            }
        }
        copy.linkedValues = new ArrayList<>(linkedValues);
        return copy;
    }

    GroupCell getGroup() {
        return group;
    }

    void setGroup(GroupCell group) {
        this.group = group;
    }

    /** True for every cell of a merge except its top-left cell, which holds the content. */
    boolean isCovered() {
        return group != null && group.getCell() != this;
    }

    Style getStyle()
    {
        if (style.isDefault())
            style = new Style();

        return style;
    }

    Style getStyleCopy()
    {
        if (style.isDefault())
            return new Style();
        try {
            return (Style) style.clone();
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e.toString());
        }
    }

    void setStyle(Style style)
    {
        if (style == null) {
            this.style = Style.default_style;
            return;
        }
        try {
            this.style = (Style) style.clone();
        } catch (CloneNotSupportedException e) {
            throw new AssertionError("Style is not cloneable");
        }
    }

    void clear()
    {
        value = null;
        formula = null;
        style = Style.default_style;
        annotation = null;
        if (!linkedValues.isEmpty()) {
            linkedValues = new ArrayList<>();
        }
    }

    String getFormula() {
        return formula;
    }

    Object getValue(){
        return value;
    }
    void setValue(Object value)
    {
        if (this.value != null && !this.value.equals(value) && !linkedValues.isEmpty()) {
            linkedValues = new ArrayList<>(); // they were part of the old value
        }
        this.value = value;
        boolean isText = Style.PLAIN_DATA_STYLE.equals(style.getDataStyle());
        if (value instanceof LocalDate) {
            if (style.getDataStyle() == null || isText) { // the text format shows a date as a plain number
                getStyle().setDataStyle(Style.ISO_DATE_DATA_STYLE);
            }
        } else if (Style.ISO_DATE_DATA_STYLE.equals(style.getDataStyle())
                || (isText && !(value == null || value instanceof Number
                || OfficeValueType.ofJavaType(value.getClass()) == OfficeValueType.STRING))) {
            getStyle().setDataStyle(null);
        }
    }

    public void setFormula(String formula) {
        if (formula != null && formula.startsWith("of:")) {
            formula = convertFormula(formula);
        }
        this.formula = formula;
    }

    /** Turns an OpenFormula expression such as of:=[.A1]*2.5 into =A1*2.5. */
    private String convertFormula(String formula) {
        formula = formula.trim();
        formula = formula.substring("of:".length());
        if (formula.indexOf('[') < 0) {
            return formula; // no references, nothing to change
        }

        StringBuilder result = new StringBuilder(formula.length());
        int copied = 0; // characters before this index are already in result
        boolean inString = false;
        boolean inReference = false;
        boolean inQuotedName = false;
        for (int i = 0; i < formula.length(); i++) {
            char character = formula.charAt(i);
            boolean drop = false;
            if (inReference) {
                if (character == '\'') {
                    inQuotedName = !inQuotedName; // a sheet or file name; '' toggles twice
                }
                else if (!inQuotedName && character == ']') {
                    inReference = false;
                    drop = true;
                }
                // an address without a sheet name starts with '.'
                else if (!inQuotedName && character == '.' && (formula.charAt(i - 1) == '[' || formula.charAt(i - 1) == ':')) {
                    drop = true;
                }
            }
            else if (character == '"') {
                inString = !inString;
            }
            else if (!inString && character == '[') {
                inReference = true;
                drop = true;
            }
            if (drop) {
                result.append(formula, copied, i);
                copied = i + 1;
            }
        }
        result.append(formula, copied, formula.length());

        return result.toString();
    }

    public OfficeAnnotation getAnnotation()
    {
        return this.annotation;
    }

    public void setAnnotation(OfficeAnnotation annotation) {
        this.annotation = annotation;
    }

    List<LinkedValue> getLinkedValues() {
        return linkedValues;
    }

    boolean hasLinkedValues() {
        return !linkedValues.isEmpty();
    }

    void setLinkedValues(List<LinkedValue> linkedValues) {
        // copy: one list is often applied to a whole range
        this.linkedValues = linkedValues == null ? new ArrayList<>() : new ArrayList<>(linkedValues);
    }

    void addLinkedValue(LinkedValue linkedValue) {
        this.linkedValues.add(linkedValue);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        Cell cell = (Cell) o;
        return num_repeated == cell.num_repeated && contentEquals(cell);
    }

    /** Equal apart from how many times the cell is repeated. */
    boolean contentEquals(Cell cell) {
        GroupCell groupCell = getGroup();
        GroupCell otherGroup = cell.getGroup();
        // a merged cell only equals a cell of the same merge
        if ((groupCell == null) != (otherGroup == null)) {
            return false;
        }

        if (groupCell != null) {
            if (!groupCell.equals(otherGroup)) {
                return false;
            }
            // the top-left cell holds the merge: if it equaled a covered cell, saving would fold them into one
            boolean covered = groupCell.getCell() != this;
            boolean otherCovered = otherGroup.getCell() != cell;
            if (covered != otherCovered) {
                return false;
            }
            if (covered) {
                return true; // covered cells have no content of their own
            }
        }

        if (!Objects.equals(value, cell.value)) return false;
        if (!Objects.equals(formula, cell.formula)) return false;
        if (!Objects.equals(annotation, cell.annotation)) return false;
        if (!Objects.equals(linkedValues, cell.linkedValues)) return false;
        return style.equals(cell.style); // getStyle() replaces the shared default style
    }

    @Override
    public int hashCode()
    {
        GroupCell groupCell = getGroup();
        if (groupCell != null && groupCell.getCell() != this)
            return groupCell.hashCode(); // a covered cell has no content of its own; its row counts the repeats

        int result = value != null ? value.hashCode() : 0;
        result = 31 * result + (formula != null ? formula.hashCode() : 0);
        result = 31 * result + style.hashCode();
        result = 31 * result + (group != null ? group.hashCode() : 0);
        result = 31 * result + (annotation != null ? annotation.hashCode() : 0);
        result = 31 * result + linkedValues.hashCode();
        return result;
    }

    @Override
    public String toString() {
        if (getGroup() == null || getGroup().getCell() == this)
            return "Cell{" +
                    "value=" + value +
                    ", linkedValues='" + Arrays.toString(linkedValues.toArray()) + '\'' +
                    ", formula='" + formula + '\'' +
                    ", style=" + style +
                    ", num_repeated=" + num_repeated +
                    '}';
        else {
            return getGroup().getCell().toString();
        }
    }
}