package com.smss.chassis;

/**
 * Thrown by every {@link Stability#UNIMPLEMENTED} entry point: the chassis fails loudly instead of
 * silently doing nothing.
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public class NotYetImplementedException extends UnsupportedOperationException {

    private static final long serialVersionUID = 1L;

    private final String capability;
    private final String ticket;

    public NotYetImplementedException(String capability, String ticket, String operation) {
        super("smss-chassis " + ChassisInfo.version() + ": " + capability + " is not implemented yet ("
                + operation + "); it arrives with " + ticket + ". Upgrade the pinned chassis version when it ships.");
        this.capability = capability;
        this.ticket = ticket;
    }

    /** Capability name as listed in public-api.md, for example "outbox". */
    public String capability() {
        return capability;
    }

    /** Ticket that delivers it, for example "smss-chassis#04". */
    public String ticket() {
        return ticket;
    }
}
