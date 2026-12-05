package com.smss.loanmath.capital;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;

/**
 * §15.8 input: balance-sheet figures for the liquid assets ratio.
 *
 * @param cash cash
 * @param bankBalances bank balances excluding the segregated collateral account
 * @param segregatedCollateralAccount segregated collateral account balance; never counted
 * @param eligibleTreasuryBillsAndBonds eligible T-bills and bonds
 * @param totalAssets total assets (includes the liquid assets and the segregated collateral account)
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#10")
public record LiquidityRequest(
        Amount cash,
        Amount bankBalances,
        Amount segregatedCollateralAccount,
        Amount eligibleTreasuryBillsAndBonds,
        Amount totalAssets) {
}
