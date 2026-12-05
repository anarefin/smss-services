package com.smss.loanmath;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.Properties;

/** Version of the smss-loan-math artifact on the classpath, and where its golden vectors live. */
@Api(stability = Stability.STABLE, since = "0.1.0")
public final class LoanMathInfo {

    /** Classpath location of the golden-vector bundle shipped inside the jar. */
    public static final String GOLDEN_VECTORS_RESOURCE = "/META-INF/smss-loan-math/golden-vectors.json";

    /** Classpath location of the JSON Schema of the golden-vector bundle. */
    public static final String GOLDEN_VECTORS_SCHEMA_RESOURCE = "/META-INF/smss-loan-math/golden-vectors.schema.json";

    private static final String VERSION = load();

    private LoanMathInfo() {
    }

    /** Semantic version of this artifact, for example "0.1.0". Callers record it with each result. */
    public static String version() {
        return VERSION;
    }

    private static String load() {
        try (InputStream in = Objects.requireNonNull(
                LoanMathInfo.class.getResourceAsStream("/META-INF/smss-loan-math.properties"),
                "META-INF/smss-loan-math.properties missing from the smss-loan-math jar")) {
            Properties p = new Properties();
            p.load(in);
            return p.getProperty("version");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
