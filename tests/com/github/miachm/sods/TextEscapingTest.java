// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;

import static org.testng.Assert.assertEquals;

public class TextEscapingTest {

    private static Range roundTrip(String value) throws Exception {
        Sheet sheet = new Sheet("S", 1, 1);
        sheet.getRange(0, 0).setValue(value);
        OfficeAnnotationBuilder note = new OfficeAnnotationBuilder();
        note.setMsg(value);
        sheet.getRange(0, 0).setAnnotation(note.build());
        return reload(sheet);
    }

    private static Range reload(Sheet sheet) throws Exception {
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        return new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0).getRange(0, 0);
    }

    @Test
    public void textReadsBackAsWritten() throws Exception {
        String[][] cases = {
                {"x\r\ny", "x\ny"},
                {"x\ry", "x\ny"},
                // not allowed in XML 1.0
                {"bad\u0001char", "bad\uFFFDchar"},
                {"\udc00a\ud800b\ud800", "\uFFFDa\uFFFDb\uFFFD"}, // unpaired surrogates
                {"\uFFFE", "\uFFFD"},
                // allowed, kept as is
                {"tab\t\ud83d\ude00", "tab\t\ud83d\ude00"},
        };
        for (String[] c : cases) {
            Range read = roundTrip(c[0]);
            assertEquals(read.getValue(), c[1]);
            assertEquals(read.getAnnotation().getMsg(), c[1]);
        }
    }

    @Test
    public void linkTextReadsBackAsWritten() throws Exception {
        Sheet sheet = new Sheet("S", 1, 1);
        sheet.getRange(0, 0).addLinkedValue(new LinkedValue("bad\u0001link", URI.create("http://example.com/")));
        assertEquals(reload(sheet).getValue(), "bad\uFFFDlink");
    }
}
