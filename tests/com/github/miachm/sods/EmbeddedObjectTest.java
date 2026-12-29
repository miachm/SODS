// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.testng.Assert.assertEquals;

public class EmbeddedObjectTest {

    @Test
    public void anEmbeddedSpreadsheetIsNotPartOfTheDocument() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            writeDocument(zip, "Object 1/", "embedded", "#00ff00"); // LibreOffice writes objects first
            writeDocument(zip, "", "main", "#ff0000");
        }

        SpreadSheet spread = new SpreadSheet(new ByteArrayInputStream(out.toByteArray()));
        assertEquals(spread.getNumSheets(), 1);
        Range cell = spread.getSheet(0).getRange(0, 0);
        assertEquals(cell.getValue(), "main");
        assertEquals(cell.getStyle().getBackgroundColor(), new Color("#ff0000")); // both have a style named Good
    }

    private static void writeDocument(ZipOutputStream zip, String folder, String text, String color) throws IOException {
        byte[] document = OdsBuilder.build("<style:style style:name=\"Good\" style:family=\"table-cell\">"
                + "<style:table-cell-properties fo:background-color=\"" + color + "\"/></style:style>", "",
                "<table:table-row><table:table-cell table:style-name=\"Good\" office:value-type=\"string\">"
                + "<text:p>" + text + "</text:p></table:table-cell></table:table-row>");
        for (Map.Entry<String, byte[]> entry : ZipPackageReader.readAll(new ByteArrayInputStream(document)).entrySet()) {
            zip.putNextEntry(new ZipEntry(folder + entry.getKey()));
            zip.write(entry.getValue());
            zip.closeEntry();
        }
    }
}
