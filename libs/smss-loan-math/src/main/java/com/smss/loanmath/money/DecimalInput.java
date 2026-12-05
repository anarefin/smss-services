package com.smss.loanmath.money;

import java.math.BigDecimal;

/** Error-message form of a rejected decimal input: never {@code toPlainString()}, and bounded in length. */
final class DecimalInput {

    private DecimalInput() {
    }

    static String describe(BigDecimal rejected) {
        String s = rejected.toString();
        return s.length() > 40 ? s.substring(0, 40) + "...(" + s.length() + " chars)" : s;
    }
}
