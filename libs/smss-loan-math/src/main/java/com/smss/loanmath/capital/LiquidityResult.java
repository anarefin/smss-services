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
 * @param liquidAssetsRatio liquidAssets ÷ totalAssets (defined result when total assets are zero)
 * @param parametersUsed the rule values the result was calculated with, for the caller to record rule key and version
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#10")
public record LiquidityResult(
        Amount liquidAssets,
        Amount totalAssets,
        BigDecimal liquidAssetsRatio,
        List<RuleValue<?>> parametersUsed) {

    public LiquidityResult {
        parametersUsed = List.copyOf(parametersUsed);
    }
}
