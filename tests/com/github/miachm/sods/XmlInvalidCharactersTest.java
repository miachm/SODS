// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import javax.xml.stream.XMLStreamWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

public class XmlInvalidCharactersTest {

    @Test
    public void textWithControlCharactersIsSavedReadable() throws Exception {
        Sheet sheet = new Sheet("a\u0001b", 2, 1);
        sheet.freezeRows(1); // the sheet name is in settings.xml too
        Range cell = sheet.getRange(0, 0);
        cell.setFormula("=\"x\u0002\"");
        Style style = new Style();
        style.setFontFamily("F\u0003");
        Style target = new Style(); // written to styles.xml
        target.setFontFamily("T\u0007");
        style.addCondition(ConditionalFormat.conditionWhenValueIsGreater(target, 1));
        cell.setStyle(style);
        sheet.addImage(cell, new byte[] {1}, "image/png\u0005").setName("i\u0004");
        Chart chart = new Chart();
        chart.setTitle("t\u0006");
        ChartSeries series = new ChartSeries();
        series.addValue(1);
        chart.addSeries(series);
        sheet.addChart(chart);
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);

        Sheet read = new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0);
        assertEquals(read.getName(), "a\uFFFDb");
        assertEquals(read.getFrozenRows(), 1);
        assertEquals(read.getRange(0, 0).getFormula(), "=\"x\uFFFD\"");
        Style readStyle = read.getRange(0, 0).getStyle();
        assertEquals(readStyle.getFontFamily(), "F\uFFFD");
        assertEquals(readStyle.getConditions().get(0).getStyleApplied().getFontFamily(), "T\uFFFD");
        assertEquals(read.getImages().get(0).getName(), "i\uFFFD");
        assertEquals(read.getImages().get(0).getMimeType(), "image/png\uFFFD");
        assertEquals(read.getCharts().size(), 1);
    }

    @Test
    public void charactersFromAnArrayAreCleaned() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        XMLStreamWriter writer = XmlCleaningWriter.create(out);
        writer.writeStartElement("p");
        writer.writeCharacters("xa\u0001b\u0002".toCharArray(), 1, 3);
        writer.writeEndElement();
        writer.flush();
        assertEquals(out.toString("UTF-8"), "<p>a\uFFFDb</p>");
    }

    @Test
    public void attributesKeepLineEndings() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        XMLStreamWriter writer = XmlCleaningWriter.create(out);
        writer.writeStartElement("p");
        writer.setPrefix("n", "urn:n");
        writer.writeAttribute("urn:n", "f", "a\rb\u0001");
        writer.writeEndElement();
        writer.flush();
        String xml = out.toString("UTF-8");
        assertTrue(xml.matches("(?s).*a(\r|&#13;|&#x[dD];)b\uFFFD.*"), xml);
    }

    @Test
    public void macroFilesAreWhereTheManifestSays() throws Exception {
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(new Sheet("S", 1, 1));
        spread.addMacro(new Macro("m\u0001", "Sub X\u0002\r\nEnd Sub"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);

        Set<String> entries = new HashSet<>();
        String manifest = null;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                entries.add(entry.getName());
                if (entry.getName().equals("META-INF/manifest.xml")) {
                    manifest = new String(readAll(zip), StandardCharsets.UTF_8);
                }
            }
        }
        Matcher path = Pattern.compile("full-path=\"([^\"]+\\.xml)\"").matcher(manifest);
        while (path.find()) {
            assertTrue(entries.contains(path.group(1)), path.group(1));
        }
        assertTrue(entries.contains("Basic/Standard/m\uFFFD.xml"), entries.toString());

        Macro read = new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getMacros().get(0);
        assertEquals(read.getName(), "m\uFFFD");
        assertEquals(read.getCode(), "Sub X\uFFFD\nEnd Sub");
    }

    @Test
    public void macroNamesThatDifferInLineEndingsStayApart() throws Exception {
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(new Sheet("S", 1, 1));
        spread.addMacro(new Macro("a\rb", "Sub X\nEnd Sub"));
        spread.addMacro(new Macro("a\nb", "Sub Y\nEnd Sub"));
        spread.save(new ByteArrayOutputStream()); // two entries with one name would fail
    }

    private static byte[] readAll(ZipInputStream zip) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        for (int read = zip.read(buffer); read > 0; read = zip.read(buffer)) {
            bytes.write(buffer, 0, read);
        }
        return bytes.toByteArray();
    }
}
