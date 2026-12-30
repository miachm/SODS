// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.File;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;

public class TextCountTest {

    @Test
    public void countsAreReadAsTheStandardDefines() throws Exception {
        SpreadSheet spread = new SpreadSheet(new File("resources/textCounts.ods"));
        // text:c of 0, -3 and x, a text:tab with text:c="3", and text:c of "3" and " 3 "
        Sheet sheet = spread.getSheet(0);
        String[] expected = {"ab", "a b", "a b", "a\tb", "a   b", "a   b"};
        for (int row = 0; row < expected.length; row++) {
            assertEquals(sheet.getRange(row, 0).getValue(), expected[row]);
        }
        // 10,100 cells padded with text:c="1000": a lot of padding still loads
        assertEquals(spread.getSheet(1).getRange(10099, 0).getValue().toString().length(), 1002);
    }

    @Test
    public void tooManyRepeatedCharactersAreRejected() {
        // a single text:c="99999999999"
        assertThrows(NotAnOdsException.class, () -> new SpreadSheet(new File("resources/textCountHuge.ods")));
        // 30,000 text:c="1000" in each of two sheets: over the limit only when both are counted together
        assertThrows(NotAnOdsException.class, () -> new SpreadSheet(new File("resources/textCountsTooLarge.ods")));
    }
}
