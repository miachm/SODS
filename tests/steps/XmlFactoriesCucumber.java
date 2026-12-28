package steps;

import com.github.miachm.sods.Macro;
import com.github.miachm.sods.Sheet;
import com.github.miachm.sods.SpreadSheet;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.testng.AssertJUnit.*;

public class XmlFactoriesCucumber {
    private static final String INPUT = "javax.xml.stream.XMLInputFactory";
    private static final String OUTPUT = "javax.xml.stream.XMLOutputFactory";

    private String previousInput;
    private String previousOutput;
    private boolean broken;
    private SpreadSheet loaded;

    @Given("^the StAX provider lookup is broken and custom factories are set$")
    public void the_lookup_is_broken() {
        XMLInputFactory input = XMLInputFactory.newInstance();
        XMLOutputFactory output = XMLOutputFactory.newInstance();
        previousInput = System.getProperty(INPUT);
        previousOutput = System.getProperty(OUTPUT);
        broken = true;
        System.setProperty(INPUT, "java.lang.Object");
        System.setProperty(OUTPUT, "java.lang.Object");
        SpreadSheet.setXmlInputFactory(() -> input);
        SpreadSheet.setXmlOutputFactory(() -> output);
    }

    @When("^I save and load a spreadsheet with a macro$")
    public void i_save_and_load() throws Exception {
        SpreadSheet spread = new SpreadSheet();
        Sheet sheet = new Sheet("A");
        sheet.getRange(0, 0).setValue("value");
        spread.appendSheet(sheet);
        spread.addMacro(new Macro("Module1", "Sub Main\nEnd Sub"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        spread.save(out);
        loaded = new SpreadSheet(new ByteArrayInputStream(out.toByteArray()));
    }

    @Then("^the cell and the macro are read back$")
    public void they_are_read_back() {
        assertEquals("value", loaded.getSheet("A").getRange(0, 0).getValue());
        assertEquals(1, loaded.getMacros().size());
    }

    @After
    public void restore() {
        if (!broken) return;
        SpreadSheet.setXmlInputFactory(null);
        SpreadSheet.setXmlOutputFactory(null);
        restore(INPUT, previousInput);
        restore(OUTPUT, previousOutput);
    }

    private static void restore(String key, String value) {
        if (value == null) System.clearProperty(key);
        else System.setProperty(key, value);
    }
}
