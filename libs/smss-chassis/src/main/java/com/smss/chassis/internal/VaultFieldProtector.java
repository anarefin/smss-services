package com.smss.chassis.internal;

import com.smss.chassis.dataprotection.FieldProtector;
import com.smss.chassis.dataprotection.ProtectedField;
import com.smss.chassis.dataprotection.ProtectedValue;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Not public API: {@link FieldProtector#vault(URI, Supplier)}. Vault transit over its HTTP API
 * (RestClient from the service's classpath). Errors name the operation and HTTP status, never the
 * value, token, ciphertext or Vault's response body.
 */
public final class VaultFieldProtector implements FieldProtector {

    /** KV v2 data path of the shared configuration written by deploy/vault/bootstrap.sh. */
    public static final String CONFIG_PATH = "secret/data/smss/shared/field-encryption";

    private static final Pattern PATH_SEGMENT = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Pattern CIPHERTEXT = Pattern.compile("vault:(v[0-9]{1,9}):[A-Za-z0-9+/=]{1,2048}");
    private static final Pattern NIDA = Pattern.compile("[0-9A-Z]{1,32}");
    private static final Pattern PHONE = Pattern.compile("\\+?[0-9]{4,15}");
    private static final Pattern DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    private static final String PROBE = "smss-key-version-probe";

    private final RestClient http;
    private final Supplier<String> token;
    private final String encryptPath;
    private final String decryptPath;
    private final String rewrapPath;
    private final String hmacPath;

    private VaultFieldProtector(RestClient http, Supplier<String> token, String mount, String encryptionKey,
                                String searchKey) {
        this.http = http;
        this.token = token;
        this.encryptPath = "/v1/" + mount + "/encrypt/" + encryptionKey;
        this.decryptPath = "/v1/" + mount + "/decrypt/" + encryptionKey;
        this.rewrapPath = "/v1/" + mount + "/rewrap/" + encryptionKey;
        this.hmacPath = "/v1/" + mount + "/hmac/" + searchKey;
    }

    /** Reads the key names from {@link #CONFIG_PATH}; fails fast when Vault refuses. */
    public static VaultFieldProtector connect(URI vaultAddress, Supplier<String> token) {
        Objects.requireNonNull(vaultAddress, "vaultAddress");
        Objects.requireNonNull(token, "token");
        RestClient http = RestClient.builder().baseUrl(vaultAddress.toString()).build();
        Map<?, ?> data = map(call(http, token, "read field-encryption config", "/v1/" + CONFIG_PATH, null).get("data"));
        String mount = segment(data, "transit-mount");
        String encryptionKey = segment(data, "encryption-key");
        String searchKey = segment(data, "search-hash-key");
        return new VaultFieldProtector(http, token, mount, encryptionKey, searchKey);
    }

    @Override
    public ProtectedValue protect(ProtectedField field, String plaintext) {
        String normalised = normalise(field, plaintext);
        String ciphertext = encrypt(normalised);
        return new ProtectedValue(ciphertext, hash(field, normalised), version(ciphertext));
    }

    @Override
    public String reveal(ProtectedField field, ProtectedValue value) {
        Objects.requireNonNull(field, "field");
        String ciphertext = checkedCiphertext(value);
        String b64 = text(call(http, token, "decrypt", decryptPath, Map.of("ciphertext", ciphertext)), "plaintext");
        return new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
    }

    @Override
    public String searchHash(ProtectedField field, String plaintext) {
        return hash(field, normalise(field, plaintext));
    }

    @Override
    public ProtectedValue rewrap(ProtectedField field, ProtectedValue value) {
        Objects.requireNonNull(field, "field");
        String ciphertext = checkedCiphertext(value);
        String rewrapped = text(call(http, token, "rewrap", rewrapPath, Map.of("ciphertext", ciphertext)), "ciphertext");
        return new ProtectedValue(rewrapped, value.keyedHash(), version(rewrapped));
    }

    @Override
    public String currentKeyVersion() {
        return version(encrypt(PROBE));
    }

    private String encrypt(String plaintext) {
        String b64 = Base64.getEncoder().encodeToString(plaintext.getBytes(StandardCharsets.UTF_8));
        return text(call(http, token, "encrypt", encryptPath, Map.of("plaintext", b64)), "ciphertext");
    }

    private String hash(ProtectedField field, String normalised) {
        // Domain-separated per field, so equal text under two fields never shares a hash.
        String input = field.name() + ":" + normalised;
        String b64 = Base64.getEncoder().encodeToString(input.getBytes(StandardCharsets.UTF_8));
        return text(call(http, token, "hmac", hmacPath, Map.of("input", b64)), "hmac");
    }

    /** Normalised form of {@code raw}; the length is checked before any other processing. */
    static String normalise(ProtectedField field, String raw) {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(raw, "plaintext");
        if (raw.length() > MAX_INPUT_LENGTH) {
            throw new IllegalArgumentException(field + " value longer than " + MAX_INPUT_LENGTH + " characters");
        }
        String value = switch (field) {
            case NIDA_NUMBER -> strip(raw, " -").toUpperCase(Locale.ROOT);
            case PHONE -> strip(raw, " -.()");
            case DATE_OF_BIRTH -> raw.strip();
        };
        Pattern form = switch (field) {
            case NIDA_NUMBER -> NIDA;
            case PHONE -> PHONE;
            case DATE_OF_BIRTH -> DATE;
        };
        if (!form.matcher(value).matches()) {
            throw new IllegalArgumentException(field + " value is not of the expected form");
        }
        if (field == ProtectedField.DATE_OF_BIRTH) {
            try {
                LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException(field + " value is not a calendar date", null);
            }
        }
        return value;
    }

    private static String strip(String raw, String characters) {
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (characters.indexOf(c) < 0) {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String checkedCiphertext(ProtectedValue value) {
        Objects.requireNonNull(value, "value");
        if (!CIPHERTEXT.matcher(value.ciphertext()).matches()) {
            throw new IllegalArgumentException("not a Vault transit ciphertext");
        }
        return value.ciphertext();
    }

    private static String version(String ciphertext) {
        Matcher m = CIPHERTEXT.matcher(ciphertext);
        if (!m.matches()) {
            throw new IllegalStateException("Vault returned an unexpected ciphertext format");
        }
        return m.group(1);
    }

    private static Map<?, ?> call(RestClient http, Supplier<String> token, String operation, String path,
                                  Map<String, String> body) {
        try {
            return callOnce(http, token, operation, path, body);
        } catch (VaultForbidden e) {
            // A token file may have been rotated since it was last read (CHANGE-REQUESTS #11): re-read, retry once.
            if (token instanceof VaultTokenFile file && file.refresh()) {
                try {
                    return callOnce(http, token, operation, path, body);
                } catch (VaultForbidden again) {
                    throw again.failure;
                }
            }
            throw e.failure;
        }
    }

    /** A 403 from Vault, carrying the exception to throw if a retry does not help. */
    private static final class VaultForbidden extends RuntimeException {
        private final IllegalStateException failure;

        VaultForbidden(IllegalStateException failure) {
            super(null, null, false, false);
            this.failure = failure;
        }
    }

    private static Map<?, ?> callOnce(RestClient http, Supplier<String> token, String operation, String path,
                                      Map<String, String> body) {
        String t = token.get();
        if (t == null || t.isBlank()) {
            throw new IllegalStateException("No Vault token for " + operation);
        }
        try {
            RestClient.RequestHeadersSpec<?> request = body == null
                    ? http.get().uri(path)
                    : http.post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body);
            Map<?, ?> response = request.header("X-Vault-Token", t).accept(MediaType.APPLICATION_JSON)
                    .retrieve().body(Map.class);
            if (response == null) {
                throw new IllegalStateException("Vault " + operation + " returned no body");
            }
            return response;
        } catch (RestClientResponseException e) {
            IllegalStateException failure =
                    new IllegalStateException("Vault " + operation + " failed with HTTP " + e.getStatusCode().value(), null);
            if (e.getStatusCode().value() == 403) {
                throw new VaultForbidden(failure);
            }
            throw failure;
        } catch (RestClientException e) {
            throw new IllegalStateException("Vault " + operation + " failed: " + e.getClass().getSimpleName(), null);
        }
    }

    private static Map<?, ?> map(Object value) {
        if (value instanceof Map<?, ?> m) {
            return m;
        }
        throw new IllegalStateException("Vault response has no data");
    }

    private static String text(Map<?, ?> response, String key) {
        if (map(response.get("data")).get(key) instanceof String s && !s.isEmpty()) {
            return s;
        }
        throw new IllegalStateException("Vault response has no " + key);
    }

    private static String segment(Map<?, ?> data, String key) {
        Object value = map(data.get("data")).get(key);
        if (value instanceof String s && PATH_SEGMENT.matcher(s).matches()) {
            return s;
        }
        throw new IllegalStateException("Vault field-encryption config has no valid " + key);
    }

    @Override
    public String toString() {
        return "VaultFieldProtector[" + encryptPath + ", " + hmacPath + "]";
    }
}
