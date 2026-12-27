package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.IOException;

import static org.testng.Assert.*;

/** A cell style takes from its parent whatever it does not set. */
public class StyleInheritanceTest {

    private static String style(String name, String parent, String content) {
        return "<style:style style:name=\"" + name + "\" style:family=\"table-cell\" style:parent-style-name=\""
                + parent + "\">" + content + "</style:style>";
    }

    private static Style load(String styles, String automaticStyles) throws IOException {
        return OdsBuilder.load(styles, automaticStyles,
                "<table:table-row><table:table-cell table:style-name=\"c\"/></table:table-row>").getRange(0, 0).getStyle();
    }

    @Test
    public void propertiesComeFromAllTheAncestors() throws IOException {
        // the parents are after the children in the file
        Style style = load(style("Child", "Base", "<style:text-properties fo:font-style=\"italic\" fo:font-size=\"150%\"/>")
                        + "<number:percentage-style style:name=\"N\"><number:number number:decimal-places=\"0\""
                        + " number:min-integer-digits=\"1\"/><number:text>%</number:text></number:percentage-style>"
                        + "<style:style style:name=\"Base\" style:family=\"table-cell\" style:data-style-name=\"N\">"
                        + "<style:table-cell-properties fo:background-color=\"#00ff00\" fo:wrap-option=\"wrap\"/>"
                        + "<style:text-properties fo:font-weight=\"bold\" fo:font-size=\"10pt\"/></style:style>",
                style("c", "Child", "<style:text-properties fo:color=\"#ff0000\"/>"));

        assertTrue(style.isBold());
        assertTrue(style.isItalic());
        assertTrue(style.isWrap());
        assertEquals(style.getFontSize(), 15);
        assertEquals(style.getBackgroundColor(), new Color("#00ff00"));
        assertEquals(style.getFontColor(), new Color("#ff0000"));
        assertEquals(style.getDataStyle(), "0%");
    }

    @Test
    public void childrenCanTurnPropertiesOff() throws IOException {
        Style style = load("<number:number-style style:name=\"N0\"><number:number number:min-integer-digits=\"1\"/></number:number-style>"
                        + "<number:text-style style:name=\"T\"><number:text-content/></number:text-style>"
                        + "<style:style style:name=\"Base\" style:family=\"table-cell\" style:data-style-name=\"T\">"
                        + "<style:table-cell-properties fo:background-color=\"#00ff00\" fo:border=\"1pt solid #000000\"/>"
                        + "<style:text-properties fo:font-weight=\"bold\" fo:color=\"#ff0000\"/></style:style>",
                "<number:number-style style:name=\"N0\"><number:number number:min-integer-digits=\"1\"/></number:number-style>"
                        + "<style:style style:name=\"c\" style:family=\"table-cell\" style:parent-style-name=\"Base\""
                        + " style:data-style-name=\"N0\">"
                        + "<style:table-cell-properties fo:background-color=\"transparent\" fo:border=\"none\"/>"
                        + "<style:text-properties fo:font-weight=\"normal\" style:use-window-font-color=\"true\"/></style:style>");

        assertTrue(style.isDefault(), style.toString());
    }

    @Test
    public void bordersAreInheritedBySide() throws IOException {
        Style style = load("<style:style style:name=\"Base\" style:family=\"table-cell\">"
                        + "<style:table-cell-properties fo:border=\"1pt solid #000000\"/></style:style>",
                style("c", "Base", "<style:table-cell-properties fo:border-top=\"none\"/>"));

        assertFalse(style.getBorders().isBorderTop());
        assertTrue(style.getBorders().isBorderBottom());
        assertEquals(style.getBorders().getBorderLeftProperties(), "1pt solid #000000");
    }

    @Test
    public void conditionsAreNotInherited() throws IOException {
        Style style = load("<style:style style:name=\"Good\" style:family=\"table-cell\"/>"
                        + "<style:style style:name=\"Base\" style:family=\"table-cell\"><style:map"
                        + " style:condition=\"cell-content()&gt;1\" style:apply-style-name=\"Good\"/></style:style>",
                style("c", "Base", ""));

        assertTrue(style.getConditions().isEmpty());
    }

    @Test(timeOut = 10000)
    public void wrongParentsAreIgnored() throws IOException {
        String bold = "<style:text-properties fo:font-weight=\"bold\"/>";
        assertTrue(load("", style("c", "missing", bold)).isBold());
        assertTrue(load("", style("c", "c", bold)).isBold());
        assertTrue(load("", style("c", "d", "") + style("d", "c", bold)).isBold());
    }
}
