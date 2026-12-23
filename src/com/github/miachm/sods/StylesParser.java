package com.github.miachm.sods;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

class StylesParser {
    private static final String[] BORDER_ATTRIBUTES = {
            "fo:border", "fo:border-top", "fo:border-bottom", "fo:border-left", "fo:border-right"
    };
    private final OdsOptionParameters options;
    private Map<String, Style> cellStyles = new HashMap<>();
    private Map<String, ColumnStyle> columnStyles = new HashMap<>();
    private Map<String, RowStyle> rowStyles = new HashMap<>();
    private Map<String, TableStyle> tableStyles = new HashMap<>();
    private final Map<String, Map<String, String>> cellBorders = new HashMap<>(); // border attributes, by cell style
    private final Map<String, DataFormat.Definition> dataStyles = new HashMap<>();

    /** A cell style as written in the file, without what it inherits. */
    private static class CellStyleEntry {
        private String parent;
        private String dataStyle;
        private final List<XmlReaderInstance> properties = new ArrayList<>();
    }

    public StylesParser(OdsOptionParameters options) {
        this.options = options;
        cellStyles.put("Default", new Style());
    }

    public void parseStyles(XmlReaderInstance reader) {
        if (reader == null) {
            logger().fine("No styles section found.");
            return;
        }
        logger().info("Parsing styles");
        int cellCount = 0;
        int columnCount = 0;
        int rowCount = 0;
        int tableCount = 0;
        // Each entry: [ownerStyleName, applyStyleName, conditionString]
        List<String[]> deferredMaps = new ArrayList<>();
        Map<String, CellStyleEntry> cellEntries = new LinkedHashMap<>();
        String[] tags = Arrays.copyOf(DataFormat.STYLE_TAGS, DataFormat.STYLE_TAGS.length + 1);
        tags[tags.length - 1] = "style:style";
        while (reader.hasNext()) {
            XmlReaderInstance instance = reader.nextElement(tags);
            if (instance == null) break;
            String name = instance.getAttribValue("style:name");
            if (!instance.getTag().equals("style:style")) {
                dataStyles.put(name, DataFormat.read(instance));
                continue;
            }
            String family = instance.getAttribValue("style:family");
            if (name == null || family == null) {
                logger().warning("Skipping style with missing name or family.");
                continue;
            }
            switch (family) {
                case "table-cell":
                    cellEntries.put(name, readCellStyleEntry(instance, deferredMaps, name));
                    cellCount++;
                    break;
                case "table-column":
                    ColumnStyle columnStyle = readColumnStyleEntry(instance);
                    columnStyles.put(name, columnStyle);
                    columnCount++;
                    break;
                case "table-row":
                    RowStyle rowStyle = readRowStyleEntry(instance);
                    rowStyles.put(name, rowStyle);
                    rowCount++;
                    break;
                case "table":
                    TableStyle tableStyle = readTableStyleEntry(instance);
                    tableStyles.put(name, tableStyle);
                    tableCount++;
                    break;
                default:
                    logger().warning("Skipping unsupported style family: " + family);
                    break;
            }
        }
        while (!cellEntries.isEmpty()) {
            resolveCellStyle(cellEntries.keySet().iterator().next(), cellEntries);
        }
        resolveConditionalFormats(deferredMaps);
        logger().info("Styles loaded: cell=" + cellCount + ", column=" + columnCount
                + ", row=" + rowCount + ", table=" + tableCount);
    }

    private void resolveConditionalFormats(List<String[]> deferredMaps) {
        for (String[] entry : deferredMaps) {
            String ownerName = entry[0];
            String applyName = entry[1];
            String condition = entry[2];
            Style ownerStyle = cellStyles.get(ownerName);
            Style applyStyle = cellStyles.get(applyName);
            if (ownerStyle == null) {
                logger().warning("Cannot resolve conditional format: owner style '" + ownerName + "' not found.");
                continue;
            }
            if (applyStyle == null) {
                logger().warning("Cannot resolve conditional format: apply style '" + applyName + "' not found.");
                continue;
            }
            ownerStyle.addCondition(new ConditionalFormat(applyStyle, condition));
        }
    }

    private CellStyleEntry readCellStyleEntry(XmlReaderInstance reader, List<String[]> deferredMaps, String ownerName) {
        CellStyleEntry entry = new CellStyleEntry();
        entry.parent = reader.getAttribValue("style:parent-style-name");
        entry.dataStyle = reader.getAttribValue("style:data-style-name");
        XmlReaderInstance instance;
        while ((instance = reader.nextElement("style:text-properties",
                "style:table-cell-properties",
                "style:paragraph-properties",
                "style:map")) != null) {
            if (!instance.getTag().equals("style:map")) {
                entry.properties.add(instance);
                continue;
            }
            String key = instance.getAttribValue("style:apply-style-name");
            String condition = instance.getAttribValue("style:condition");
            if (key != null && condition != null) {
                deferredMaps.add(new String[]{ownerName, key, condition});
            }
        }
        return entry;
    }

    /** Builds a style on top of its parents, and takes them all out of the entries. The parent may come later in the file. */
    private void resolveCellStyle(String name, Map<String, CellStyleEntry> entries) {
        Deque<String> names = new ArrayDeque<>();
        Deque<CellStyleEntry> chain = new ArrayDeque<>();
        String parent = name;
        CellStyleEntry next;
        while ((next = entries.remove(parent)) != null) { // a style which is its own ancestor stops here too
            names.push(parent);
            chain.push(next);
            parent = next.parent;
        }

        while (!chain.isEmpty()) {
            CellStyleEntry entry = chain.pop();
            Style style = copyWithoutConditions(cellStyles.get(parent));
            Map<String, String> borders = new HashMap<>();
            if (cellBorders.containsKey(parent)) borders.putAll(cellBorders.get(parent));
            for (XmlReaderInstance properties : entry.properties) {
                applyProperties(style, properties, borders);
            }
            style.setBorders(readBorders(borders));
            if (entry.dataStyle != null) style.setDataStyle(getDataStyle(entry.dataStyle));

            parent = names.pop();
            cellStyles.put(parent, style);
            cellBorders.put(parent, borders);
        }
    }

    private static Style copyWithoutConditions(Style style) {
        if (style == null) return new Style();
        try {
            Style copy = (Style) style.clone();
            while (!copy.getConditions().isEmpty()) {
                copy.removeCondition(copy.getConditions().size() - 1);
            }
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new AssertionError("Style is not cloneable", e);
        }
    }

    /** The format code of a data style; null if it is the general one, missing or not supported. */
    private String getDataStyle(String name) {
        DataFormat.Definition definition = dataStyles.get(name);
        if (definition == null) return null;
        try {
            return DataFormat.toCode(definition, dataStyles);
        } catch (IllegalArgumentException e) {
            logger().warning("Skipping data style '" + name + "': " + e.getMessage());
            return null;
        }
    }

    /** Applies the attributes that are present; the others keep the value of the parent style. */
    private void applyProperties(Style style, XmlReaderInstance instance, Map<String, String> borders) {
        switch (instance.getTag()) {
            case "style:text-properties":
                String bold = instance.getAttribValue("fo:font-weight");
                if (bold != null) style.setBold(bold.equals("bold"));

                String italic = instance.getAttribValue("fo:font-style");
                if (italic != null) style.setItalic(italic.equals("italic"));

                String underline = instance.getAttribValue("style:text-underline-style");
                if (underline != null) style.setUnderline(underline.equals("solid"));

                String lineThrough = instance.getAttribValue("style:text-line-through-style");
                if (lineThrough != null) style.setLineThrough(lineThrough.equals("solid"));

                String fontcolor = instance.getAttribValue("fo:color");
                if ("true".equals(instance.getAttribValue("style:use-window-font-color"))) {
                    style.setFontColor(null);
                } else if (fontcolor != null && !fontcolor.equals("transparent")) {
                    try {
                        style.setFontColor(new Color(fontcolor));
                    } catch (IllegalArgumentException e) {
                        logger().warning(e.getMessage());
                    }
                }

                String fontsize = instance.getAttribValue("fo:font-size");
                if (fontsize != null && fontsize.endsWith("pt")) {
                    try {
                        int index = fontsize.lastIndexOf("pt");
                        int fontSize = (int) Math.round(Double.parseDouble(fontsize.substring(0, index)));
                        style.setFontSize(fontSize);
                    } catch (NumberFormatException e) {
                        logger().warning("Invalid font size: " + fontsize);
                    }
                } else if (fontsize != null && fontsize.endsWith("%") && style.getFontSize() != -1) {
                    try {
                        double percent = Double.parseDouble(fontsize.substring(0, fontsize.length() - 1));
                        style.setFontSize((int) Math.round(style.getFontSize() * percent / 100)); // of the parent's
                    } catch (IllegalArgumentException e) {
                        logger().warning("Invalid font size: " + fontsize);
                    }
                }

                String fontFamily = instance.getAttribValue("fo:font-family");
                if (fontFamily == null || fontFamily.isEmpty()) {
                    fontFamily = instance.getAttribValue("style:font-name");
                }
                if (fontFamily != null && !fontFamily.isEmpty()) {
                    style.setFontFamily(fontFamily);
                }
                break;

            case "style:table-cell-properties":
                String backgroundColor = instance.getAttribValue("fo:background-color");
                if ("transparent".equals(backgroundColor)) {
                    style.setBackgroundColor(null);
                } else if (backgroundColor != null) {
                    try {
                        style.setBackgroundColor(new Color(backgroundColor));
                    } catch (IllegalArgumentException e) {
                        logger().warning(e.getMessage());
                    }
                }

                String verticalAlign = instance.getAttribValue("style:vertical-align");
                if (verticalAlign != null) {
                    Style.VERTICAL_TEXT_ALIGMENT pos = null;
                    switch (verticalAlign.toLowerCase()) {
                        case "middle": pos = Style.VERTICAL_TEXT_ALIGMENT.Middle; break;
                        case "top": pos = Style.VERTICAL_TEXT_ALIGMENT.Top; break;
                        case "bottom": pos = Style.VERTICAL_TEXT_ALIGMENT.Bottom; break;
                    }
                    style.setVerticalTextAligment(pos);
                }

                String wrap = instance.getAttribValue("fo:wrap-option");
                if (wrap != null) style.setWrap(wrap.equals("wrap"));

                if (instance.getAttribValue("fo:border") != null) borders.clear(); // it sets the four sides
                for (String attribute : BORDER_ATTRIBUTES) {
                    String border = instance.getAttribValue(attribute);
                    if (border != null) borders.put(attribute, border);
                }
                break;

            case "style:paragraph-properties":
                String align = instance.getAttribValue("fo:text-align");
                if (align != null) {
                    Style.TEXT_ALIGMENT pos = null;
                    switch (align) {
                        case "center": pos = Style.TEXT_ALIGMENT.Center; break;
                        case "end": pos = Style.TEXT_ALIGMENT.Right; break;
                        case "start": pos = Style.TEXT_ALIGMENT.Left; break;
                    }
                    style.setTextAligment(pos);
                }
                break;

        }
    }

    /** Reads the fo:border attributes; null if there is no visible border. */
    private static Borders readBorders(Map<String, String> attributes) {
        String all = attributes.get("fo:border");
        String top = attributes.get("fo:border-top");
        String bottom = attributes.get("fo:border-bottom");
        String left = attributes.get("fo:border-left");
        String right = attributes.get("fo:border-right");

        if (isBorderOff(all)) {
            all = null;
        } else if (isBorderOff(top) || isBorderOff(bottom) || isBorderOff(left) || isBorderOff(right)) {
            // Borders cannot turn off one side of a global border, so give each side its own
            if (top == null) top = all;
            if (bottom == null) bottom = all;
            if (left == null) left = all;
            if (right == null) right = all;
            all = null;
        }

        Borders borders = new Borders();
        if (all != null) {
            borders.setBorder(true);
            borders.setBorderProperties(all);
        }
        if (top != null && !isBorderOff(top)) {
            borders.setBorderTop(true);
            borders.setBorderTopProperties(top);
        }
        if (bottom != null && !isBorderOff(bottom)) {
            borders.setBorderBottom(true);
            borders.setBorderBottomProperties(bottom);
        }
        if (left != null && !isBorderOff(left)) {
            borders.setBorderLeft(true);
            borders.setBorderLeftProperties(left);
        }
        if (right != null && !isBorderOff(right)) {
            borders.setBorderRight(true);
            borders.setBorderRightProperties(right);
        }
        return borders.anyBorder() ? borders : null;
    }

    /** True if a border is given but its line style is none or hidden, or it is blank. */
    private static boolean isBorderOff(String border) {
        if (border == null) return false;
        String value = border.trim();
        if (value.isEmpty()) return true;
        for (String part : value.split("\\s+")) {
            if (part.equals("none") || part.equals("hidden")) return true;
        }
        return false;
    }

    private ColumnStyle readColumnStyleEntry(XmlReaderInstance reader) {
        ColumnStyle style = new ColumnStyle();
        while (reader.hasNext()) {
            XmlReaderInstance instance = reader.nextElement("style:table-column-properties");
            if (instance == null) return style;
            String columnWidth = instance.getAttribValue("style:column-width");
            if (columnWidth != null) style.setWidth(columnWidth);
        }
        return style;
    }

    private RowStyle readRowStyleEntry(XmlReaderInstance reader) {
        RowStyle style = new RowStyle();
        while (reader.hasNext()) {
            XmlReaderInstance instance = reader.nextElement("style:table-row-properties");
            if (instance == null) return style;
            String rowHeight = instance.getAttribValue("style:row-height");
            if (rowHeight != null) style.setHeight(rowHeight);
        }
        return style;
    }

    private TableStyle readTableStyleEntry(XmlReaderInstance reader) {
        TableStyle style = new TableStyle();
        while (reader.hasNext()) {
            XmlReaderInstance instance = reader.nextElement("style:table-properties");
            if (instance == null) return style;
            String display = instance.getAttribValue("table:display");
            if (display != null) style.setHidden(display.equals("false"));
            String tabColorStr = instance.getAttribValue("table:tab-color");
            if (tabColorStr != null && !tabColorStr.isEmpty()) {
                try {
                    style.setTabColor(new Color(tabColorStr));
                } catch (Exception ignored) {}
            }
        }
        return style;
    }

    public Style getCellStyle(String name) {
        return cellStyles.get(name);
    }

    public ColumnStyle getColumnStyle(String name) {
        return columnStyles.get(name);
    }

    public RowStyle getRowStyle(String name) {
        return rowStyles.get(name);
    }

    public TableStyle getTableStyle(String name) {
        return tableStyles.get(name);
    }

    private Logger logger() {
        return options == null ? Logger.getLogger("ODS_Reader") : options.getLogger();
    }
}
