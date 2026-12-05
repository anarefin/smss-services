package com.smss.chassis.json;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.module.SimpleModule;

/**
 * Jackson 3 module for the §18.1 payload formats, whatever the mapper's date settings:
 * <ul>
 *   <li>{@link Money} as a two-decimal string ({@code "184600.00"}); JSON numbers and more than two
 *       decimals are refused on input, so no amount ever passes through a binary floating point</li>
 *   <li>{@link LocalDate} as ISO-8601 ({@code "2026-12-05"})</li>
 *   <li>{@link Instant}, {@link OffsetDateTime}, {@link ZonedDateTime} as ISO-8601 in UTC with offset
 *       ({@code "2026-12-05T07:30:00Z"})</li>
 * </ul>
 * In a Spring Boot service register it as a bean: {@code @Bean SmssJsonModule smssJsonModule()};
 * Boot adds every {@code JacksonModule} bean to the application's {@code JsonMapper}.
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#03")
public final class SmssJsonModule extends SimpleModule {

    private static final long serialVersionUID = 1L;

    public SmssJsonModule() {
        super("smss-chassis");
        addSerializer(Money.class, new MoneySerializer());
        addDeserializer(Money.class, new MoneyDeserializer());
        addSerializer(LocalDate.class, new FormattedSerializer<>(DateTimeFormatter.ISO_LOCAL_DATE::format));
        addSerializer(Instant.class, new FormattedSerializer<>(DateTimeFormatter.ISO_INSTANT::format));
        addSerializer(OffsetDateTime.class, new FormattedSerializer<OffsetDateTime>(
                t -> DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(t.withOffsetSameInstant(ZoneOffset.UTC))));
        addSerializer(ZonedDateTime.class, new FormattedSerializer<ZonedDateTime>(
                t -> DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(t.toOffsetDateTime().withOffsetSameInstant(ZoneOffset.UTC))));
    }

    private static final class MoneySerializer extends ValueSerializer<Money> {
        @Override
        public void serialize(Money value, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeString(value.toString());
        }
    }

    private static final class MoneyDeserializer extends ValueDeserializer<Money> {
        @Override
        public Money deserialize(JsonParser p, DeserializationContext ctxt) {
            if (p.currentToken() != JsonToken.VALUE_STRING) {
                return (Money) ctxt.handleUnexpectedToken(Money.class, p);
            }
            String text = p.getString();
            try {
                return Money.parse(text.strip());
            } catch (ArithmeticException | NumberFormatException e) {
                throw InvalidFormatException.from(p, "money must be a decimal string with at most two decimals",
                        text, Money.class);
            }
        }
    }

    private static final class FormattedSerializer<T> extends ValueSerializer<T> {
        private final java.util.function.Function<T, String> format;

        FormattedSerializer(java.util.function.Function<T, String> format) {
            this.format = format;
        }

        @Override
        public void serialize(T value, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeString(format.apply(value));
        }
    }
}
