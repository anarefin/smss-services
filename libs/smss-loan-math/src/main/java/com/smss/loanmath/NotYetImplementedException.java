package com.smss.loanmath;

/**
 * Thrown by every {@link Stability#UNIMPLEMENTED} entry point: the library fails explicitly instead
 * of returning a value it has not calculated.
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public class NotYetImplementedException extends UnsupportedOperationException {

    private static final long serialVersionUID = 1L;

    private final String capability;
    private final String ticket;

    public NotYetImplementedException(String capability, String ticket, String operation) {
        super("smss-loan-math " + LoanMathInfo.version() + ": " + capability + " is not implemented yet ("
                + operation + "); it arrives with " + ticket + ". Upgrade the pinned version when it ships.");
        this.capability = capability;
        this.ticket = ticket;
    }

    /** Capability as listed in public-api.md, for example "15.1 schedule generation". */
    public String capability() {
        return capability;
    }

    /** Ticket that delivers it, for example "smss-loan-math#02". */
    public String ticket() {
        return ticket;
    }
}
