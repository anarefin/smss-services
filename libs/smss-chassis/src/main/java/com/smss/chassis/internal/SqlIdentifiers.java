package com.smss.chassis.internal;

import java.util.regex.Pattern;

/**
 * Not public API. Validates the PostgreSQL identifiers the chassis writes into SQL (schema, table,
 * role and database names): lower-case, unquoted, at most 63 bytes, so they never need quoting and
 * cannot inject SQL.
 */
public final class SqlIdentifiers {

    private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]{0,62}");

    private SqlIdentifiers() {
    }

    /** Returns {@code value} when it is a safe identifier, else throws {@link IllegalArgumentException}. */
    public static String require(String kind, String value) {
        if (value == null || !IDENTIFIER.matcher(value).matches()) {
            throw new IllegalArgumentException(kind + " must be a lower-case PostgreSQL identifier ([a-z_][a-z0-9_]*, "
                    + "max 63 characters): " + value);
        }
        return value;
    }
}
