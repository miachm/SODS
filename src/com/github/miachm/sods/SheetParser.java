package com.github.miachm.sods;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;

class SheetParser {
    private static final int BUGGED_COUNT = 10 * 1000;
    private static final int MAX_COLUMNS = 16384; // Excel's and LibreOffice's column limit
    private static final int MAX_ROWS = 1048576; // and their row limit
    private static final int MAX_ADDED_MERGE_CELLS = MAX_ROWS; // enough for one full column
    /** SODS's own limit on the characters text:c adds in one document. */
    private static final long MAX_REPEATED_CHARACTERS = 50 * 1000 * 1000;
    // start of the last run longer than BUGGED_COUNT; -1 if none
    private int lastLongRunStart;
    private int lastContentRow;
    private final Sheet sheet;
    private final StylesParser stylesParser;
    private final SpreadSheet spread;
    private final OdsOptionParameters options;
    private final ChartObjectRegistry chartObjectRegistry;
    private final ImageObjectRegistry imageObjectRegistry;
    private final NavigableMap<Integer, Style> columnDefaultStyles = new TreeMap<>();
    private final Map<Integer, Style> rowDefaultStyles = new HashMap<>();
    private final Set<Pair<Vector, Vector>> groupCells = new LinkedHashSet<>();
    private final long[] repeatedCharacters; // shared by the sheets of one document

    public SheetParser(Sheet sheet, StylesParser stylesParser, SpreadSheet spread, OdsOptionParameters options,
                       ChartObjectRegistry chartObjectRegistry, ImageObjectRegistry imageObjectRegistry,
                       long[] repeatedCharacters) {
        this.repeatedCharacters = repeatedCharacters;
        this.sheet = sheet;
        this.stylesParser = stylesParser;
        this.spread = spread;
        this.options = options;
        this.chartObjectRegistry = chartObjectRegistry;
        this.imageObjectRegistry = imageObjectRegistry;
    }

    public void parseSheet(XmlReaderInstance reader) {
        logger().info("Parsing sheet: '" + sheet.getName() + "'");
        String tableStyleName = reader.getAttribValue("table:style-name");
        if (tableStyleName != null) setTableStyles(tableStyleName);

        if ("true".equals(reader.getAttribValue("table:protected"))) {
            String algorithm = reader.getAttribValue("table:protection-key-digest-algorithm");
            if (algorithm == null) algorithm = "http://www.w3.org/2000/09/xmldsig#sha1";
            String protectedKey = reader.getAttribValue("table:protection-key");
            sheet.setRawPassword(protectedKey, algorithm);
        }

        String tabColorStr = reader.getAttribValue("table:tab-color");
        if (tabColorStr != null && !tabColorStr.isEmpty()) {
            try {
                sheet.setTabColor(new Color(tabColorStr));
            } catch (Exception e) {
                logger().warning("Invalid tab color value: " + tabColorStr);
            }
        }

        int rowCount = 0;
        lastLongRunStart = -1;
        lastContentRow = -1;
        groupCells.clear();

        while (reader.hasNext()) {
            XmlReaderInstance instance = reader.nextElement("table:table-column", "table:table-row", "draw:frame");
            if (instance == null) break;

            String styleName = instance.getAttribValue("table:default-cell-style-name");
            Style style = styleName != null ? stylesParser.getCellStyle(styleName) : null;

            if (instance.getTag().equals("table:table-column")) {
                parseColumnProperties(instance, style);
            } else if (instance.getTag().equals("draw:frame")) {
                parseDrawFrame(instance, null, null);
            } else if (instance.getTag().equals("table:table-row")) {
                if (style != null) rowDefaultStyles.put(rowCount, style);

                int numRows = count(instance.getAttribValue("table:number-rows-repeated"));
                if ((long) sheet.getMaxRows() + numRows > Integer.MAX_VALUE)
                    throw new NotAnOdsException("Too many rows in sheet " + sheet.getName());
                int start = sheet.getMaxRows();
                boolean longRun = numRows > BUGGED_COUNT;
                if (longRun) lastLongRunStart = start;
                // read the cells once, then repeat the row: it stays one row object
                sheet.appendRows(1);
                processCells(instance, numRows > 1, longRun);
                if (numRows > 1) {
                    sheet.repeatLastRow(numRows - 1);
                    if (lastContentRow >= start) lastContentRow = Math.max(lastContentRow, start + numRows - 1);
                }

                String visibility = instance.getAttribValue("table:visibility");
                boolean hidden = isHidden(visibility);
                if (hidden) sheet.hideRows(sheet.getMaxRows() - numRows, numRows);
                if (!longRun && (hidden || (style != null && !style.isDefault())))
                    lastContentRow = sheet.getMaxRows() - 1;

                String rowStyleName = instance.getAttribValue("table:style-name");
                if (rowStyleName != null) {
                    RowStyle rowStyle = stylesParser.getRowStyle(rowStyleName);
                    if (rowStyle != null) sheet.setRowHeights(start, numRows, rowStyle.getHeight());
                }

                rowCount += numRows;
            }
        }

        // after a long empty run with no content following, the rows are filler (LibreOffice)
        if (lastLongRunStart > lastContentRow) {
            int keep = Math.max(lastContentRow + 1, 1); // an empty sheet keeps one row
            if (sheet.getMaxRows() > keep) {
                logger().fine("Dropping " + (sheet.getMaxRows() - keep) + " empty filler rows");
                sheet.deleteRows(keep, sheet.getMaxRows() - keep);
            }
        }

        mergeCells();
    }

    /**
     * Merges the cells. If a merge goes past the last row or column, the sheet grows, as in LibreOffice.
     * Such a merge is ignored if it goes past the sheet limits, or if these merges cover too many cells.
     */
    private void mergeCells() {
        int rows = sheet.getMaxRows();
        int columns = sheet.getMaxColumns();
        long cells = 0; // merging needs memory for every cell
        List<Pair<Vector, Vector>> merges = new ArrayList<>();
        for (Pair<Vector, Vector> merge : groupCells) {
            Vector length = merge.second;
            long endRow = (long) merge.first.getX() + length.getX();
            long endColumn = (long) merge.first.getY() + length.getY();
            if (endRow > sheet.getMaxRows() || endColumn > sheet.getMaxColumns()) {
                long total = cells + (long) length.getX() * length.getY();
                if (endRow > MAX_ROWS || endColumn > MAX_COLUMNS || total > MAX_ADDED_MERGE_CELLS) {
                    logger().warning("Ignoring a merge that goes too far past the last row or column");
                    continue;
                }
                cells = total;
                rows = Math.max(rows, (int) endRow);
                columns = Math.max(columns, (int) endColumn);
            }
            merges.add(merge);
        }
        sheet.appendRows(rows - sheet.getMaxRows());
        sheet.appendColumns(columns - sheet.getMaxColumns());
        // from right to left in each row, so that splitting the row does not move the cells still to merge
        merges.sort(Comparator.<Pair<Vector, Vector>>comparingInt(merge -> merge.first.getX())
                .thenComparingInt(merge -> -merge.first.getY()));
        for (Pair<Vector, Vector> merge : merges) {
            sheet.getRange(merge.first.getX(), merge.first.getY(), merge.second.getX(), merge.second.getY()).merge();
        }
    }

    /** True for rows and columns hidden by the user (collapse) or by a filter (filter). */
    private static boolean isHidden(String visibility) {
        return "collapse".equals(visibility) || "filter".equals(visibility);
    }

    private void setTableStyles(String tableStyleName) {
        TableStyle style = stylesParser.getTableStyle(tableStyleName);
        if (style == null) return;
        if (style.isHidden()) sheet.hideSheet();
        if (style.getTabColor() != null) sheet.setTabColor(style.getTabColor());
    }

    private void parseColumnProperties(XmlReaderInstance instance, Style style) {
        boolean areHidden = isHidden(instance.getAttribValue("table:visibility"));
        int numColumns = 1;
        String columnsRepeated = instance.getAttribValue("table:number-columns-repeated");
        if (columnsRepeated != null) {
            numColumns = count(columnsRepeated);
            if (numColumns > BUGGED_COUNT) {
                // cells, not column definitions, decide how many columns there are
                logger().fine("Skipping column group with repeated count " + numColumns);
                return;
            }
        }

        int index = sheet.getMaxColumns();
        sheet.appendColumns(numColumns);

        if (style != null && !style.isDefault()) {
            for (int j = index; j < index + numColumns; j++) {
                sheet.setDefaultColumnCellStyle(j, style);
                columnDefaultStyles.put(j, style);
            }
        }

        if (areHidden) sheet.hideColumns(index, numColumns);

        String columnStyleName = instance.getAttribValue("table:style-name");
        if (columnStyleName != null) {
            ColumnStyle columnStyle = stylesParser.getColumnStyle(columnStyleName);
            if (columnStyle != null) sheet.setColumnWidths(sheet.getMaxColumns() - numColumns, numColumns, columnStyle.getWidth());
        }
    }

    private void parseDrawFrame(XmlReaderInstance frameInstance, Integer anchorRow, Integer anchorColumn) {
        if (frameInstance == null || spread == null) return;
        if (anchorRow != null) lastContentRow = Math.max(lastContentRow, anchorRow);
        ChartObjectRegistry.ChartFrame frame = buildChartFrame(frameInstance);
        String frameName = frameInstance.getAttribValue("draw:name");
        while (frameInstance.hasNext()) {
            XmlReaderInstance child = frameInstance.nextElement("draw:object", "draw:object-ole", "draw:image");
            if (child == null) break;
            if ("draw:image".equals(child.getTag())) {
                if (options != null && !options.isLoadImages()) {
                    logger().warning("Skipping image (load images disabled).");
                    continue;
                }
                String href = child.getAttribValue("xlink:href");
                String mimeType = child.getAttribValue("draw:mime-type");
                String imagePath = normalizeObjectPath(href);
                if (imagePath == null) {
                    options.getLogger().warning("ImagePath is null. Checking if the image is inline");
                    if (hasInlineBinaryData(child)) {
                        options.getLogger().warning("Skipping inline image with office:binary-data (unsupported).");
                    } else {
                        options.getLogger().warning("Skipping image with empty or invalid href.");
                    }
                    continue;
                }
                if (imagePath != null) {
                    if (anchorRow != null && anchorColumn != null) {
                        sheet.getCell(anchorRow, anchorColumn);
                    }
                    SheetImage image = new SheetImage(imagePath, mimeType, null);
                    image.setName(frameName);
                    if (frame != null) {
                        image.setX(frame.x);
                        image.setY(frame.y);
                        image.setWidth(frame.width);
                        image.setHeight(frame.height);
                    }
                    image.setAnchorRow(anchorRow);
                    image.setAnchorColumn(anchorColumn);
                    if (imageObjectRegistry != null) {
                        imageObjectRegistry.registerImagePath(imagePath, image);
                    }
                    sheet.addImage(image);
                }
            } else {
                if (options != null && !options.isLoadGraphs()) {
                    logger().info("Skipping chart object (load graphs disabled).");
                    continue;
                }
                String href = child.getAttribValue("xlink:href");
                if (href != null) {
                    String objectPath = normalizeObjectPath(href);
                    if (objectPath != null) {
                        chartObjectRegistry.registerChartObject(objectPath, sheet, frame);
                    } else {
                        logger().warning("Skipping chart object with empty or invalid href.");
                    }
                }
            }
        }
    }

    private ChartObjectRegistry.ChartFrame buildChartFrame(XmlReaderInstance frameInstance) {
        if (frameInstance == null) return null;
        String x = frameInstance.getAttribValue("svg:x");
        String y = frameInstance.getAttribValue("svg:y");
        String width = frameInstance.getAttribValue("svg:width");
        String height = frameInstance.getAttribValue("svg:height");
        if (isBlank(x) && isBlank(y) && isBlank(width) && isBlank(height)) {
            return null;
        }
        return new ChartObjectRegistry.ChartFrame(x, y, width, height);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String normalizeObjectPath(String href) {
        if (href == null) return null;
        String trimmed = href.trim();
        if (trimmed.isEmpty()) return null;
        if (trimmed.startsWith("./")) {
            trimmed = trimmed.substring(2);
        }
        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean hasInlineBinaryData(XmlReaderInstance imageInstance) {
        if (imageInstance == null) return false;
        while (imageInstance.hasNext()) {
            XmlReaderInstance binary = imageInstance.nextElement("office:binary-data");
            if (binary == null) break;
            return true;
        }
        return false;
    }

    /** Reads the last row's cells; merges are skipped if repeated, a style alone is not content in a long run. */
    private void processCells(XmlReaderInstance reader, boolean repeated, boolean longRun) {
        int column = 0;
        while (reader.hasNext()) {
            int numberColumnsRepeated = 1;
            Object lastCellValue = null;
            Style lastStyle = null;

            XmlReaderInstance instance = reader.nextElement("table:table-cell", "table:covered-table-cell");
            if (instance == null) break;

            if (instance.getTag().equals("table:covered-table-cell")) {
                String numColumnsRepeated = instance.getAttribValue("table:number-columns-repeated");
                column = advance(column, count(numColumnsRepeated));
                continue;
            }

            int rows = 1, columns = 1;
            String rowsSpanned = instance.getAttribValue("table:number-rows-spanned");
            if (rowsSpanned != null) rows = count(rowsSpanned);
            String columnsSpanned = instance.getAttribValue("table:number-columns-spanned");
            if (columnsSpanned != null) columns = count(columnsSpanned);

            if (!repeated && (rows != 1 || columns != 1)) {
                Pair<Vector, Vector> pair = new Pair<>();
                pair.first = new Vector(sheet.getMaxRows() - 1, column);
                pair.second = new Vector(rows, columns);
                groupCells.add(pair);
            }

            int positionX = sheet.getMaxRows() - 1;
            int positionY = column;

            OfficeValueType valueType = OfficeValueType.ofReader(instance);
            Object value = valueType.read(instance);

            String raw = instance.getAttribValue("table:number-columns-repeated");
            if (raw != null) numberColumnsRepeated = count(raw);
            // filler (untyped cells in long runs) and cells past MAX_COLUMNS: keep only images and notes
            if ((longRun || numberColumnsRepeated > BUGGED_COUNT) && (instance.getAttribValue("office:value-type") == null
                    && instance.getAttribValue("table:formula") == null || (long) positionY + numberColumnsRepeated > MAX_COLUMNS)) {
                readFillerCell(instance, positionX, positionY);
                column = advance(column, numberColumnsRepeated);
                continue;
            }

            if (positionY + numberColumnsRepeated > sheet.getMaxColumns()) {
                sheet.appendColumns(positionY + numberColumnsRepeated - sheet.getMaxColumns());
            }

            String formula = instance.getAttribValue("table:formula");
            if (formula != null) {
                sheet.setRangeFormulaUniform(positionX, 1, positionY, numberColumnsRepeated, formula);
            }
            sheet.setRangeValueUniform(positionX, 1, positionY, numberColumnsRepeated, value);

            // before the style: setting a text removes the ISO date format
            Range range = sheet.getRange(positionX, positionY, 1, numberColumnsRepeated);
            readCellContent(instance, range, positionX, positionY);

            // ODF 1.3 part 3, 19.619: a cell's own style, else the row's default, else its column's
            Style style = stylesParser.getCellStyle(instance.getAttribValue("table:style-name"));
            if (style == null) style = rowDefaultStyles.get(sheet.getMaxRows() - 1);
            if (style != null && !style.isDefault()) {
                sheet.setRangeStyleUniform(positionX, 1, positionY, numberColumnsRepeated, style);
            }
            if (style == null) {
                // each cell of the run takes its own column's default style
                for (Map.Entry<Integer, Style> entry
                        : columnDefaultStyles.subMap(positionY, positionY + numberColumnsRepeated).entrySet()) {
                    sheet.setRangeStyleUniform(positionX, 1, entry.getKey(), 1, entry.getValue());
                }
            }

            if (value != null || formula != null || rows != 1 || columns != 1 || range.getValue() != null
                    || range.getAnnotation() != null || (!longRun && instance.getAttribValue("table:style-name") != null)) {
                boolean tooManyRows = (long) positionX + rows > MAX_ROWS; // then the merge is ignored
                lastContentRow = Math.max(lastContentRow, tooManyRows ? positionX : positionX + rows - 1);
            }
            column = advance(column, numberColumnsRepeated);
        }
    }

    private static int advance(int column, int repeated) {
        long next = (long) column + repeated;
        if (next > Integer.MAX_VALUE)
            throw new NotAnOdsException("Too many columns in a row: " + next);
        return (int) next;
    }

    private void readCellContent(XmlReaderInstance cellReader, Range range, int row, int column) {
        StringBuilder s = new StringBuilder();
        List<LinkedValue> links = new ArrayList<>();
        boolean firstTextElement = true;

        XmlReaderInstance textElement;
        while ((textElement = cellReader.nextElement("text:p", "text:h", "office:annotation", "draw:frame")) != null) {
            if (textElement.getTag().equals("office:annotation")) {
                range.setAnnotation(getOfficeAnnotation(textElement));
                continue;
            }
            if (textElement.getTag().equals("draw:frame")) {
                parseDrawFrame(textElement, row, column);
                continue;
            }

            if (firstTextElement) firstTextElement = false;
            else s.append("\n");

            readCellText(textElement, s, links);
        }

        Object value = range.getValue();
        if (s.length() > 0 && (value == null || value instanceof String)) {
            range.setValue(s.toString());
            // a number keeps its type instead: a linked value is always text
            if (!links.isEmpty()) range.setLinkedValues(links);
        }
    }

    private void readCellText(XmlReaderInstance element, StringBuilder s, List<LinkedValue> links) {
        XmlReaderInstance spanElement;
        while ((spanElement = element.nextElement("text:s", "text:tab", "text:line-break", "text:a",
                XmlReaderInstance.CHARACTERS)) != null) {
            if (spanElement.getTag().equals("text:a")) {
                int start = s.length();
                readCellText(spanElement, s, links);
                String href = spanElement.getAttribValue("xlink:href");
                if (href != null) links.add(LinkedValue.ofHref(s.substring(start), href));
                continue;
            }
            if (spanElement.getTag().equals("text:s")) {
                int num = tryParseTextCAttribute(spanElement);
                while (num-- > 0) s.append(" ");
            } else if (spanElement.getTag().equals("text:tab")) {
                s.append("\t"); // text:c is for text:s only
            } else if (spanElement.getTag().equals("text:line-break")) {
                s.append("\n");
            }

            String spanContent = spanElement.getContent();
            if (spanContent != null) s.append(spanContent);
        }
    }

    private OfficeAnnotation getOfficeAnnotation(XmlReaderInstance reader) {
        OfficeAnnotationBuilder annotation = new OfficeAnnotationBuilder();
        StringBuilder msg = new StringBuilder();
        boolean firstParagraph = true;

        while (reader.hasNext()) {
            XmlReaderInstance instance = reader.nextElement("dc:date", "text:p", "text:h");
            if (instance == null) break;

            if (instance.getTag().equals("dc:date")) {
                instance = instance.nextElement(XmlReaderInstance.CHARACTERS);
                if (instance != null) {
                    String content = instance.getContent();
                    try {
                        if (content != null) annotation.setLastModified(LocalDateTime.parse(content));
                    } catch (DateTimeParseException e) {
                        logger().warning("Invalid date in office annotation.");
                    }
                }
            } else {
                if (!firstParagraph) {
                    msg.append("\n"); // an empty paragraph is still a line
                }
                firstParagraph = false;
                readParagraph(instance, msg);
            }
        }

        annotation.setMsg(msg.toString());
        return annotation.build();
    }

    /** Appends the text of a text:p or text:h, with text:s, text:tab and text:line-break as their characters. */
    private void readParagraph(XmlReaderInstance paragraph, StringBuilder out) {
        XmlReaderInstance part;
        while ((part = paragraph.nextElement("text:s", "text:tab", "text:line-break", XmlReaderInstance.CHARACTERS)) != null) {
            if (part.getTag().equals("text:s")) {
                int num = tryParseTextCAttribute(part);
                while (num-- > 0) {
                    out.append(" ");
                }
            } else if (part.getTag().equals("text:tab")) {
                out.append("\t"); // text:c is for text:s only
            } else if (part.getTag().equals("text:line-break")) {
                out.append("\n");
            }
            String content = part.getContent();
            if (content != null) {
                out.append(content);
            }
        }
    }

    /** Keeps a filler cell's images, charts and notes; widens the sheet only to that cell. */
    private void readFillerCell(XmlReaderInstance cell, int row, int column) {
        XmlReaderInstance child;
        while ((child = cell.nextElement("draw:frame", "office:annotation")) != null) {
            if (column >= sheet.getMaxColumns()) sheet.appendColumns(column + 1 - sheet.getMaxColumns());
            if (child.getTag().equals("draw:frame")) {
                parseDrawFrame(child, row, column);
            } else {
                sheet.getRange(row, column).setAnnotation(getOfficeAnnotation(child));
                lastContentRow = Math.max(lastContentRow, row);
            }
        }
    }

    /** A repeat or span count: 1 if missing or malformed; beyond the int range is rejected. */
    private static int count(String raw) {
        if (raw == null) return 1;
        long n;
        try {
            n = Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return 1;
        }
        if (n > Integer.MAX_VALUE) throw new NotAnOdsException("Repeat count too large: " + raw);
        return n < 1 ? 1 : (int) n;
    }

    /** The spaces of a text:s: one if text:c is missing (ODF 1.3 part 3, 19.768) or invalid (3.17); 0 is valid. */
    private int tryParseTextCAttribute(XmlReaderInstance spanElement) {
        long num = 1;
        String attrib = spanElement.getAttribValue("text:c");
        if (attrib != null && !attrib.isEmpty()) {
            try {
                num = Long.parseLong(attrib.trim());
            } catch (NumberFormatException e) {
                num = -1;
            }
            if (num < 0) {
                logger().warning("Invalid number of characters: " + attrib);
                num = 1;
            }
        }
        if (num > MAX_REPEATED_CHARACTERS - repeatedCharacters[0]) {
            throw new NotAnOdsException("Too many repeated characters (text:c): more than "
                    + MAX_REPEATED_CHARACTERS);
        }
        repeatedCharacters[0] += num;
        return (int) num;
    }

    private java.util.logging.Logger logger() {
        return options == null ? java.util.logging.Logger.getLogger("ODS_Reader") : options.getLogger();
    }
}
