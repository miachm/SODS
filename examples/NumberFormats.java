import com.github.miachm.sods.*;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;

public class NumberFormats {

    public static void main(String args[]) throws IOException {
        Sheet sheet = new Sheet("Formats", 4, 1);
        setValue(sheet.getRange(0, 0), 1234.5, "#,##0.00");
        setValue(sheet.getRange(1, 0), -20, "0.00 [$EUR];[RED]-0.00 [$EUR]");
        setValue(sheet.getRange(2, 0), new OfficePercentage(0.256), "0.0%");
        setValue(sheet.getRange(3, 0), LocalDate.of(2026, 12, 23), "D MMMM YYYY");

        SpreadSheet spread = new SpreadSheet();
        spread.appendSheet(sheet);
        spread.save(new File("formats.ods"));

        Sheet loaded = new SpreadSheet(new File("formats.ods")).getSheet(0);
        System.out.println(loaded.getRange(0, 0).getStyle().getDataStyle()); // #,##0.00
    }

    private static void setValue(Range cell, Object value, String format) {
        Style style = new Style();
        style.setDataStyle(format);
        cell.setStyle(style);
        cell.setValue(value);
    }
}
