package com.github.miachm.sods;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.github.miachm.sods.OpenDocumentNamespaces.*;

class SheetWriter {
    private final SpreadSheet spread;
    private final StyleWriter styleWriter;
    private final ChartWriter chartWriter;

    SheetWriter(SpreadSheet spread, StyleWriter styleWriter, ChartWriter chartWriter) {
        this.spread = spread;
        this.styleWriter = styleWriter;
        this.chartWriter = chartWriter;
    }

    void writeContent(XMLStreamWriter out) throws XMLStreamException {
        out.writeStartElement(OFFICE, "body");
        out.writeStartElement(OFFICE, "spreadsheet");

        for (Sheet sheet : spread.getSheets()) {
            out.writeStartElement(TABLE, "table");
            out.writeAttribute(TABLE, "name", sheet.getName());
            if (sheet.isHidden() || sheet.getTabColor() != null) {
                TableStyle tableStyle = new TableStyle();
                tableStyle.setHidden(sheet.isHidden());
                tableStyle.setTabColor(sheet.getTabColor());
                String name = styleWriter.getTableStyleName(tableStyle);
                if (name != null)
                    out.writeAttribute(TABLE, "style-name", name);
            }
            if (sheet.isProtected()) {
                out.writeAttribute(TABLE, "protected", "true");
                if (sheet.getHashedPassword() != null) {
                    out.writeAttribute(TABLE, "protection-key", sheet.getHashedPassword());
                    out.writeAttribute(TABLE, "protection-key-digest-algorithm", sheet.getHashedAlgorithm());
                }
            }

            writeShapes(out, sheet);
            writeColumnsStyles(out, sheet);
            writeRows(out, sheet);

            out.writeEndElement();
        }

        out.writeEndElement();
        out.writeEndElement();
    }

    private void writeColumnsStyles(XMLStreamWriter out, Sheet sheet) throws XMLStreamException {
        for (Column column : sheet.getColumnsInternal()){
            out.writeStartElement(TABLE, "table-column");
            if (column.num_repeated > 1)
                out.writeAttribute(TABLE, "number-columns-repeated", "" + column.num_repeated);

            Double width = column.column_style.getWidth();
            if (width != null) {
                String name = styleWriter.getColumnStyleName(width);
                if (name != null)
                    out.writeAttribute(TABLE, "style-name", name);
            }

            if (column.column_style.isHidden())
                out.writeAttribute(TABLE, "visibility", "collapse");

            Style defaultCellStyle = column.column_style.getDefaultCellStyleDangerous();
            if (!defaultCellStyle.isDefault()) {
                String name = styleWriter.getCellStyleName(defaultCellStyle);
                if (name != null)
                    out.writeAttribute(TABLE, "default-cell-style-name", name);
            }

            out.writeEndElement();
        }
    }

    private void writeRows(XMLStreamWriter out, Sheet sheet) throws XMLStreamException {
        Map<Long, List<SheetImage>> anchoredImages = buildAnchoredImageMap(sheet);
        int rowIndex = 0;
        for (Row row : sheet.getRowsInternal()) {
            int repeatRows = Math.max(1, row.num_repeated);
            // written one by one: rows inside a merge, as ODF 1.3 part 3 section 19.681 asks,
            // and rows with a formula, which LibreOffice cannot open repeated, or loses the formula
            if (repeatRows > 1 && (hasMergedCells(row) || hasFormula(row)
                    || hasImagesInRowSpan(anchoredImages, rowIndex, repeatRows))) {
                for (int i = 0; i < repeatRows; i++) {
                    writeRow(out, row, 1, rowIndex + i, anchoredImages);
                }
            } else {
                writeRow(out, row, repeatRows, rowIndex, anchoredImages);
            }
            rowIndex += repeatRows;
        }
    }

    private static boolean hasMergedCells(Row row) {
        for (Cell cell : row.cells) {
            if (cell.getGroup() != null) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasFormula(Row row) {
        for (Cell cell : row.cells) {
            if (cell.getFormula() != null) {
                return true;
            }
        }
        return false;
    }

    private void writeRow(XMLStreamWriter out, Row row, int repeatRows, int rowIndex,
                          Map<Long, List<SheetImage>> anchoredImages) throws XMLStreamException {
        out.writeStartElement(TABLE, "table-row");
        if (repeatRows > 1) {
            out.writeAttribute(TABLE, "number-rows-repeated", "" + repeatRows);
        }
        writeRowStyles(out, row);

        int columnIndex = 0;
        for (Cell cell : row.cells) {
            int repeatColumns = Math.max(1, cell.num_repeated);
            // LibreOffice reads a repeated cell with a formula as one cell
            if (repeatColumns > 1 && (cell.getFormula() != null
                    || hasImagesInColumnSpan(anchoredImages, rowIndex, columnIndex, repeatColumns))) {
                for (int i = 0; i < repeatColumns; i++) {
                    writeCell(out, cell, anchoredImages, rowIndex, columnIndex + i, 1);
                }
            } else {
                writeCell(out, cell, anchoredImages, rowIndex, columnIndex, repeatColumns);
            }
            columnIndex += repeatColumns;
        }

        out.writeEndElement();
    }

    private void writeShapes(XMLStreamWriter out, Sheet sheet) throws XMLStreamException {
        List<SheetImage> images = sheet.getImages();
        List<SheetImage> unanchoredImages = filterUnanchoredImages(images);
        boolean hasImages = !unanchoredImages.isEmpty();
        boolean hasCharts = chartWriter.hasCharts(sheet);
        if (!hasImages && !hasCharts) {
            return;
        }
        out.writeStartElement(TABLE, "shapes");
        int zIndex = 0;
        if (hasCharts) {
            zIndex = chartWriter.writeDrawFramesContent(out, sheet, zIndex);
        }
        if (hasImages) {
            writeImageFrames(out, unanchoredImages, zIndex);
        }
        out.writeEndElement();
    }

    private void writeImageFrames(XMLStreamWriter out, List<SheetImage> images, int startZIndex) throws XMLStreamException {
        int zIndex = startZIndex;
        for (SheetImage image : images) {
            if (image == null) continue;
            String path = image.getPath();
            if (path == null) continue;
            out.writeStartElement(DRAW, "frame");
            out.writeAttribute(DRAW, "z-index", String.valueOf(zIndex++));
            if (image.getName() != null) {
                out.writeAttribute(DRAW, "name", image.getName());
            }
            out.writeAttribute(SVG, "width", normalizeSize(image.getWidth(), "5cm"));
            out.writeAttribute(SVG, "height", normalizeSize(image.getHeight(), "5cm"));
            out.writeAttribute(SVG, "x", normalizeSize(image.getX(), "0cm"));
            out.writeAttribute(SVG, "y", normalizeSize(image.getY(), "0cm"));

            out.writeStartElement(DRAW, "image");
            out.writeAttribute(XLINK, "href", path);
            out.writeAttribute(XLINK, "type", "simple");
            out.writeAttribute(XLINK, "show", "embed");
            out.writeAttribute(XLINK, "actuate", "onLoad");
            if (image.getMimeType() != null) {
                out.writeAttribute(DRAW, "mime-type", image.getMimeType());
            }
            out.writeEndElement();

            out.writeEndElement();
        }
    }

    private String normalizeSize(String size, String fallback) {
        if (size == null || size.trim().isEmpty()) {
            return fallback;
        }
        String trimmed = size.trim();
        if (trimmed.endsWith("cm") || trimmed.endsWith("mm") || trimmed.endsWith("in") || trimmed.endsWith("pt")) {
            return trimmed;
        }
        return trimmed + "cm";
    }

    private void writeRowStyles(XMLStreamWriter out, Row row) throws XMLStreamException {
        if (row.row_style.isHidden())
            out.writeAttribute(TABLE, "visibility", "collapse");

        writeRowHeight(out, row);
    }

    private void writeCell(XMLStreamWriter out, Cell cell, Map<Long, List<SheetImage>> anchoredImages,
                           int rowIndex, int columnIndex, int repeatColumns) throws XMLStreamException {
        String formula = cell.getFormula();
        Style style = cell.getStyle();

        GroupCell group = cell.getGroup();
        if (group != null) {
            if (group.getCell() != cell) {
                out.writeStartElement(TABLE, "covered-table-cell");
                if (repeatColumns > 1) {
                    out.writeAttribute(TABLE, "number-columns-repeated", "" + repeatColumns);
                }
                out.writeEndElement();
                return;
            }
        }
        out.writeStartElement(TABLE, "table-cell");
        if (repeatColumns > 1)
            out.writeAttribute(TABLE, "number-columns-repeated", ""+ repeatColumns);
        if (group != null) {
            if (group.getLength().getY() > 1)
                out.writeAttribute(TABLE, "number-columns-spanned", "" + group.getLength().getY());
            if (group.getLength().getX() > 1)
                out.writeAttribute(TABLE, "number-rows-spanned", "" + group.getLength().getX());
        }

        if (formula != null)
            out.writeAttribute(TABLE, "formula", formula);

        styleWriter.setCellStyle(out, style);
        writeValue(out, cell);
        writeCellImages(out, anchoredImages, rowIndex, columnIndex);
        out.writeEndElement();
    }

    /**
     * Writes cell text, with tabs and line breaks as text:tab and text:line-break.
     * A single space between other characters is written as is, as ODF keeps it; leading and
     * trailing spaces, spaces after a tab or line break and the extra spaces of a run are written
     * as text:s.
     * Runs of other characters are written together, see writeRun.
     */
    private static void writeText(XMLStreamWriter out, String text) throws XMLStreamException {
        int start = 0; // first character not yet written
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            boolean plainSpace = c == ' ' && i > 0 && i + 1 < text.length() && !isWhitespace(text.charAt(i - 1));
            if (!isWhitespace(c) || plainSpace) {
                i++;
                continue;
            }
            writeRun(out, text, start, i);
            if (c == ' ') {
                int count = 1;
                while (i + count < text.length() && text.charAt(i + count) == ' ') {
                    count++;
                }
                out.writeStartElement(TEXT, "s");
                if (count > 1) {
                    out.writeAttribute(TEXT, "c", String.valueOf(count));
                }
                out.writeEndElement();
                i += count;
            } else if (c == '\t') {
                out.writeEmptyElement(TEXT, "tab");
                i++;
            } else {
                out.writeEmptyElement(TEXT, "line-break");
                i++;
            }
            start = i;
        }
        writeRun(out, text, start, text.length());
    }

    /** Writes text[start, end) in chunks, so the XML writer never copies a long text whole. */
    private static void writeRun(XMLStreamWriter out, String text, int start, int end) throws XMLStreamException {
        while (start < end) {
            int stop = Math.min(end, start + 8192);
            if (stop < end && Character.isHighSurrogate(text.charAt(stop - 1))) {
                stop--; // keep a surrogate pair in one call
            }
            out.writeCharacters(text.substring(start, stop));
            start = stop;
        }
    }

    private static boolean isWhitespace(char c) {
        return c == ' ' || c == '\t' || c == '\n';
    }

    private void writeValue(XMLStreamWriter out, Cell cell) throws XMLStreamException {
        if (!cell.hasLinkedValues()) {
            Object v = cell.getValue();
            if (v != null) {
                OfficeValueType valueType = OfficeValueType.ofJavaType(v.getClass());
                /*
                    This fixes issue #65.
                    LibreOffice only writes the "string-value" attribute for formulaic cells. Writing it for non-formulaic
                    cells makes LibreOffice discard newlines when opening the sheet.
                 */
                if (valueType != OfficeValueType.STRING || cell.getFormula() != null) {
                    valueType.write(v, out);
                }
                else if (valueType == OfficeValueType.STRING) {
                    out.writeAttribute(OFFICE, "value-type", "string");
                }

                out.writeStartElement(TEXT, "p");
                String text = XmlText.clean(v.toString());

                writeText(out, text);

                out.writeEndElement();
            }
        }
        else {
            List<LinkedValue> links = cell.getLinkedValues();
            if (links != null && !links.isEmpty()) {
                out.writeAttribute(OFFICE, "value-type", "string"); // the value is the link text

                int[] positions = findLinks(cell.getValue(), links);
                if (positions != null) {
                    writeTextWithLinks(out, (String) cell.getValue(), links, positions);
                } else {
                    for (LinkedValue link : links) {
                        out.writeStartElement(TEXT, "p");
                        writeLink(out, link);
                        out.writeEndElement();
                    }
                }
            }
        }
        OfficeAnnotation annotation = cell.getAnnotation();
        if (annotation != null) {
            out.writeStartElement(OFFICE, "annotation");
            if (annotation.getLastModified() != null) {
                out.writeStartElement(METADATA,  "date");
                out.writeCharacters(annotation.getLastModified().format(Dates.ISO_LOCAL_DATE_TIME_WITH_SECONDS));
                out.writeEndElement();
            }
            if (annotation.getMsg() != null) {
                String[] lines = XmlText.clean(annotation.getMsg()).split("\n", -1);
                for (String line : lines) {
                    out.writeStartElement(TEXT, "p");
                    writeText(out, line);
                    out.writeEndElement();
                }
            }
            out.writeEndElement();
        }
    }

    /** Where the text of each link is in the value, in order; null if the value does not contain them all. */
    private static int[] findLinks(Object value, List<LinkedValue> links) {
        if (!(value instanceof String)) return null;
        int[] positions = new int[links.size()];
        int end = 0;
        for (int i = 0; i < positions.length; i++) {
            String text = links.get(i).getText();
            positions[i] = text == null ? -1 : ((String) value).indexOf(text, end);
            if (positions[i] < 0) return null;
            end = positions[i] + text.length();
        }
        return positions;
    }

    private static void writeTextWithLinks(XMLStreamWriter out, String text, List<LinkedValue> links, int[] positions)
            throws XMLStreamException {
        out.writeStartElement(TEXT, "p");
        int written = 0;
        for (int i = 0; i < positions.length; i++) {
            LinkedValue link = links.get(i);
            writeText(out, XmlText.clean(text.substring(written, positions[i])));
            writeLink(out, link);
            written = positions[i] + link.getText().length();
        }
        writeText(out, XmlText.clean(text.substring(written)));
        out.writeEndElement();
    }

    private static void writeLink(XMLStreamWriter out, LinkedValue link) throws XMLStreamException {
        out.writeStartElement(TEXT, "a");
        out.writeAttribute(XLINK, "href", link.getHref());
        out.writeAttribute(XLINK, "type", "simple");
        writeText(out, XmlText.clean(link.getText()));
        out.writeEndElement();
    }

    private void writeRowHeight(XMLStreamWriter out, Row row) throws XMLStreamException {
        Double height = row.row_style.getHeight();
        if (height != null) {
            String name = styleWriter.getRowStyleName(height);
            if (name != null)
                out.writeAttribute(TABLE, "style-name", name);
        }
    }

    private Map<Long, List<SheetImage>> buildAnchoredImageMap(Sheet sheet) {
        Map<Long, List<SheetImage>> map = new HashMap<>();
        List<SheetImage> images = sheet.getImages();
        if (images == null) {
            return map;
        }
        for (SheetImage image : images) {
            if (image == null) continue;
            Integer row = image.getAnchorRow();
            Integer column = image.getAnchorColumn();
            if (row == null || column == null) {
                continue;
            }
            long key = anchorKey(row, column);
            List<SheetImage> list = map.computeIfAbsent(key, k -> new ArrayList<>());
            list.add(image);
        }
        return map;
    }

    private void writeCellImages(XMLStreamWriter out, Map<Long, List<SheetImage>> anchoredImages,
                                 int rowIndex, int columnIndex) throws XMLStreamException {
        if (anchoredImages == null || anchoredImages.isEmpty()) {
            return;
        }
        List<SheetImage> images = anchoredImages.get(anchorKey(rowIndex, columnIndex));
        if (images == null || images.isEmpty()) {
            return;
        }
        for (SheetImage image : images) {
            if (image == null) continue;
            String path = image.getPath();
            if (path == null) continue;
            out.writeStartElement(DRAW, "frame");
            if (image.getName() != null) {
                out.writeAttribute(DRAW, "name", image.getName());
            }
            out.writeAttribute(SVG, "width", normalizeSize(image.getWidth(), "5cm"));
            out.writeAttribute(SVG, "height", normalizeSize(image.getHeight(), "5cm"));
            out.writeAttribute(SVG, "x", normalizeSize(image.getX(), "0cm"));
            out.writeAttribute(SVG, "y", normalizeSize(image.getY(), "0cm"));

            out.writeStartElement(DRAW, "image");
            out.writeAttribute(XLINK, "href", path);
            out.writeAttribute(XLINK, "type", "simple");
            out.writeAttribute(XLINK, "show", "embed");
            out.writeAttribute(XLINK, "actuate", "onLoad");
            if (image.getMimeType() != null) {
                out.writeAttribute(DRAW, "mime-type", image.getMimeType());
            }
            out.writeEndElement();

            out.writeEndElement();
        }
    }

    private long anchorKey(int row, int column) {
        return (((long) row) << 32) | (column & 0xffffffffL);
    }

    private boolean hasImagesInColumnSpan(Map<Long, List<SheetImage>> anchoredImages, int row,
                                          int columnStart, int columns) {
        if (anchoredImages == null || anchoredImages.isEmpty()) {
            return false;
        }
        for (int i = 0; i < columns; i++) {
            if (anchoredImages.containsKey(anchorKey(row, columnStart + i))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasImagesInRowSpan(Map<Long, List<SheetImage>> anchoredImages, int rowStart, int rows) {
        if (anchoredImages == null || anchoredImages.isEmpty()) {
            return false;
        }
        for (int i = 0; i < rows; i++) {
            int row = rowStart + i;
            for (Long key : anchoredImages.keySet()) {
                if ((key >> 32) == row) {
                    return true;
                }
            }
        }
        return false;
    }

    private List<SheetImage> filterUnanchoredImages(List<SheetImage> images) {
        if (images == null || images.isEmpty()) {
            return new ArrayList<>();
        }
        List<SheetImage> unanchored = new ArrayList<>();
        for (SheetImage image : images) {
            if (image == null) continue;
            if (image.getAnchorRow() == null || image.getAnchorColumn() == null) {
                unanchored.add(image);
            }
        }
        return unanchored;
    }
}
