package com.smss.loanmath.penalty;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import java.math.BigDecimal;

/**
 * Late penalty rate as a decimal fraction (NUMERIC(9,6): at most 6 decimals, 0 or more) and the
 * period it is stated for. A product value from the rule engine; validated by {@link LatePenalty}.
 *
 * @param value the rate, for example 0.001 (0.1 %) per day
 * @param period per day, or per annum on an actual/365 day count
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public record PenaltyRate(BigDecimal value, PenaltyRatePeriod period) {
}
