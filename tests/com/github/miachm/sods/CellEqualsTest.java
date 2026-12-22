// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.lang.reflect.Field;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

public class CellEqualsTest {
    @Test
    public void comparingKeepsTheSharedDefaultStyle() throws Exception {
        Cell plain = new Cell();
        Cell styled = new Cell();
        styled.setStyle(new Style());
        assertEquals(styled, plain);
        Field style = Cell.class.getDeclaredField("style");
        style.setAccessible(true);
        assertTrue(style.get(plain) == Style.default_style, "equals() changed the other cell's style");
    }
}
