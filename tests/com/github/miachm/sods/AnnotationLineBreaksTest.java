// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.testng.Assert.assertEquals;

public class AnnotationLineBreaksTest {

    @Test
    public void emptyLinesReadBackAsWritten() throws Exception {
        String[] messages = {"\nx", "\n\nx", "\n", "x\n\ny", "x\n"};
        for (String msg : messages) {
            Sheet sheet = new Sheet("S", 1, 1);
            OfficeAnnotationBuilder note = new OfficeAnnotationBuilder();
            note.setMsg(msg);
            sheet.getRange(0, 0).setAnnotation(note.build());
            SpreadSheet spread = new SpreadSheet();
            spread.appendSheet(sheet);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            spread.save(out);

            SpreadSheet read = new SpreadSheet(new ByteArrayInputStream(out.toByteArray()));
            assertEquals(read.getSheet(0).getRange(0, 0).getAnnotation().getMsg(), msg);
        }
    }
}
