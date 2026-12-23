package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.testng.AssertJUnit.*;

public class BordersAndWrapReadTest {

    private static final String THIN = "0.06pt solid #000000";
    private static final String RED = "2pt dashed #ff0000";

    private static Style roundTrip(Style style) throws IOException {
        Sheet sheet = new Sheet("A", 2, 2);
        sheet.getRange(0, 0).setStyle(style);
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        return new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0).getRange(0, 0).getStyle();
    }

    /** Loads a one-cell document whose cell style has these table-cell-properties attributes. */
    private static Style load(String cellProperties) throws IOException {
        String content = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<office:document-content"
                + " xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\""
                + " xmlns:style=\"urn:oasis:names:tc:opendocument:xmlns:style:1.0\""
                + " xmlns:table=\"urn:oasis:names:tc:opendocument:xmlns:table:1.0\""
                + " xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\""
                + " xmlns:fo=\"urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0\""
                + " office:version=\"1.2\"><office:automatic-styles>"
                + "<style:style style:name=\"ce1\" style:family=\"table-cell\">"
                + "<style:table-cell-properties " + cellProperties + "/></style:style>"
                + "</office:automatic-styles><office:body><office:spreadsheet><table:table table:name=\"A\">"
                + "<table:table-column/><table:table-row>"
                + "<table:table-cell table:style-name=\"ce1\" office:value-type=\"string\"><text:p>x</text:p></table:table-cell>"
                + "</table:table-row></table:table></office:spreadsheet></office:body></office:document-content>";
        String manifest = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<manifest:manifest xmlns:manifest=\"urn:oasis:names:tc:opendocument:xmlns:manifest:1.0\"/>";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            addEntry(zip, "mimetype", "application/vnd.oasis.opendocument.spreadsheet");
            addEntry(zip, "content.xml", content);
            addEntry(zip, "META-INF/manifest.xml", manifest);
        }
        return new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0).getRange(0, 0).getStyle();
    }

    private static void addEntry(ZipOutputStream zip, String name, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    @Test
    public void testRoundTripAllBorders() throws IOException {
        Style style = new Style();
        style.setBorders(new Borders(true, THIN));
        assertEquals(style, roundTrip(style));
    }

    @Test
    public void testRoundTripDefaultProperties() throws IOException {
        Style style = new Style();
        style.setBorders(new Borders(true));
        assertEquals(style.getBorders().getCssStyles(), roundTrip(style).getBorders().getCssStyles());
    }

    @Test
    public void testRoundTripEachSide() throws IOException {
        Style style = new Style();
        style.setBorders(new Borders(true, THIN, true, RED, true, "1pt dotted #00ff00", true, "3pt double #0000ff"));
        assertEquals(style, roundTrip(style));
    }

    @Test
    public void testRoundTripSomeSides() throws IOException {
        Style style = new Style();
        style.setBorders(new Borders(true, THIN, false, null, false, null, true, RED));
        assertEquals(style, roundTrip(style));
    }

    @Test
    public void testRoundTripSideOverridesAllBorders() throws IOException {
        Borders borders = new Borders(true, THIN);
        borders.setBorderTop(true);
        borders.setBorderTopProperties(RED);
        Style style = new Style();
        style.setBorders(borders);
        assertEquals(style, roundTrip(style));
    }

    @Test
    public void testRoundTripWrap() throws IOException {
        Style style = new Style();
        style.setWrap(true);
        Style loaded = roundTrip(style);
        assertTrue(loaded.isWrap());
        assertNull(loaded.getBorders());
    }

    @Test
    public void testNoWrap() throws IOException {
        assertFalse(load("fo:wrap-option=\"no-wrap\"").isWrap());
    }

    @Test
    public void testNoBorder() throws IOException {
        assertTrue(load("fo:border=\"none\"").isDefault());
        assertTrue(load("fo:border=\"0.06pt hidden #000000\"").isDefault());
        assertTrue(load("fo:border-top=\"none\" fo:border-bottom=\"none\"").isDefault());
    }

    @Test
    public void testNoneOnSomeSides() throws IOException {
        Borders borders = load("fo:border-top=\"none\" fo:border-bottom=\"" + THIN + "\"").getBorders();
        assertEquals(new Borders(false, null, true, THIN, false, null, false, null), borders);
    }

    @Test
    public void testSideTurnsOffGlobalBorder() throws IOException {
        Borders borders = load("fo:border=\"" + THIN + "\" fo:border-top=\"none\" fo:border-left=\"" + RED + "\"").getBorders();
        assertEquals(new Borders(false, null, true, THIN, true, RED, true, THIN), borders);
    }

    @Test
    public void testSideTurnsOnBorderWithGlobalNone() throws IOException {
        Borders borders = load("fo:border=\"none\" fo:border-right=\"" + RED + "\"").getBorders();
        assertEquals(new Borders(false, null, false, null, false, null, true, RED), borders);
    }

    @Test
    public void testLoadLibreOfficeFile() throws IOException {
        SpreadSheet spread = new SpreadSheet(new File("resources/floatingpoint.ods"));
        boolean dotted = false;
        boolean wrapped = false;
        for (Sheet sheet : spread.getSheets()) {
            for (Style[] row : sheet.getDataRange().getStyles()) {
                for (Style style : row) {
                    wrapped |= style.isWrap();
                    dotted |= style.hasBorders() && "0.99pt dotted #000000".equals(style.getBorders().getBorderProperties());
                }
            }
        }
        assertTrue(dotted);
        assertTrue(wrapped);
    }
}
