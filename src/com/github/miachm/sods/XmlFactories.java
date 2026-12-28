// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import java.util.function.Supplier;

/**
 * The StAX factories used to read and write the XML of a document.
 */
final class XmlFactories {
    private static volatile Supplier<? extends XMLInputFactory> input;
    private static volatile Supplier<? extends XMLOutputFactory> output;

    private XmlFactories() {
    }

    static void setInput(Supplier<? extends XMLInputFactory> supplier) {
        input = supplier;
    }

    static void setOutput(Supplier<? extends XMLOutputFactory> supplier) {
        output = supplier;
    }

    static XMLInputFactory newInputFactory() {
        Supplier<? extends XMLInputFactory> supplier = input;
        return supplier != null ? supplier.get() : XMLInputFactory.newInstance();
    }

    static XMLOutputFactory newOutputFactory() {
        Supplier<? extends XMLOutputFactory> supplier = output;
        return supplier != null ? supplier.get() : XMLOutputFactory.newInstance();
    }
}
