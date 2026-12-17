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
        linkedValues = new ArrayList<>();
    }

    String getFormula() {
        return formula;
    }

    Object getValue(){
        return value;
    }
    void setValue(Object value)
    {
        this.value = value;
        if (value instanceof LocalDate) {
            if (style.getDataStyle() == null) {
                getStyle().setDataStyle(Style.ISO_DATE_DATA_STYLE);
            }
        } else if (Style.ISO_DATE_DATA_STYLE.equals(style.getDataStyle())) {
            getStyle().setDataStyle(null);
        }
    }

    public void setFormula(String formula) {
        if (formula != null && formula.startsWith("of:")) {
            formula = convertFormula(formula);
        }
        this.formula = formula;
    }

    private String convertFormula(String formula) {
        formula = formula.trim();
        formula = formula.substring("of:".length());

        StringBuilder result = new StringBuilder();
        for (int i = 0;i < formula.length();i++) {
            char character = formula.charAt(i);
            if (character != '[' && character != ']' && character != '.') {
                result.append(character);
            }
        }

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

        GroupCell groupCell = getGroup();

        if (groupCell != null) {
            if (!groupCell.equals(cell.getGroup())) {
                return false;
            }
            if (groupCell.getCell() != this){
                return groupCell.getCell().equals(cell.getGroup().getCell());
            }
        }

        if (!Objects.equals(value, cell.value)) return false;
        if (!Objects.equals(formula, cell.formula)) return false;
        if (!Objects.equals(annotation, cell.annotation)) return false;
        if (!Objects.equals(num_repeated, cell.num_repeated)) return false;
        if (!Objects.equals(linkedValues, cell.linkedValues)) return false;
        return style.equals(cell.getStyle());
    }

    @Override
    public int hashCode()
    {
        GroupCell groupCell = getGroup();
        if (groupCell != null && groupCell.getCell() != this)
            return groupCell.getCell().hashCode();

        int result = value != null ? value.hashCode() : 0;
        result = 31 * result + (formula != null ? formula.hashCode() : 0);
        result = 31 * result + style.hashCode();
        result = 31 * result + (group != null ? group.hashCode() : 0);
        result = 31 * result + annotation.hashCode();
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