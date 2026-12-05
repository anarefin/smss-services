package com.smss.chassis.api;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.ProblemCodes;
import org.junit.jupiter.api.Test;

/** smss-chassis#03 AC 5: an update with a stale If-Match version is rejected with a stable code (§18.1). */
class IfMatchTest {

    @Test
    void CH03_staleIfMatchVersionIsRejectedWithVersionConflict() {
        ApiProblemException e = assertThrows(ApiProblemException.class, () -> IfMatch.check("\"3\"", 4));
        assertEquals(ProblemCodes.VERSION_CONFLICT, e.problem().code());
        assertEquals(412, e.problem().status());
    }

    @Test
    void CH03_currentIfMatchVersionPasses() {
        assertDoesNotThrow(() -> IfMatch.check("\"4\"", 4));
        assertDoesNotThrow(() -> IfMatch.check("W/\"4\"", 4));
        assertDoesNotThrow(() -> IfMatch.check("4", 4));
        assertEquals(7L, IfMatch.version(" \"7\" "));
    }

    @Test
    void CH03_missingIfMatchIsRejectedWithIfMatchRequired() {
        for (String missing : new String[] {null, "", "  "}) {
            ApiProblemException e = assertThrows(ApiProblemException.class, () -> IfMatch.check(missing, 1));
            assertEquals(ProblemCodes.IF_MATCH_REQUIRED, e.problem().code());
            assertEquals(428, e.problem().status());
        }
    }

    @Test
    void CH03_malformedIfMatchIsRejectedAsValidationFailure() {
        for (String bad : new String[] {"*", "\"abc\"", "\"-1\"", "\"1\", \"2\"", "\"99999999999999999999\""}) {
            ApiProblemException e = assertThrows(ApiProblemException.class, () -> IfMatch.version(bad), bad);
            assertEquals(ProblemCodes.VALIDATION_FAILED, e.problem().code());
            assertEquals(400, e.problem().status());
        }
    }

    @Test
    void CH03_etagCarriesTheVersionForTheNextIfMatch() {
        assertEquals("\"5\"", IfMatch.etag(5));
        assertEquals(5L, IfMatch.version(IfMatch.etag(5)));
    }
}
