package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.audit.AuditEntry;
import com.smss.chassis.internal.PolicyMasker;
import com.smss.chassis.internal.Unimplemented;
import java.util.Map;

/**
 * Role-based masking of personal data (FR-SHR-091): field officers see full phone only for their own
 * portfolio; sector analysts never see personal data. Who sees what is the {@link MaskingPolicy}
 * (configuration); responses are masked by {@link PersonalDataModule}, audit records by
 * {@link #maskAudit} and log arguments by {@link #loggable}, all with the same rules.
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#14")
public interface Masker {

    /** What a {@link MaskingAccess#REDACTED} value (or a masked value with no visible suffix) becomes. */
    String REDACTED = "****";

    /** {@code value} as {@code viewer} may see it: unchanged or masked; {@code null} stays {@code null}. */
    String apply(PersonalDataKind kind, String value, Viewer viewer);

    /** Masker applying {@code policy}. */
    static Masker of(MaskingPolicy policy) {
        return new PolicyMasker(policy);
    }

    /**
     * Log argument that prints {@code value} as {@link Viewer#NOBODY} may see it, for example
     * {@code log.info("SMS to {}", masker.loggable(PHONE, phone))}: logs never carry more than a caller
     * without any role would see.
     */
    default Object loggable(PersonalDataKind kind, String value) {
        String masked = apply(kind, value, Viewer.NOBODY);
        return new Object() {
            @Override
            public String toString() {
                return String.valueOf(masked);
            }
        };
    }

    /**
     * {@code entry} with the {@code before} and {@code after} values of {@code personalFields} (field name
     * to kind) masked as {@link Viewer#NOBODY} may see them, before it is written to the audit outbox.
     */
    default AuditEntry maskAudit(AuditEntry entry, Map<String, PersonalDataKind> personalFields) {
        return new AuditEntry(entry.action(), entry.entityType(), entry.entityId(),
                PolicyMasker.maskValues(this, entry.before(), personalFields),
                PolicyMasker.maskValues(this, entry.after(), personalFields),
                entry.ipOrDevice());
    }

    /** Placeholder kept for 0.1.0 callers: every call throws NotYetImplementedException. Use {@link #of}. */
    static Masker unimplemented() {
        return Unimplemented.of(Masker.class, "masking", "smss-chassis#14");
    }
}
