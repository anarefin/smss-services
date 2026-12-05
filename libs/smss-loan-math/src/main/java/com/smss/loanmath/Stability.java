package com.smss.loanmath;

/** Stability level of a public API type (see {@link Api}). */
@Api(stability = Stability.STABLE, since = "0.1.0")
public enum Stability {

    /** Implemented; signatures change only in a new MAJOR version. */
    STABLE,

    /**
     * Entry point and its request/result shapes are published so callers can code against them, but
     * the calculation has not landed: every call throws {@link NotYetImplementedException} naming the
     * delivering ticket. The shapes may still change in the MINOR release that implements them
     * (no caller can depend on a result that was never returned); from then on they are STABLE.
     */
    UNIMPLEMENTED
}
