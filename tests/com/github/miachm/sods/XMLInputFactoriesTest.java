package com.github.miachm.sods;

import org.testng.SkipException;
import org.testng.annotations.Test;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;

import static org.testng.AssertJUnit.*;

public class XMLInputFactoriesTest {

    // Disable this test by default, because XmlReaderEventImpl stores a static XMLInputFactory
    // instance, which is not reset after the test.
    @Test(enabled = false)
    public void testLoadUsingBundledXMLInputFactory() throws Exception {
        testUsingFactory("com.sun.xml.internal.stream.XMLInputFactoryImpl");
    }

    @Test
    public void testLoadUsingWoodstoxXMLInputFactory() throws Exception {
        testUsingFactory("com.ctc.wstx.stax.WstxInputFactory");
    }

    @Test
    public void testCustomFactoriesSkipProviderLookup() throws Exception {
        XMLInputFactory input = XMLInputFactory.newInstance();
        XMLOutputFactory output = XMLOutputFactory.newInstance();
        try {
            // Any provider lookup now fails
            System.setProperty(XMLInputFactory.class.getName(), "java.lang.Object");
            System.setProperty(XMLOutputFactory.class.getName(), "java.lang.Object");
            SpreadSheet.setXmlInputFactory(() -> input);
            SpreadSheet.setXmlOutputFactory(() -> output);

            SpreadSheet spread = new SpreadSheet();
            spread.addMacro(new Macro("Module1", "Sub Main\nEnd Sub"));
            spread.appendSheet(new Sheet("A"));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            spread.save(out);
            SpreadSheet loaded = new SpreadSheet(new ByteArrayInputStream(out.toByteArray()));
            assertEquals(1, loaded.getNumSheets());
            assertEquals(1, loaded.getMacros().size());
        } finally {
            SpreadSheet.setXmlInputFactory(null);
            SpreadSheet.setXmlOutputFactory(null);
            System.clearProperty(XMLInputFactory.class.getName());
            System.clearProperty(XMLOutputFactory.class.getName());
        }
    }

    private void testUsingFactory(String factoryName) throws Exception {
        // Skip test if factory is not available
        try {
            Class.forName(factoryName);
        } catch (ClassNotFoundException e) {
            throw new SkipException(factoryName + " not found, ignore this test.");
        }

        try {
            System.setProperty(XMLInputFactory.class.getName(), factoryName);

            SpreadSheet spread = new SpreadSheet(new File("resources/metadataWithDtd.ods"));
            assertEquals(spread.getNumSheets(),1);

        } finally {
            System.clearProperty(XMLInputFactory.class.getName());
        }
    }

}
