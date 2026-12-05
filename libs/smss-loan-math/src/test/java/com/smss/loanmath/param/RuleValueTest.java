package com.smss.loanmath.param;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.money.Amount;
import org.junit.jupiter.api.Test;

/**
 * smss-loan-math#01 AC 4: regulatory and [Default] values come in from the rule engine with their
 * rule key and version, so a caller can record both on every decision.
 */
class RuleValueTest {

    @Test
    void LM01_ruleValueCarriesKeyVersionAndValue() {
        RuleValue<Amount> unit = RuleValue.of("product.rounding_unit", "3", Amount.of(100));
        assertEquals("product.rounding_unit", unit.ruleKey());
        assertEquals("3", unit.ruleVersion());
        assertEquals(Amount.of(100), unit.value());
    }

    @Test
    void LM01_ruleValueWithoutKeyOrVersionIsRejected() {
        String[][] bad = {{null, "1"}, {" ", "1"}, {"k", null}, {"k", ""}};
        for (String[] b : bad) {
            LoanMathInputException e = assertThrows(LoanMathInputException.class,
                    () -> RuleValue.of(b[0], b[1], Amount.of(1)));
            assertEquals(LoanMathInputException.INVALID_PARAMETER, e.code());
        }
        assertThrows(NullPointerException.class, () -> RuleValue.of("k", "1", null));
    }
}
