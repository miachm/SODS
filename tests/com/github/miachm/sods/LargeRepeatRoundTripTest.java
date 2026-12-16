package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;

/** Repeated rows and cells; files from LibreOffice are in bugs/loadFileInSODS.feature. */
public class LargeRepeatRoundTripTest {
    @Test
    public void emptyRowsWithoutTrailingFillerAreKept() throws Exception {
        Sheet sheet = new Sheet("A", 20004, 1); // a long empty run inside the data, 2 empty rows after it
        sheet.getRange(0, 0).setValue("v");
        sheet.getRange(20001, 0).setValue("v");
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        assertEquals(new SpreadSheet(new ByteArrayInputStream(out.toByteArray())).getSheet(0).getMaxRows(), 20004);
    }

    @Test
    public void cellsPastTheColumnLimitAreSkipped() throws Exception {
        assertEquals(new SpreadSheet(new File("resources/cellsPastColumnLimit.ods")).getSheet(0).getMaxColumns(), 0);
    }

    @Test
    public void repeatCountsBeyondIntAreRejected() {
        for (String name : new String[]{"repeatCountTooLarge", "repeatedRowsOverflow", "repeatedCellsOverflow"})
            assertThrows(NotAnOdsException.class, () -> new SpreadSheet(new File("resources/" + name + ".ods")));
    }
}
