package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.SqlIdentifiers;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Set;
import java.util.TreeSet;

/**
 * Tables that hold no single MFI's data (decision proposal G1, FR-PLT-014): declared here they have
 * no {@code mfi_id}, every tenant may read them and only the owning service's platform role may write
 * them (see {@link TenantDataSource#globalTableMigrationSql}). Every other table must be tenant-scoped;
 * the RLS test harness fails any table that is neither.
 *
 * <p>A service declares its global tables in {@value #RESOURCE} (one {@code schema.table} per line,
 * {@code #} starts a comment) and loads them with {@link #fromClasspath()}, or builds the registry
 * with {@link #of(String...)}.
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#02")
public final class GlobalTableRegistry {

    /** Classpath resource that lists a service's platform-wide tables. */
    public static final String RESOURCE = "META-INF/smss/global-tables";

    private final Set<String> tables;

    private GlobalTableRegistry(Set<String> tables) {
        this.tables = Collections.unmodifiableSet(tables);
    }

    /** A registry of the given {@code schema.table} names. */
    public static GlobalTableRegistry of(String... qualifiedTables) {
        Set<String> set = new TreeSet<>();
        for (String t : qualifiedTables) {
            set.add(validate(t));
        }
        return new GlobalTableRegistry(set);
    }

    /** Every {@value #RESOURCE} on the context class loader's classpath, merged. */
    public static GlobalTableRegistry fromClasspath() {
        return fromClasspath(Thread.currentThread().getContextClassLoader());
    }

    /** Every {@value #RESOURCE} visible to {@code loader}, merged. */
    public static GlobalTableRegistry fromClasspath(ClassLoader loader) {
        Set<String> set = new TreeSet<>();
        try {
            Enumeration<URL> resources = loader.getResources(RESOURCE);
            while (resources.hasMoreElements()) {
                URL url = resources.nextElement();
                try (BufferedReader in = new BufferedReader(new InputStreamReader(url.openStream(), StandardCharsets.UTF_8))) {
                    in.lines().map(l -> l.replaceFirst("#.*", "").strip()).filter(l -> !l.isEmpty())
                            .forEach(l -> set.add(validate(l)));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + RESOURCE, e);
        }
        return new GlobalTableRegistry(set);
    }

    /** Whether {@code schema.table} is declared platform-wide. */
    public boolean contains(String schema, String table) {
        return tables.contains(schema + "." + table);
    }

    /** The declared {@code schema.table} names, sorted. */
    public Set<String> tables() {
        return tables;
    }

    @Override
    public String toString() {
        return "GlobalTableRegistry" + tables;
    }

    private static String validate(String qualified) {
        int dot = qualified == null ? -1 : qualified.indexOf('.');
        if (dot < 0) {
            throw new IllegalArgumentException("global table must be written schema.table: " + qualified);
        }
        SqlIdentifiers.require("schema", qualified.substring(0, dot));
        SqlIdentifiers.require("table", qualified.substring(dot + 1));
        return qualified;
    }
}
