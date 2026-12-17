// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

public class SaveFailureTest {

    /** Signature of the record that ends every finished zip file (bytes 50 4B 05 06). */
    private static final String ZIP_END = "PK\u0005\u0006";

    private static final class WriteError extends Error {
    }

    /** Keeps what is written and whether it was closed; fails writes once {@code failing} is set. */
    private static class Output extends OutputStream {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        boolean failing;
        boolean closed;

        @Override
        public void write(int b) throws IOException {
            if (failing) {
                throw new IOException();
            }
            bytes.write(b);
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    private static void save(Object value, OutputStream out) throws IOException {
        Sheet sheet = new Sheet("S", 1, 1);
        sheet.getRange(0, 0).setValue(value);
        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        spread.save(out);
    }

    @Test
    public void aFailedSaveClosesTheOutputWithoutFinishingTheZip() {
        Output out = new Output();
        Object unwritable = new BigDecimal(1) {
            @Override
            public String toString() {
                throw new WriteError();
            }
        };
        assertThrows(WriteError.class, () -> save(unwritable, out));
        assertTrue(out.closed);
        String written = new String(out.bytes.toByteArray(), StandardCharsets.ISO_8859_1);
        assertFalse(written.contains(ZIP_END), "a failed save must not finish the zip");
    }

    @Test
    public void failingToFinishTheZipStillClosesTheOutput() {
        Output out = new Output() {
            @Override
            public void flush() {
                failing = true; // the zip is flushed just before it is finished
            }
        };
        assertThrows(IOException.class, () -> save(1, out));
        assertTrue(out.closed);
    }

    @Test
    public void theOriginalErrorIsThrownWhenCloseRethrowsIt() {
        IOException broken = new IOException(); // some streams keep their first error
        OutputStream out = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw broken;
            }

            @Override
            public void close() throws IOException {
                throw broken;
            }
        };
        assertSame(expectThrows(IOException.class, () -> save(1, out)), broken);
    }
}
