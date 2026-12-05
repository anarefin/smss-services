package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.auth.CallerIdentities;
import com.smss.chassis.auth.CallerIdentity;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.BeanDescription;
import tools.jackson.databind.PropertyName;
import tools.jackson.databind.SerializationConfig;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.BeanPropertyWriter;
import tools.jackson.databind.ser.ValueSerializerModifier;

/**
 * Jackson 3 module that masks every {@link PersonalData} field for the caller of the current request
 * (FR-SHR-091): the caller's roles come from its verified token ({@link CallerIdentities#current()}),
 * own portfolio from {@link PortfolioMembership} applied to the record holding the field, and what each
 * role sees from the {@link MaskingPolicy} behind the {@link Masker}. Without a caller the record is
 * masked as for {@link Viewer#NOBODY}.
 *
 * <p>In a Spring Boot service register it as a bean, next to {@code SmssJsonModule}:
 * {@code @Bean PersonalDataModule personalDataModule() { return new PersonalDataModule(
 * Masker.of(MaskingPolicy.load()), PortfolioMembership.byOfficer()); }}. Use
 * {@link #forRecords(Masker)} on a separate mapper to turn DTOs into audit {@code before/after} values or
 * log text with the same masking.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#14")
public final class PersonalDataModule extends SimpleModule {

    private static final long serialVersionUID = 1L;

    /** Masks for the current request's caller ({@link CallerIdentities#current()}). */
    public PersonalDataModule(Masker masker, PortfolioMembership portfolio) {
        this(masker, portfolio, CallerIdentities::current);
    }

    /** Masks for the caller {@code caller} supplies at serialisation time. */
    public PersonalDataModule(Masker masker, PortfolioMembership portfolio,
            Supplier<Optional<CallerIdentity>> caller) {
        this(masker, record -> {
            Objects.requireNonNull(portfolio, "portfolio");
            return caller.get().map(c -> Viewer.of(c, portfolio.isOwnPortfolio(c, record))).orElse(Viewer.NOBODY);
        });
    }

    private PersonalDataModule(Masker masker, Function<Object, Viewer> viewers) {
        super("smss-chassis-personal-data");
        Objects.requireNonNull(masker, "masker");
        setSerializerModifier(new Modifier(masker, viewers));
    }

    /** Masks every record as for {@link Viewer#NOBODY}: for audit records and logs. */
    public static PersonalDataModule forRecords(Masker masker) {
        return new PersonalDataModule(masker, record -> Viewer.NOBODY);
    }

    private static final class Modifier extends ValueSerializerModifier {
        private static final long serialVersionUID = 1L;
        private final transient Masker masker;
        private final transient Function<Object, Viewer> viewers;

        Modifier(Masker masker, Function<Object, Viewer> viewers) {
            this.masker = masker;
            this.viewers = viewers;
        }

        @Override
        public List<BeanPropertyWriter> changeProperties(SerializationConfig config,
                BeanDescription.Supplier beanDesc, List<BeanPropertyWriter> properties) {
            List<BeanPropertyWriter> out = new ArrayList<>(properties.size());
            for (BeanPropertyWriter w : properties) {
                PersonalData pd = w.getAnnotation(PersonalData.class);
                out.add(pd == null ? w : new MaskingWriter(w, pd.value(), masker, viewers));
            }
            return out;
        }
    }

    private static final class MaskingWriter extends BeanPropertyWriter {
        private static final long serialVersionUID = 1L;
        private final PersonalDataKind kind;
        private final transient Masker masker;
        private final transient Function<Object, Viewer> viewers;

        MaskingWriter(BeanPropertyWriter base, PersonalDataKind kind, Masker masker, Function<Object, Viewer> viewers) {
            super(base);
            this.kind = kind;
            this.masker = masker;
            this.viewers = viewers;
        }

        @Override
        protected BeanPropertyWriter _new(PropertyName newName) {
            return new MaskingWriter(super._new(newName), kind, masker, viewers);
        }

        /** Masked text, or {@code null} when the value may be written as is. */
        private String masked(Object bean) throws Exception {
            Object value = get(bean);
            if (value == null) {
                return null;
            }
            String raw = value.toString();
            String shown = masker.apply(kind, raw, viewers.apply(bean));
            return raw.equals(shown) ? null : shown;
        }

        @Override
        public void serializeAsProperty(Object bean, JsonGenerator g, SerializationContext ctxt) throws Exception {
            String masked = masked(bean);
            if (masked == null) {
                super.serializeAsProperty(bean, g, ctxt);
            } else {
                g.writeName(_name);
                g.writeString(masked);
            }
        }

        @Override
        public void serializeAsElement(Object bean, JsonGenerator g, SerializationContext ctxt) throws Exception {
            String masked = masked(bean);
            if (masked == null) {
                super.serializeAsElement(bean, g, ctxt);
            } else {
                g.writeString(masked);
            }
        }
    }
}
