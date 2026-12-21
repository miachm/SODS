// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.File;

import static org.testng.Assert.assertEquals;

public class AnnotationTextTest {

    @Test
    public void spacingAndHeadingsAreRead() throws Exception {
        // notes in LibreOffice's markup; the values are what LibreOffice reads
        Sheet sheet = new SpreadSheet(new File("resources/annotationText.ods")).getSheet(0);
        String[] expected = {" lead  spaces", "a\tb", "a\nb", "head\nx"};
        for (int row = 0; row < expected.length; row++) {
            assertEquals(sheet.getRange(row, 0).getAnnotation().getMsg(), expected[row]);
        }
    }
}
