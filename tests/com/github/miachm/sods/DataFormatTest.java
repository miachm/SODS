package com.github.miachm.sods;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.time.LocalDate;

import static org.testng.Assert.*;

/** Number, currency, date and time formats of the cells. */
public class DataFormatTest {
    private static final String NUMBER = "<number:number number:decimal-places=\"2\" number:min-integer-digits=\"1\"/>";

    @DataProvider
    public Object[][] codes() {
        return new Object[][]{
                {"@"}, {"0"}, {"#"}, {"000"}, {"0.00"}, {"0.0##"}, {"#.00"}, {"#,##0"}, {"#,##0.00"}, {"#,###"}, {"0,000,000"},
                {"0,"}, {"#,##0.0,,"}, {"0.00E+00"}, {"0E-0"}, {"0%"}, {"0.00 %"}, {"0.0 \"kg\""}, {"General \"kg\""},
                {"[$\u20AC-es-ES]#,##0.00"}, {"#,##0.00 [$\u20AC]"}, {"[$US-Dollar] 0"}, {"BOOLEAN"},
                {"YYYY-MM-DD"}, {"DD/MM/YY"}, {"D.M.YYYY"}, {"DDDD, D MMMM YYYY"}, {"[$-de-AT]DDD MMM"},
                {"[$-th-TH][~buddhist]D MMMM YYYY"}, {"HH:MM [~jewish]DDDD D/M/YY"}, {"[~ROC]YYYY;0"}, {"YYYY [~buddhist]YYYY [~gregorian]YYYY"},
                {"[$-ja-JP][~gengou]GGGYY\"\u5E74\"M\"\u6708\"D\"\u65E5\""}, {"G YYYY"}, {"[~a-1]YYYY"},
                {"DD/MM/YYYY HH:MM:SS"}, {"MM/DD HH:MM"}, {"HH:MM"}, {"MM:SS.00"}, {"H:MM AM/PM"}, {"[HH]:MM:SS"}, {"[MM]:SS"},
                {"0.00;[RED]-0.00"}, {"0;-0;\"zero\""}, {"0;-0;0;@"}, {"0;;"}, {"[>=100]0;[<50]-0.0;0.00"}, {"[<>5]0;0.0"},
                {"[BLUE]0"}, {"* 0.00"}, {"\"a;b]\"0\\\"\"%\""},
        };
    }

    @Test(dataProvider = "codes")
    public void codesSurviveSaving(String code) throws IOException {
        Sheet sheet = new Sheet("A", 1, 1);
        sheet.getRange(0, 0).setValue(1.5);
        Style style = new Style();
        style.setDataStyle(code);
        sheet.getRange(0, 0).setStyle(style);
        assertEquals(style.getDataStyle(), code);

        assertEquals(OdsBuilder.roundTrip(sheet).getRange(0, 0).getStyle().getDataStyle(), code);
    }

    @DataProvider
    public Object[][] equivalentCodes() {
        return new Object[][]{
                {"yyyy-mm-dd", "YYYY-MM-DD"}, {"0.0\" kg\"", "0.0 \"kg\""}, {"[>=100]0;[<0]-0.0;0.00", "[>=100]0;-0.0;0.00"}, {"hh:mm am/pm", "HH:MM AM/PM"}, {"$0.00", "[$$]0.00"},
                {"[$\u20AC-407] 0", "[$\u20AC] 0"}, {"0.0\\k\\g", "0.0\"kg\""}, {"0_)", "0 "}, {"[~a][~gengou]GGYY", "[~gengou]GYY"}, {"[Red]0", "[RED]0"},
                {"[>=0]0;0.0", "0;0.0"}, {"#,##0;-#,##0", "#,##0;-#,##0"}, {"general", null}, {null, null},
        };
    }

    @Test(dataProvider = "equivalentCodes")
    public void codesAreNormalizedByLoading(String code, String loaded) throws IOException {
        Sheet sheet = new Sheet("A", 1, 1);
        Style style = new Style();
        style.setBold(true);
        style.setDataStyle(code);
        sheet.getRange(0, 0).setStyle(style);

        assertEquals(OdsBuilder.roundTrip(sheet).getRange(0, 0).getStyle().getDataStyle(), loaded);
    }

    @DataProvider
    public Object[][] wrongCodes() {
        return new Object[][]{
                {""}, {"abc"}, {"0 0"}, {"0.0.0"}, {"0."}, {"0. "}, {"0#"}, {"\"open"}, {"[open"}, {"[what]0"}, {"0\\"}, {"# ?/?"},
                {"0;0;0;0;0"}, {"0;[>5]0"}, {"0;@"}, {"0;0;0;0"}, {"%"}, {"0%%"}, {"MMMMMM"}, {"HH:[MM]"}, {"0 YYYY"},
                {"[$-407]MMMM"}, {"##0.0E+0"}, {"[~buddhist]0"}, {"[~buddhist]HH:MM"}, {"[~]YYYY"}, {"[~a b]YYYY"}, {"YYYY [~buddhist]"}, {"GGGG"},
        };
    }

    @Test(dataProvider = "wrongCodes", expectedExceptions = IllegalArgumentException.class)
    public void wrongCodesAreRejected(String code) {
        new Style().setDataStyle(code);
    }

    @DataProvider
    public Object[][] definitions() {
        return new Object[][]{
                {"<number:number-style style:name=\"N\"><number:number number:min-integer-digits=\"1\"/></number:number-style>", null},
                {"<number:number-style style:name=\"N\">" + NUMBER + "</number:number-style>", "0.00"},
                {"<number:number-style style:name=\"N\"><number:number number:decimal-places=\"2\""
                        + " number:decimal-replacement=\"\" number:min-integer-digits=\"1\"/></number:number-style>", "0.##"},
                {"<number:percentage-style style:name=\"N\">" + NUMBER
                        + "<number:text> %!</number:text></number:percentage-style>", "0.00 %\"!\""},
                // the applied style comes later in the file
                {"<number:currency-style style:name=\"N\"><style:text-properties fo:color=\"#FF0000\"/><number:text>-</number:text>"
                        + NUMBER + "<number:text> </number:text><number:currency-symbol number:language=\"es\" number:country=\"ES\">"
                        + "\u20AC</number:currency-symbol><style:map style:condition=\"value()&gt;=0\" style:apply-style-name=\"P\"/>"
                        + "</number:currency-style><number:currency-style style:name=\"P\">" + NUMBER
                        + "<number:currency-symbol>\u20AC</number:currency-symbol></number:currency-style>",
                        "0.00[$\u20AC];[RED]-0.00 [$\u20AC-es-ES]"},
                {"<number:time-style style:name=\"N\" number:truncate-on-overflow=\"false\"><number:hours/><number:text>:</number:text>"
                        + "<number:minutes number:style=\"long\"/></number:time-style>", "[H]:MM"},
                {"<number:date-style style:name=\"N\" number:language=\"th\" number:country=\"TH\">"
                        + "<number:month number:calendar=\"buddhist\"/><number:text>/</number:text>"
                        + "<number:year number:style=\"long\" number:calendar=\"buddhist\"/></number:date-style>",
                        "[$-th-TH][~buddhist]M/YYYY"},
                // without a code: they are left out, and the styles after them are still read
                {"<number:number-style style:name=\"N\"><number:fraction number:min-numerator-digits=\"1\"/></number:number-style>", null},
                {"<number:number-style style:name=\"N\"><number:number number:decimal-places=\"2000000000\"/></number:number-style>", null},
                {"<number:time-style style:name=\"N\"><number:minutes/></number:time-style>", null},
                {"<number:date-style style:name=\"N\"><number:year number:calendar=\"buddhist\"/><number:text>/</number:text>"
                        + "<number:year/></number:date-style>", null},
                {"<number:number-style style:name=\"N\">" + NUMBER
                        + "<style:map style:condition=\"value()&gt;0\" style:apply-style-name=\"missing\"/></number:number-style>", null},
        };
    }

    @Test(dataProvider = "definitions")
    public void formatsOfFilesAreRead(String definition, String code) throws IOException {
        Sheet sheet = OdsBuilder.load("", definition + "<style:style style:name=\"c\" style:family=\"table-cell\""
                + " style:data-style-name=\"N\"><style:text-properties fo:font-weight=\"bold\"/></style:style>",
                "<table:table-row><table:table-cell table:style-name=\"c\"/></table:table-row>");

        assertEquals(sheet.getRange(0, 0).getStyle().getDataStyle(), code);
        assertTrue(sheet.getRange(0, 0).getStyle().isBold());
    }

    @Test
    public void formatsAreReadFromTheAutomaticStylesOfTheStylesFile() throws IOException {
        Sheet sheet = OdsBuilder.load("</office:styles><office:automatic-styles><number:number-style style:name=\"N2\">"
                        + NUMBER + "</number:number-style></office:automatic-styles><office:styles>",
                "<style:style style:name=\"c\" style:family=\"table-cell\" style:data-style-name=\"N2\"/>",
                "<table:table-row><table:table-cell table:style-name=\"c\"/></table:table-row>");

        assertEquals(sheet.getRange(0, 0).getStyle().getDataStyle(), "0.00");
    }

    @Test
    public void textKeepsTheDateFormatOfItsCell() throws IOException {
        Sheet sheet = new Sheet("A", 1, 1);
        sheet.getRange(0, 0).setValue("pending");
        Style style = new Style();
        style.setDataStyle(Style.ISO_DATE_DATA_STYLE);
        sheet.getRange(0, 0).setStyle(style);

        assertEquals(OdsBuilder.roundTrip(sheet).getRange(0, 0).getStyle().getDataStyle(), "YYYY-MM-DD");
    }

    @Test
    public void datesKeepACustomFormat() throws IOException {
        Sheet sheet = new Sheet("A", 1, 1);
        Style style = new Style();
        style.setDataStyle("D MMMM YYYY");
        sheet.getRange(0, 0).setStyle(style);
        sheet.getRange(0, 0).setValue(LocalDate.of(2026, 12, 23));

        Range loaded = OdsBuilder.roundTrip(sheet).getRange(0, 0);
        assertEquals(loaded.getStyle().getDataStyle(), "D MMMM YYYY");
        assertEquals(loaded.getValue(), LocalDate.of(2026, 12, 23));
    }

    @Test
    public void anEraIsADate() throws IOException {
        Sheet sheet = new Sheet("A", 1, 1);
        Style style = new Style();
        style.setDataStyle("G");
        sheet.getRange(0, 0).setStyle(style);

        String content = OdsBuilder.readEntry(OdsBuilder.save(sheet), "content.xml");
        assertTrue(content.contains("<number:date-style"), content);
    }

    @Test
    public void conditionalFormatsKeepTheirDataStyle() throws IOException {
        Style applied = new Style();
        applied.setDataStyle("0.000");
        Style style = new Style();
        style.setDataStyle("0.0");
        style.addCondition(ConditionalFormat.conditionWhenValueIsGreater(applied, 5));
        Sheet sheet = new Sheet("A", 1, 1);
        sheet.getRange(0, 0).setStyle(style);

        String styles = OdsBuilder.readEntry(OdsBuilder.save(sheet), "styles.xml");
        assertTrue(styles.contains("<number:number-style"), styles);
        Style loaded = OdsBuilder.roundTrip(sheet).getRange(0, 0).getStyle();
        assertEquals(loaded.getDataStyle(), "0.0");
        assertEquals(loaded.getConditions().get(0).getStyleApplied().getDataStyle(), "0.000");
    }
}
