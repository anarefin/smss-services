package com.smss.chassis.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * One page of a list response (§18.1). Wire form: {@code {"items": [...], "next_cursor": "..."}};
 * {@code next_cursor} is {@code null} on the last page.
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#03")
public record CursorPage<T>(
        List<T> items,
        @JsonProperty("next_cursor") String nextCursor) {

    public CursorPage {
        items = List.copyOf(Objects.requireNonNull(items, "items"));
    }

    /**
     * Builds the page from rows fetched with {@link CursorPageRequest#fetchSize()} (limit + 1, in keyset
     * order). Keeps at most {@code limit} rows; when more were fetched, the next cursor is
     * {@code cursorOf} the last row kept (usually {@code Cursors.encode(sortKey, id)}).
     */
    public static <T> CursorPage<T> of(List<T> fetched, CursorPageRequest request, Function<? super T, String> cursorOf) {
        Objects.requireNonNull(fetched, "fetched");
        Objects.requireNonNull(cursorOf, "cursorOf");
        if (fetched.size() <= request.limit()) {
            return new CursorPage<>(fetched, null);
        }
        List<T> page = fetched.subList(0, request.limit());
        return new CursorPage<>(page, cursorOf.apply(page.getLast()));
    }

    /** Whether another page exists. */
    public boolean hasMore() {
        return nextCursor != null;
    }
}
