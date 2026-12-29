package com.github.miachm.sods;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Builds and reads small ODS files for the tests. */
final class OdsBuilder {
    private static final String NAMESPACES =
            " xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\""
            + " xmlns:table=\"urn:oasis:names:tc:opendocument:xmlns:table:1.0\""
            + " xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\""
            + " xmlns:style=\"urn:oasis:names:tc:opendocument:xmlns:style:1.0\""
            + " xmlns:number=\"urn:oasis:names:tc:opendocument:xmlns:datastyle:1.0\""
            + " xmlns:fo=\"urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0\""
            + " xmlns:xlink=\"http://www.w3.org/1999/xlink\"";

    private OdsBuilder() {
    }

    /** Loads a file with these named styles, automatic styles and table content. */
    static Sheet load(String styles, String automaticStyles, String table) throws IOException {
        return new SpreadSheet(new ByteArrayInputStream(build(styles, automaticStyles, table))).getSheet(0);
    }

    static byte[] build(String styles, String automaticStyles, String table) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            addEntry(zip, "mimetype", "application/vnd.oasis.opendocument.spreadsheet");
            addEntry(zip, "styles.xml", "<office:document-styles" + NAMESPACES + "><office:styles>" + styles
                    + "</office:styles></office:document-styles>");
            addEntry(zip, "content.xml", "<office:document-content" + NAMESPACES + "><office:automatic-styles>"
                    + automaticStyles + "</office:automatic-styles><office:body><office:spreadsheet>"
                    + "<table:table table:name=\"A\">" + table + "</table:table>"
                    + "</office:spreadsheet></office:body></office:document-content>");
        }
        return buffer.toByteArray();
    }

    static byte[] save(Sheet sheet) throws IOException {
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        return out.toByteArray();
    }

    static Sheet roundTrip(Sheet sheet) throws IOException {
        return new SpreadSheet(new ByteArrayInputStream(save(sheet))).getSheet(0);
    }

    static String readEntry(byte[] ods, String name) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(ods))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                if (entry.getName().equals(name)) return new Scanner(zip, "UTF-8").useDelimiter("\\A").next();
            }
        }
        throw new IOException(name + " not found");
    }

    private static void addEntry(ZipOutputStream zip, String name, String data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
