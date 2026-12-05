package com.smss.chassis.internal;

import com.smss.chassis.dataprotection.MaskingPolicy;
import com.smss.chassis.dataprotection.Masker;
import com.smss.chassis.dataprotection.PersonalDataKind;
import com.smss.chassis.dataprotection.Viewer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Not public API. {@link Masker} over a {@link MaskingPolicy} (FR-SHR-091). */
public final class PolicyMasker implements Masker {

    private final MaskingPolicy policy;

    public PolicyMasker(MaskingPolicy policy) {
        this.policy = Objects.requireNonNull(policy, "policy");
    }

    @Override
    public String apply(PersonalDataKind kind, String value, Viewer viewer) {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(viewer, "viewer");
        if (value == null) {
            return null;
        }
        return switch (policy.effectiveAccess(viewer, kind)) {
            case FULL -> value;
            case REDACTED -> REDACTED;
            default -> mask(value, policy.visibleSuffix(kind));
        };
    }

    /**
     * Keeps the last {@code visible} letters/digits and stars every other letter/digit (separators such as
     * {@code +} stay); a value with no more than {@code visible} letters/digits is redacted whole.
     */
    static String mask(String value, int visible) {
        long alnum = value.chars().filter(Character::isLetterOrDigit).count();
        if (visible <= 0 || alnum <= visible) {
            return REDACTED;
        }
        StringBuilder out = new StringBuilder(value.length());
        long hide = alnum - visible;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isLetterOrDigit(c) && hide > 0) {
                out.append('*');
                hide--;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** {@code values} with the entries named in {@code personalFields} masked for {@link Viewer#NOBODY}. */
    public static Map<String, Object> maskValues(Masker masker, Map<String, Object> values,
            Map<String, PersonalDataKind> personalFields) {
        Map<String, Object> out = new LinkedHashMap<>(values);
        personalFields.forEach((field, kind) -> {
            Object v = out.get(field);
            if (v != null) {
                out.put(field, masker.apply(kind, v.toString(), Viewer.NOBODY));
            }
        });
        return out;
    }

    @Override
    public String toString() {
        return "PolicyMasker[" + policy + "]";
    }
}
