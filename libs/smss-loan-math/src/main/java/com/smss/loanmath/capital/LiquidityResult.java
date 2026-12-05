package com.smss.loanmath.capital;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.util.List;

/**
 * §15.8 output.
 *
 * @param liquidAssets cash + bank balances + eligible T-bills and bonds
 * @param totalAssets total assets
 * @param liquidAssetsRatio liquidAssets ÷ totalAssets as a decimal fraction, half-up to 6 decimals; 0.000000 when
 *        total assets are zero
 * @param parametersUsed the rule values the result was calculated with (none: the ratio takes no rule value)
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#10")
public record LiquidityResult(
        Amount liquidAssets,
        Amount totalAssets,
        BigDecimal liquidAssetsRatio,
        List<RuleValue<?>> parametersUsed) {

    public LiquidityResult {
        parametersUsed = List.copyOf(parametersUsed);
    }
}
