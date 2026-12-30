// SPDX-FileType: SOURCE
// SPDX-License-Identifier: Unlicense

package com.github.miachm.sods;

import org.testng.annotations.Test;

import static com.github.miachm.sods.ConditionalFormat.*;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;

public class ConditionalFormatTest {

    @Test
    public void quotesInTextAreDoubled() {
        Style s = new Style();
        String v = "say \"hi\"", q = "\"say \"\"hi\"\"\"";
        assertEquals(conditionWhenValueIsEqual(s, v).getRawCondition(), "cell-content()=" + q);
        assertEquals(conditionWhenValueIsNotEqual(s, v).getRawCondition(), "cell-content()!=" + q);
        assertEquals(conditionWhenTextContains(s, v).getRawCondition(), "contains(cell-content()," + q + ")");
        assertEquals(conditionWhenTextDoesNotContain(s, v).getRawCondition(), "not(contains(cell-content()," + q + "))");
        assertEquals(conditionWhenTextStartsWith(s, v).getRawCondition(), "starts-with(cell-content()," + q + ")");
        assertEquals(conditionWhenTextEndsWith(s, v).getRawCondition(), "ends-with(cell-content()," + q + ")");
        assertThrows(NullPointerException.class, () -> conditionWhenTextEndsWith(s, null));
    }
}
