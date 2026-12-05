package com.smss.chassis.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.ProblemCodes;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** smss-chassis#03 AC 4: cursor pagination (§18.1) rejects limit above 500 and has no unbounded mode. */
class CursorPaginationTest {

    @Test
    void CH03_limitDefaultsToFifty() {
        CursorPageRequest req = CursorPageRequest.of(null, null);
        assertEquals(50, req.limit());
        assertNull(req.cursor());
        assertEquals(51, req.fetchSize());
    }

    @Test
    void CH03_limitAboveFiveHundredIsRejectedWithStableCode() {
        assertEquals(500, CursorPageRequest.of(500, null).limit());
        ApiProblemException e = assertThrows(ApiProblemException.class, () -> CursorPageRequest.of(501, null));
        assertEquals(ProblemCodes.INVALID_PAGINATION, e.problem().code());
        assertEquals(400, e.problem().status());
    }

    @Test
    void CH03_noUnboundedMode() {
        for (int bad : new int[] {0, -1, Integer.MAX_VALUE}) {
            assertThrows(ApiProblemException.class, () -> CursorPageRequest.of(bad, null), "limit " + bad);
            assertThrows(ApiProblemException.class, () -> new CursorPageRequest(bad, null), "limit " + bad);
        }
    }

    @Test
    void CH03_pageFromLimitPlusOneRowsCarriesNextCursorOnlyWhenMoreExist() {
        CursorPageRequest req = CursorPageRequest.of(2, null);
        CursorPage<Integer> first = CursorPage.of(List.of(1, 2, 3), req, i -> Cursors.encode(String.valueOf(i)));
        assertEquals(List.of(1, 2), first.items());
        assertTrue(first.hasMore());
        assertEquals(List.of("2"), Cursors.decode(first.nextCursor(), 1));

        CursorPage<Integer> last = CursorPage.of(List.of(3), req, i -> Cursors.encode(String.valueOf(i)));
        assertEquals(List.of(3), last.items());
        assertFalse(last.hasMore());
        assertNull(last.nextCursor());
    }

    @Test
    void CH03_pageNeverReturnsMoreThanTheLimit() {
        CursorPageRequest req = CursorPageRequest.of(500, null);
        List<Integer> rows = IntStream.range(0, 2000).boxed().toList();
        assertEquals(500, CursorPage.of(rows, req, String::valueOf).items().size());
    }

    @Test
    void CH03_cursorRoundTripsKeysetValuesAndRejectsGarbage() {
        String c = Cursors.encode("2026-12-05T07:00:00Z", "0193f1c2-aaaa");
        assertEquals(List.of("2026-12-05T07:00:00Z", "0193f1c2-aaaa"), Cursors.decode(c, 2));
        assertEquals(List.of("x"), CursorPageRequest.of(10, Cursors.encode("x")).cursorValues(1));

        for (String bad : new String[] {"!!not-base64!!", Cursors.encode("only-one"), ""}) {
            ApiProblemException e = assertThrows(ApiProblemException.class, () -> Cursors.decode(bad, 2), bad);
            assertEquals(ProblemCodes.INVALID_PAGINATION, e.problem().code());
        }
    }
}
