// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

final class XmlText {
    private XmlText() {
    }

    /**
     * Text for XML: line endings become \n, and characters XML 1.0 forbids (control characters,
     * U+FFFE, U+FFFF, unpaired surrogates) become U+FFFD. Returns null for null.
     */
    static String clean(String text) {
        if (text == null) {
            return null;
        }
        String lines = text.indexOf('\r') < 0 ? text : text.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder sb = null; // a copy, made at the first character to replace
        for (int i = 0; i < lines.length(); i++) {
            if (isSurrogatePair(lines, i)) {
                i++;
            } else if (!isXmlChar(lines.charAt(i))) {
                if (sb == null) {
                    sb = new StringBuilder(lines);
                }
                sb.setCharAt(i, '\uFFFD');
            }
        }
        return sb == null ? lines : sb.toString();
    }

    private static boolean isSurrogatePair(String s, int i) {
        return Character.isHighSurrogate(s.charAt(i)) && i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1));
    }

    /** Tab, newline, or U+0020 to U+FFFD except surrogates. */
    private static boolean isXmlChar(char c) {
        return c == '\t' || c == '\n' || (c >= 0x20 && c < 0xD800) || (c > 0xDFFF && c <= 0xFFFD);
    }
}
