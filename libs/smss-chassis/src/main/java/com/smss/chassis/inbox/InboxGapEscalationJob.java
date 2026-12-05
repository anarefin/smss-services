package com.smss.chassis.inbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Objects;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Sends held events whose gap did not fill in time to the exception queue (§18.3, OI-17): calls
 * {@link OrderedInbox#escalateExpiredGaps()} on {@value #CRON_PROPERTY} (default every minute), without
 * a tenant. Register it as a bean with {@code @EnableScheduling} next to the service's {@link OrderedInbox}.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#10")
public final class InboxGapEscalationJob {

    /** Spring property with the job's cron expression. */
    public static final String CRON_PROPERTY = "smss.inbox.gap.cron";

    private final OrderedInbox inbox;

    public InboxGapEscalationJob(OrderedInbox inbox) {
        this.inbox = Objects.requireNonNull(inbox, "inbox");
    }

    /** Scheduled entry point; returns how many exceptions it raised. */
    @Scheduled(cron = "${" + CRON_PROPERTY + ":0 * * * * *}")
    public int run() {
        return inbox.escalateExpiredGaps();
    }
}
