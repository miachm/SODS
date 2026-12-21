// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;

public class OpenFormulaTest {

    @DataProvider
    public Object[][] formulas() {
        return new Object[][] {
            {"of:=SUM([.A1:.B2])", "=SUM(A1:B2)"},
            {"of:=[.A1]*2.5", "=A1*2.5"},
            {"of:=ROUND(PI()*2.5;1)", "=ROUND(PI()*2.5;1)"},
            {"of:=\"a.b [.c]\"\"d.\"&[.$A$1]", "=\"a.b [.c]\"\"d.\"&$A$1"},
            {"of:=[$Other.A1]+SUM([$Other.A1:.B2])", "=$Other.A1+SUM($Other.A1:B2)"},
            {"of:=COM.MICROSOFT.IFS([.A1]>1.5;SUM([.A:.A]))", "=COM.MICROSOFT.IFS(A1>1.5;SUM(A:A))"},
            {"of:=['it''s x.y'.A1:.B2]", "='it''s x.y'.A1:B2"},
            {"of:=['file:///a:.b%5D.ods'#$'x]:.y'.A1]", "='file:///a:.b%5D.ods'#$'x]:.y'.A1"},
        };
    }

    @Test(dataProvider = "formulas")
    public void openFormulaIsReadAsA1Notation(String openFormula, String expected) {
        Range cell = new Sheet("S", 1, 1).getRange(0, 0);
        cell.setFormula(openFormula);
        assertEquals(cell.getFormula(), expected);
    }
}
