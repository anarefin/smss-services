package com.smss.chassis.money;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.math.BigDecimal;

/**
 * JPA mapping of {@link Money} to a NUMERIC(18,2) column, applied automatically to every {@code Money}
 * attribute of an entity the persistence unit scans (Spring Boot scans the chassis package when the
 * service adds {@code com.smss.chassis.money} to its entity scan, or lists this class as managed).
 * Declare the column {@code @Column(precision = 18, scale = 2)} and create it as {@code NUMERIC(18,2)}
 * in Flyway. Values read back are exact: a stored value with more than two decimals or more than 16
 * integer digits is refused with {@link ArithmeticException} rather than rounded. {@code null} maps to
 * SQL NULL both ways.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#07")
@Converter(autoApply = true)
public final class MoneyConverter implements AttributeConverter<Money, BigDecimal> {

    @Override
    public BigDecimal convertToDatabaseColumn(Money attribute) {
        return attribute == null ? null : attribute.amount();
    }

    @Override
    public Money convertToEntityAttribute(BigDecimal dbData) {
        return dbData == null ? null : Money.of(dbData);
    }
}
