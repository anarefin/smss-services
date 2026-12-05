package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a response field (record component, field or getter) as personal data of the given kind
 * (FR-SHR-091). {@link PersonalDataModule} masks it for the caller according to the
 * {@link MaskingPolicy}; null stays null. Non-string values are masked through their
 * {@code toString()} (for example a {@code LocalDate} date of birth); a visible value is written as usual.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.RECORD_COMPONENT})
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#14")
public @interface PersonalData {

    /** Kind of personal data the field carries. */
    PersonalDataKind value();
}
