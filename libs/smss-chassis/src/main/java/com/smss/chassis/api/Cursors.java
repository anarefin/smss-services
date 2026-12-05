package com.smss.chassis.api;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.ProblemCodes;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Objects;

/**
 * Opaque keyset cursors: the sort-key values of the last row of a page, base64url encoded. A cursor
 * grants nothing: the next query still runs under the caller's tenant (RLS). Unreadable cursors are
 * refused with 400 INVALID_PAGINATION.
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#03")
public final class Cursors {

    private static final String SEPARATOR = "\u001f";

    private Cursors() {
    }

    /** Encodes the keyset values (for example the sort timestamp and the id) of the last row. */
    public static String encode(String... values) {
        Objects.requireNonNull(values, "values");
        if (values.length == 0) {
            throw new IllegalArgumentException("a cursor needs at least one value");
        }
        for (String v : values) {
            if (Objects.requireNonNull(v, "cursor value").contains(SEPARATOR)) {
                throw new IllegalArgumentException("cursor value contains the unit separator");
            }
        }
        byte[] raw = String.join(SEPARATOR, values).getBytes(StandardCharsets.UTF_8);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    /** Decodes a cursor made by {@link #encode} with exactly {@code expectedParts} values. */
    public static List<String> decode(String cursor, int expectedParts) {
        if (cursor == null || cursor.isEmpty()) {
            throw invalid();
        }
        String raw;
        try {
            raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
        List<String> parts = Arrays.asList(raw.split(SEPARATOR, -1));
        if (parts.size() != expectedParts) {
            throw invalid();
        }
        return List.copyOf(parts);
    }

    private static ApiProblemException invalid() {
        return new ApiProblemException(400, ProblemCodes.INVALID_PAGINATION, CursorPageRequest.MAX_LIMIT);
    }
}
