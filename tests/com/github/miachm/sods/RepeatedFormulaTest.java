// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Scanner;
import java.util.zip.ZipInputStream;

import static org.testng.Assert.assertEquals;

public class RepeatedFormulaTest {

    @Test
    public void equalFormulasAreWrittenOneByOne() throws Exception {
        Sheet sheet = new Sheet("A", 3, 4);
        sheet.getRange(0, 0, 3, 1).setValue(7.0);
        sheet.getRange(0, 1, 3, 3).setFormula("=1+1");
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);

        // LibreOffice cannot read repeated rows or cells with formulas
        ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()));
        while (!zip.getNextEntry().getName().equals("content.xml")) {
            // skip the other files
        }
        String content = new Scanner(zip, "UTF-8").useDelimiter("\\A").next();
        assertEquals(content.split("table:formula=", -1).length - 1, 9);

        Sheet read = new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0);
        assertEquals(read.getRange(2, 3).getFormula(), "=1+1");
    }
}
