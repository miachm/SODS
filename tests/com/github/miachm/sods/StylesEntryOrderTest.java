package com.github.miachm.sods;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/** The order of the entries in the zip must not change which styles the cells get. */
public class StylesEntryOrderTest {
    private static final String NAMESPACES =
            " xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\""
            + " xmlns:table=\"urn:oasis:names:tc:opendocument:xmlns:table:1.0\""
            + " xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\""
            + " xmlns:style=\"urn:oasis:names:tc:opendocument:xmlns:style:1.0\""
            + " xmlns:fo=\"urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0\"";

    // "Heading" is a named style: it is defined here and only referenced from content.xml
    private static final String STYLES = "<office:document-styles" + NAMESPACES + "><office:styles>"
            + "<style:style style:name=\"Heading\" style:family=\"table-cell\">"
            + "<style:text-properties fo:font-weight=\"bold\"/></style:style>"
            + "</office:styles></office:document-styles>";

    private static final String CONTENT = "<office:document-content" + NAMESPACES + "><office:automatic-styles>"
            + "<style:style style:name=\"ce1\" style:family=\"table-cell\">"
            + "<style:text-properties fo:font-style=\"italic\"/>"
            + "<style:map style:condition=\"value()&gt;1\" style:apply-style-name=\"Heading\"/></style:style>"
            + "</office:automatic-styles><office:body><office:spreadsheet><table:table table:name=\"A\">"
            + "<table:table-column table:number-columns-repeated=\"2\"/>"
            + "<table:table-column table:default-cell-style-name=\"Heading\"/>"
            + "<table:table-row>" + cell("Heading") + cell("ce1") + cell(null) + "</table:table-row>"
            + "</table:table></office:spreadsheet></office:body></office:document-content>";

    private static String cell(String style) {
        return "<table:table-cell" + (style == null ? "" : " table:style-name=\"" + style + "\"")
                + " office:value-type=\"string\"><text:p>x</text:p></table:table-cell>";
    }

    @DataProvider
    public Object[][] entryOrders() {
        return new Object[][] {
                {new String[] {"styles.xml", "content.xml"}},
                {new String[] {"content.xml", "styles.xml"}},
        };
    }

    @Test(dataProvider = "entryOrders")
    public void testNamedStyleOfCell(String[] order) throws IOException {
        Sheet sheet = load(order);
        assertTrue(sheet.getRange(0, 0).getStyle().isBold());
    }

    @Test(dataProvider = "entryOrders")
    public void testNamedStyleAsColumnDefault(String[] order) throws IOException {
        Sheet sheet = load(order);
        assertTrue(sheet.getRange(0, 2).getStyle().isBold());
    }

    @Test(dataProvider = "entryOrders")
    public void testNamedStyleInConditionalFormat(String[] order) throws IOException {
        Style style = load(order).getRange(0, 1).getStyle();
        assertTrue(style.isItalic());
        assertEquals(style.getConditions().size(), 1);
        assertTrue(style.getConditions().get(0).getStyleApplied().isBold());
    }

    private static Sheet load(String... order) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            addEntry(zip, "mimetype", "application/vnd.oasis.opendocument.spreadsheet");
            for (String name : order) {
                addEntry(zip, name, name.equals("styles.xml") ? STYLES : CONTENT);
            }
        }
        return new SpreadSheet(new ByteArrayInputStream(buffer.toByteArray())).getSheet(0);
    }

    private static void addEntry(ZipOutputStream zip, String name, String data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
