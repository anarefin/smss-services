package com.smss.chassis.api;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.ProblemCodes;
import java.util.List;

/**
 * A list request under §18.1 cursor pagination: {@code ?limit=50&cursor=...}, default 50, max 500.
 * There is no unbounded mode: a limit outside 1..500 cannot be built and is refused with 400
 * INVALID_PAGINATION. Query {@link #fetchSize()} rows (limit + 1) and build the response with
 * {@link CursorPage#of}.
 *
 * @param limit  page size, 1..{@value #MAX_LIMIT}
 * @param cursor opaque cursor from the previous page's {@code next_cursor}, or {@code null} for the first page
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#03")
public record CursorPageRequest(int limit, String cursor) {

    /** Page size when the caller gives none (§18.1). */
    public static final int DEFAULT_LIMIT = 50;

    /** Largest page a caller may ask for (§18.1). */
    public static final int MAX_LIMIT = 500;

    public CursorPageRequest {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new ApiProblemException(400, ProblemCodes.INVALID_PAGINATION, MAX_LIMIT);
        }
        if (cursor != null && cursor.isBlank()) {
            cursor = null;
        }
    }

    /** From the raw query parameters; a {@code null} limit means {@value #DEFAULT_LIMIT}. */
    public static CursorPageRequest of(Integer limit, String cursor) {
        return new CursorPageRequest(limit == null ? DEFAULT_LIMIT : limit, cursor);
    }

    /** Rows to fetch: one more than the limit, so {@link CursorPage#of} knows whether more exist. */
    public int fetchSize() {
        return limit + 1;
    }

    /** The keyset values in the cursor ({@link Cursors#decode}), or an empty list on the first page. */
    public List<String> cursorValues(int expectedParts) {
        return cursor == null ? List.of() : Cursors.decode(cursor, expectedParts);
    }
}
