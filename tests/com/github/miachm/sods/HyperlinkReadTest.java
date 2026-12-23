package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.IOException;
import java.net.URI;
import java.util.List;

import static org.testng.Assert.*;

/** Links are read, and stay in their place in the text when the file is saved. */
public class HyperlinkReadTest {

    private static String link(String href, String text) {
        return "<text:a xlink:type=\"simple\" xlink:href=\"" + href + "\">" + text + "</text:a>";
    }

    private static Sheet load(String cellAttributes, String paragraphs) throws IOException {
        return OdsBuilder.load("", "", "<table:table-row><table:table-cell " + cellAttributes + ">" + paragraphs
                + "</table:table-cell></table:table-row>");
    }

    private static List<LinkedValue> links(Sheet sheet, int column) {
        return sheet.getRange(0, column).getLinkedValues()[0][0];
    }

    @Test
    public void linksAndTheTextAroundThemSurviveSaving() throws IOException {
        Sheet sheet = load("office:value-type=\"string\"", "<text:p>see  "
                + link("http://a.test/?x=1&amp;y=2", "the <text:span>first</text:span><text:s text:c=\"2\"/>one") + " or "
                + link("#Sheet2.A1", "that") + ".</text:p><text:p>" + link("mailto:x@y.test", "that") + "</text:p>");

        for (Sheet s : new Sheet[]{sheet, OdsBuilder.roundTrip(sheet)}) {
            assertEquals(s.getRange(0, 0).getValue(), "see  the first  one or that.\nthat");
            List<LinkedValue> links = links(s, 0);
            assertEquals(links.size(), 3);
            assertEquals(links.get(0).getText(), "the first  one");
            assertEquals(links.get(0).getHref(), "http://a.test/?x=1&y=2");
            assertEquals(links.get(1).getHref(), "#Sheet2.A1");
            assertEquals(links.get(2).getHref(), "mailto:x@y.test");
        }
    }

    @Test
    public void linksAreReadInRepeatedCells() throws IOException {
        Sheet sheet = load("office:value-type=\"string\" table:number-columns-repeated=\"2\"",
                "<text:p>" + link("http://a.test/", "a") + "</text:p>");

        assertEquals(links(sheet, 0), links(sheet, 1));
        assertEquals(links(sheet, 1).size(), 1);
    }

    @Test
    public void numbersWithALinkStayNumbers() throws IOException {
        Sheet sheet = load("office:value-type=\"float\" office:value=\"5\"",
                "<text:p>" + link("http://a.test/", "5") + "</text:p>");

        assertEquals(OdsBuilder.roundTrip(sheet).getRange(0, 0).getValue(), 5.0);
    }

    @Test
    public void aNewValueReplacesTheLinks() throws IOException {
        Sheet sheet = load("office:value-type=\"string\"", "<text:p>" + link("http://a.test/", "a") + "</text:p>");

        sheet.getRange(0, 0).setValue("a");
        assertEquals(links(sheet, 0).size(), 1); // the same text
        sheet.getRange(0, 0).setValue("b");
        assertTrue(links(sheet, 0).isEmpty());
        assertEquals(OdsBuilder.roundTrip(sheet).getRange(0, 0).getValue(), "b");
    }

    @Test
    public void linksAddedToACellAreReadBack() throws IOException {
        Sheet sheet = new Sheet("A", 1, 1);
        sheet.getRange(0, 0).addLinkedValue(new LinkedValue("one", URI.create("http://a.test/")));
        sheet.getRange(0, 0).addLinkedValue(new LinkedValue("two", sheet));

        Sheet loaded = OdsBuilder.roundTrip(sheet);
        assertEquals(loaded.getRange(0, 0).getValue(), "one\ntwo");
        assertEquals(links(loaded, 0), links(sheet, 0));
    }
}
