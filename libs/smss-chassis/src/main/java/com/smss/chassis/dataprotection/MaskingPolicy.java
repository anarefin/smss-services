package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Who sees which personal data in full (FR-SHR-091). The rules are configuration, not code: a
 * service changes them in a properties file, never in Java.
 *
 * <p>Keys:
 * <ul>
 *   <li>{@code default} — {@link MaskingAccess} for any role and kind without a rule</li>
 *   <li>{@code never-roles} — comma-separated roles that never see personal data: every kind is
 *       {@link MaskingAccess#REDACTED} for a caller holding one of them, whatever its other roles grant</li>
 *   <li>{@code role.<role>.<KIND>} — access of a Keycloak realm role to one {@link PersonalDataKind};
 *       {@code role.<role>.*} for every kind without its own rule</li>
 *   <li>{@code visible-suffix.<KIND>} — characters left visible at the end of a {@link MaskingAccess#MASKED}
 *       value (0 to {@value #MAX_VISIBLE_SUFFIX}); 0 masks the value as {@link Masker#REDACTED}</li>
 * </ul>
 * A caller with several roles gets the most permissive access among them (after own-portfolio is
 * applied), unless one of them is a never-role.
 *
 * <p>{@link #load()} reads the chassis defaults ({@value #DEFAULTS_RESOURCE}: field officers see the
 * full phone of their own portfolio only, sector analysts never see personal data, everything else
 * masked) and then the service's own {@value #SERVICE_RESOURCE}, whose keys replace the defaults.
 * Unknown keys or values fail fast with {@link IllegalArgumentException}.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#14")
public final class MaskingPolicy {

    /** Chassis default policy on the classpath. */
    public static final String DEFAULTS_RESOURCE = "com/smss/chassis/dataprotection/masking-policy.properties";

    /** Optional service policy on the service's classpath ({@code src/main/resources/smss/masking-policy.properties}). */
    public static final String SERVICE_RESOURCE = "smss/masking-policy.properties";

    /** Largest {@code visible-suffix} a policy may set. */
    public static final int MAX_VISIBLE_SUFFIX = 4;

    private final MaskingAccess defaultAccess;
    private final Set<String> neverRoles;
    private final Map<String, Map<PersonalDataKind, MaskingAccess>> roleRules;
    private final Map<String, MaskingAccess> roleWildcards;
    private final Map<PersonalDataKind, Integer> visibleSuffix;
    private final Map<String, String> source;

    private MaskingPolicy(Map<String, String> properties) {
        Map<String, String> props = new LinkedHashMap<>();
        properties.forEach((k, v) -> props.put(Objects.requireNonNull(k, "key").strip(),
                Objects.requireNonNull(v, "value for " + k).strip()));
        MaskingAccess dflt = MaskingAccess.MASKED;
        Set<String> never = Set.of();
        Map<String, Map<PersonalDataKind, MaskingAccess>> rules = new HashMap<>();
        Map<String, MaskingAccess> wildcards = new HashMap<>();
        Map<PersonalDataKind, Integer> suffix = new EnumMap<>(PersonalDataKind.class);
        for (Map.Entry<String, String> e : props.entrySet()) {
            String key = e.getKey();
            String value = e.getValue();
            if (key.equals("default")) {
                dflt = access(key, value);
            } else if (key.equals("never-roles")) {
                never = Arrays.stream(value.split(",")).map(String::strip).filter(s -> !s.isEmpty())
                        .collect(Collectors.toUnmodifiableSet());
            } else if (key.startsWith("role.")) {
                int dot = key.lastIndexOf('.');
                String role = dot > 5 ? key.substring(5, dot) : "";
                String kind = key.substring(dot + 1);
                if (role.isBlank()) {
                    throw new IllegalArgumentException("masking policy key without a role: " + key);
                }
                if (kind.equals("*")) {
                    wildcards.put(role, access(key, value));
                } else {
                    rules.computeIfAbsent(role, r -> new EnumMap<>(PersonalDataKind.class))
                            .put(kind(key, kind), access(key, value));
                }
            } else if (key.startsWith("visible-suffix.")) {
                int n;
                try {
                    n = Integer.parseInt(value);
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("masking policy " + key + " is not a number: " + value);
                }
                if (n < 0 || n > MAX_VISIBLE_SUFFIX) {
                    throw new IllegalArgumentException("masking policy " + key + " must be 0.." + MAX_VISIBLE_SUFFIX);
                }
                suffix.put(kind(key, key.substring("visible-suffix.".length())), n);
            } else {
                throw new IllegalArgumentException("unknown masking policy key: " + key);
            }
        }
        this.defaultAccess = dflt;
        this.neverRoles = never;
        this.roleRules = Map.copyOf(rules);
        this.roleWildcards = Map.copyOf(wildcards);
        this.visibleSuffix = suffix;
        this.source = Map.copyOf(props);
    }

    /** Policy from exactly these properties (no chassis defaults). */
    public static MaskingPolicy of(Map<String, String> properties) {
        return new MaskingPolicy(Objects.requireNonNull(properties, "properties"));
    }

    /** The chassis default policy ({@value #DEFAULTS_RESOURCE}) alone. */
    public static MaskingPolicy defaults() {
        return of(read(MaskingPolicy.class.getClassLoader().getResource(DEFAULTS_RESOURCE), DEFAULTS_RESOURCE));
    }

    /** Chassis defaults overridden by the service's {@value #SERVICE_RESOURCE}, if present. */
    public static MaskingPolicy load() {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        return load(cl == null ? MaskingPolicy.class.getClassLoader() : cl);
    }

    /** As {@link #load()}, reading {@value #SERVICE_RESOURCE} from {@code classLoader}. */
    public static MaskingPolicy load(ClassLoader classLoader) {
        MaskingPolicy policy = defaults();
        URL service = classLoader.getResource(SERVICE_RESOURCE);
        return service == null ? policy : policy.with(read(service, SERVICE_RESOURCE));
    }

    /** This policy with {@code overrides} replacing keys of the same name (for example from Spring properties). */
    public MaskingPolicy with(Map<String, String> overrides) {
        Map<String, String> merged = new LinkedHashMap<>(source);
        merged.putAll(Objects.requireNonNull(overrides, "overrides"));
        return new MaskingPolicy(merged);
    }

    /** Access of a caller with {@code roles} to {@code kind}, before own-portfolio is applied. */
    public MaskingAccess access(Collection<String> roles, PersonalDataKind kind) {
        Objects.requireNonNull(kind, "kind");
        if (roles.stream().anyMatch(neverRoles::contains)) {
            return MaskingAccess.REDACTED;
        }
        MaskingAccess best = null;
        for (String role : roles) {
            Map<PersonalDataKind, MaskingAccess> byKind = roleRules.getOrDefault(role, Map.of());
            MaskingAccess a = byKind.getOrDefault(kind, roleWildcards.get(role));
            if (a != null && (best == null || a.compareTo(best) > 0)) {
                best = a;
            }
        }
        return best == null ? defaultAccess : best;
    }

    /** Access of {@code viewer} to {@code kind}, own-portfolio applied: {@code FULL}, {@code MASKED} or {@code REDACTED}. */
    public MaskingAccess effectiveAccess(Viewer viewer, PersonalDataKind kind) {
        MaskingAccess a = access(viewer.roles(), kind);
        if (a == MaskingAccess.OWN_PORTFOLIO) {
            return viewer.ownPortfolio() ? MaskingAccess.FULL : MaskingAccess.MASKED;
        }
        return a;
    }

    /** Characters left visible at the end of a masked value of {@code kind}. */
    public int visibleSuffix(PersonalDataKind kind) {
        return visibleSuffix.getOrDefault(kind, 0);
    }

    private static MaskingAccess access(String key, String value) {
        try {
            return MaskingAccess.valueOf(value.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("masking policy " + key + ": unknown access " + value
                    + " (one of " + Arrays.toString(MaskingAccess.values()) + ")");
        }
    }

    private static PersonalDataKind kind(String key, String value) {
        try {
            return PersonalDataKind.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("masking policy " + key + ": unknown kind " + value
                    + " (one of " + Arrays.toString(PersonalDataKind.values()) + ")");
        }
    }

    private static Map<String, String> read(URL url, String name) {
        if (url == null) {
            throw new IllegalStateException("masking policy resource missing: " + name);
        }
        Properties p = new Properties();
        try (InputStream in = url.openStream()) {
            p.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read masking policy " + name, e);
        }
        Map<String, String> map = new LinkedHashMap<>();
        p.stringPropertyNames().forEach(k -> map.put(k, p.getProperty(k)));
        return map;
    }

    @Override
    public String toString() {
        return "MaskingPolicy" + new java.util.TreeMap<>(source);
    }
}
