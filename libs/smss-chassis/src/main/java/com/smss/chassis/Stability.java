package com.smss.chassis;

/** Stability level of a public API type (see {@link Api}). */
@Api(stability = Stability.STABLE, since = "0.1.0")
public enum Stability {

    /** Implemented; signatures change only in a new MAJOR version. */
    STABLE,

    /** Implemented; members may still be added, existing signatures change only in a new MAJOR version. */
    INCUBATING,

    /**
     * Signatures are fixed so services can compile and wire against them, but the behaviour has not
     * landed: every call throws {@link NotYetImplementedException} naming the delivering ticket.
     */
    UNIMPLEMENTED
}
