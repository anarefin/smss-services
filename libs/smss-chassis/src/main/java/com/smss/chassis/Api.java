package com.smss.chassis;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a type as part of the smss-chassis public API and states its stability.
 * Every public type outside {@code com.smss.chassis.internal} carries it; the list is in
 * {@code libs/smss-chassis/contracts/public-api.md}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Api(stability = Stability.STABLE, since = "0.1.0")
public @interface Api {

    /** How far a caller can rely on this type. */
    Stability stability();

    /** First chassis version that shipped the type. */
    String since();

    /** Ticket that delivers the behaviour, for {@link Stability#UNIMPLEMENTED} types. */
    String ticket() default "";
}
