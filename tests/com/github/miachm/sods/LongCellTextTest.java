// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;

import static org.testng.Assert.assertEquals;

public class LongCellTextTest {
    @Test
    public void emojiAtTheEndOfAWriteChunkIsKeptWhole() throws Exception {
        char[] filler = new char[8191];
        Arrays.fill(filler, 'a');
        String text = new String(filler) + "\uD83D\uDE00"; // the emoji spans characters 8191 and 8192
        Sheet sheet = new Sheet("A", 1, 1);
        sheet.getRange(0, 0).setValue(text);
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        Sheet read = new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0);
        assertEquals(read.getRange(0, 0).getValue(), text);
    }
}
