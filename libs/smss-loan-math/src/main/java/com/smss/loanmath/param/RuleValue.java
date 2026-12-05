package com.smss.loanmath.param;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import java.util.Objects;

/**
 * A regulatory or [Default] value the caller obtained from the rule engine ({@code POST /evaluate}),
 * with the rule key and version it came from. The library holds no such value itself: every
 * rounding unit, tolerance, band, provision rate, materiality or minimum arrives as a RuleValue, and
 * every result echoes the RuleValues it used ({@code parametersUsed()}) so the caller can record
 * rule key and version on the decision.
 *
 * @param <T> the value type, for example {@code Amount} for a rounding unit
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public record RuleValue<T>(String ruleKey, String ruleVersion, T value) {

    public RuleValue {
        if (ruleKey == null || ruleKey.isBlank()) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER, "rule key is required");
        }
        if (ruleVersion == null || ruleVersion.isBlank()) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "rule version is required for rule " + ruleKey);
        }
        Objects.requireNonNull(value, "value of rule " + ruleKey);
    }

    public static <T> RuleValue<T> of(String ruleKey, String ruleVersion, T value) {
        return new RuleValue<>(ruleKey, ruleVersion, value);
    }
}
