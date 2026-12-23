package com.github.miachm.sods;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.testng.Assert.*;

/** Files whose sizes, currencies, protection or hidden rows were read wrongly. */
public class ReaderBugsTest {

    @DataProvider
    public Object[][] inchInEveryUnit() {
        return new Object[][]{{"1in"}, {"2.54cm"}, {"25.4mm"}, {"72pt"}, {"6pc"}, {"96px"}};
    }

    @Test(dataProvider = "inchInEveryUnit")
    public void sizesAreConvertedToMillimetres(String size) throws IOException {
        Sheet sheet = load("<style:style style:name=\"co\" style:family=\"table-column\">"
                + "<style:table-column-properties style:column-width=\"" + size + "\"/></style:style>"
                + "<style:style style:name=\"ro\" style:family=\"table-row\">"
                + "<style:table-row-properties style:row-height=\"" + size + "\"/></style:style>",
                "", "<table:table-column table:style-name=\"co\"/>"
                + "<table:table-row table:style-name=\"ro\"><table:table-cell/></table:table-row>");

        assertEquals(sheet.getColumnWidth(0), 25.4, 0.001);
        assertEquals(sheet.getRowHeight(0), 25.4, 0.001);
    }

    @Test
    public void unknownCurrencyCodesAreKept() throws IOException {
        Sheet sheet = load("", "", "<table:table-row>" + currency("BTC") + currency("DOGE")
                + currency("EUR") + currency("") + "</table:table-row>");

        for (Sheet s : new Sheet[]{sheet, roundTrip(sheet)}) {
            String[] codes = {"BTC", "DOGE", "EUR", null};
            for (int i = 0; i < codes.length; i++) {
                OfficeCurrency value = (OfficeCurrency) s.getRange(0, i).getValue();
                assertEquals(value.getCurrencyCode(), codes[i]);
                assertEquals(value.getValue(), 1.5);
            }
            OfficeCurrency btc = (OfficeCurrency) s.getRange(0, 0).getValue();
            assertNull(btc.getCurrency());
            assertEquals(btc.toString(), "1.5 BTC");
        }
    }

    @Test
    public void protectionWithoutPasswordIsKept() throws Exception {
        Sheet sheet = load("", " table:protected=\"true\"", "<table:table-row><table:table-cell/></table:table-row>");

        assertTrue(sheet.isProtected());
        assertTrue(((Sheet) sheet.clone()).isProtected());
        Sheet reloaded = roundTrip(sheet);
        assertTrue(reloaded.isProtected());
        assertNull(reloaded.getHashedPassword());

        reloaded.setPassword(null);
        assertFalse(roundTrip(reloaded).isProtected());
    }

    @Test
    public void protectedFalseIsNotProtected() throws IOException {
        Sheet sheet = load("", " table:protected=\"false\" table:protection-key=\"abc\"",
                "<table:table-row><table:table-cell/></table:table-row>");

        assertFalse(sheet.isProtected());
    }

    @Test
    public void filteredRowsAreHidden() throws IOException {
        String cell = "<table:table-cell office:value-type=\"float\" office:value=\"1\"/>";
        Sheet sheet = load("", "", "<table:table-row>" + cell + "</table:table-row>"
                + "<table:table-row table:visibility=\"filter\" table:number-rows-repeated=\"2\">" + cell
                + "</table:table-row><table:table-row table:visibility=\"visible\">" + cell + "</table:table-row>");

        for (Sheet s : new Sheet[]{sheet, roundTrip(sheet)}) {
            assertFalse(s.rowIsHidden(0));
            assertTrue(s.rowIsHidden(1));
            assertTrue(s.rowIsHidden(2));
            assertFalse(s.rowIsHidden(3));
        }
    }

    private static String currency(String code) {
        return "<table:table-cell office:value-type=\"currency\" office:currency=\"" + code + "\" office:value=\"1.5\"/>";
    }

    private static Sheet roundTrip(Sheet sheet) throws IOException {
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        return new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0);
    }

    private static Sheet load(String styles, String tableAttributes, String table) throws IOException {
        String content = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><office:document-content"
                + " xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\""
                + " xmlns:style=\"urn:oasis:names:tc:opendocument:xmlns:style:1.0\""
                + " xmlns:table=\"urn:oasis:names:tc:opendocument:xmlns:table:1.0\">"
                + "<office:automatic-styles>" + styles + "</office:automatic-styles>"
                + "<office:body><office:spreadsheet><table:table table:name=\"A\"" + tableAttributes + ">" + table
                + "</table:table></office:spreadsheet></office:body></office:document-content>";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            addEntry(zip, "mimetype", "application/vnd.oasis.opendocument.spreadsheet");
            addEntry(zip, "content.xml", content);
            addEntry(zip, "META-INF/manifest.xml",
                    "<manifest:manifest xmlns:manifest=\"urn:oasis:names:tc:opendocument:xmlns:manifest:1.0\"/>");
        }
        return new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0);
    }

    private static void addEntry(ZipOutputStream zip, String name, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
