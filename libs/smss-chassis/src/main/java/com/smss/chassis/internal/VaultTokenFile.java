package com.smss.chassis.internal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Not public API: {@link com.smss.chassis.dataprotection.FieldProtector#vault(java.net.URI, Path)}. A Vault
 * token read from a file ({@code VAULT_TOKEN_FILE}, CHANGE-REQUESTS #11): re-read when the file's
 * modification time or size changes, and on {@link #refresh()} (called after a 403). The token is
 * never logged or put in a message.
 */
public final class VaultTokenFile implements Supplier<String> {

    private final Path file;
    private String token;
    private FileTime modified;
    private long size = -1;

    public VaultTokenFile(Path file) {
        this.file = Objects.requireNonNull(file, "tokenFile");
    }

    @Override
    public synchronized String get() {
        BasicFileAttributes attributes = attributes();
        if (token == null || !attributes.lastModifiedTime().equals(modified) || attributes.size() != size) {
            read(attributes);
        }
        return token;
    }

    /** Re-reads the file now; returns whether the token changed. */
    public synchronized boolean refresh() {
        String before = token;
        read(attributes());
        return !Objects.equals(before, token);
    }

    private BasicFileAttributes attributes() {
        try {
            return Files.readAttributes(file, BasicFileAttributes.class);
        } catch (IOException e) {
            throw new IllegalStateException("Vault token file not readable: " + file, null);
        }
    }

    private void read(BasicFileAttributes attributes) {
        try {
            token = Files.readString(file, StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new IllegalStateException("Vault token file not readable: " + file, null);
        }
        modified = attributes.lastModifiedTime();
        size = attributes.size();
    }

    @Override
    public String toString() {
        return "VaultTokenFile[" + file + "]";
    }
}
