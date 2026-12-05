package com.smss.chassis.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.auth.CallerIdentity;
import com.smss.chassis.problem.ApiProblemException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** FR-PLT-010, §18.1: the tenant comes from the token only; a different mfi_id in path or body is rejected. */
class TenantResolverTest {

    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-00000000000a");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-00000000000b");

    private static CallerIdentity token(UUID mfiId) {
        return new CallerIdentity("user-1", "web-workspace", Set.of("loan-officer"), mfiId);
    }

    private final TenantResolver resolver = new TenantResolver(TenantDirectory.pooled());

    @Test
    void FR_PLT_010_tenantIsReadFromTheTokenOnly() {
        UUID seen = resolver.callAs(token(MFI_A), TenantContext::require);
        assertEquals(MFI_A, seen);
        assertTrue(TenantContext.current().isEmpty(), "the tenant does not outlive the request");

        AtomicReference<UUID> inRun = new AtomicReference<>();
        resolver.runAs(token(MFI_B), () -> inRun.set(TenantContext.require()));
        assertEquals(MFI_B, inRun.get());
        assertEquals(TenancyLevel.POOLED, resolver.resolve(token(MFI_A)).level());
    }

    @Test
    void FR_PLT_010_mfiIdInPathOrBodyThatDiffersFromTheTokenIsRejected() {
        ApiProblemException e = assertThrows(ApiProblemException.class,
                () -> resolver.runAs(token(MFI_A), () -> TenantResolver.requireMatchesToken(MFI_B)));
        assertEquals(TenantResolver.TENANT_MISMATCH, e.problem().code());
        assertEquals(403, e.problem().status());
        assertFalse(e.problem().detail().contains(MFI_B.toString()), "the error does not echo the other MFI");
    }

    @Test
    void FR_PLT_010_matchingOrAbsentMfiIdInPathOrBodyIsAccepted() {
        resolver.runAs(token(MFI_A), () -> {
            TenantResolver.requireMatchesToken(MFI_A);
            TenantResolver.requireMatchesToken(null);
        });
    }

    @Test
    void FR_PLT_010_mfiIdInPathOrBodyWithoutTenantContextIsRejected() {
        assertThrows(MissingTenantException.class, () -> TenantResolver.requireMatchesToken(MFI_A));
    }

    @Test
    void FR_PLT_010_tokenWithoutTenantOrWithUnknownTenantGetsNoContext() {
        assertThrows(MissingTenantException.class, () -> resolver.callAs(token(null), TenantContext::require));

        TenantResolver strict = new TenantResolver(mfi -> Optional.empty());
        ApiProblemException e = assertThrows(ApiProblemException.class,
                () -> strict.callAs(token(MFI_A), TenantContext::require));
        assertEquals(TenantResolver.TENANT_UNKNOWN, e.problem().code());
        assertEquals(403, e.problem().status());
        assertTrue(TenantContext.current().isEmpty());
        assertThrows(NullPointerException.class, () -> new TenantResolver(null));
    }
}
