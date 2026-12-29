// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

public class MacroDoctypeTest {

    @Test
    public void macrosSavedByLibreOfficeAreLoaded() {
        List<Macro> macros = load("PUBLIC \"-//OpenOffice.org//DTD OfficeDocument 1.0//EN\" \"module.dtd\"", "A &lt; B");
        assertEquals(macros.size(), 1);
        assertEquals(macros.get(0).getCode(), "A < B");
    }

    @Test
    public void externalEntitiesAreNotRead() throws IOException {
        Path file = Files.createTempFile("sods", ".txt");
        try {
            Files.write(file, "secret".getBytes(StandardCharsets.UTF_8));
            List<Macro> macros = load("[<!ENTITY file SYSTEM \"" + file.toUri() + "\">]", "&file;");
            assertTrue(macros.isEmpty() || !macros.get(0).getCode().contains("secret"));
        } finally {
            Files.delete(file);
        }
    }

    private static List<Macro> load(String doctype, String code) {
        String xml = "<!DOCTYPE script:module " + doctype + "><script:module"
                + " xmlns:script=\"http://openoffice.org/2000/script\" script:name=\"Module1\">" + code + "</script:module>";
        MacroRegistry registry = new MacroRegistry();
        registry.readEntry("Basic/Standard/Module1.xml", new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        return registry.getMacros();
    }
}
