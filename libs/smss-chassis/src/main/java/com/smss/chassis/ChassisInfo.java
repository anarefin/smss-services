package com.smss.chassis;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/** Version of the chassis artifact on the classpath. */
@Api(stability = Stability.STABLE, since = "0.1.0")
public final class ChassisInfo {

    private static final String VERSION = load();

    private ChassisInfo() {
    }

    /** Semantic version of this artifact, for example "0.1.0". */
    public static String version() {
        return VERSION;
    }

    private static String load() {
        try (InputStream in = ChassisInfo.class.getResourceAsStream("/META-INF/smss-chassis.properties")) {
            if (in == null) {
                throw new IllegalStateException("META-INF/smss-chassis.properties missing from the smss-chassis jar");
            }
            Properties p = new Properties();
            p.load(in);
            return p.getProperty("version");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
