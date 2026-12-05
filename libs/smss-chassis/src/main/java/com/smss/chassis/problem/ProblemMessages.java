package com.smss.chassis.problem;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.Objects;
import java.util.ResourceBundle;

/**
 * Problem titles and details in the caller's language: English (default) or Kiswahili (§18.1).
 * Messages are looked up by stable code as {@code <CODE>.title} and {@code <CODE>.detail} in
 * properties bundles: first the service's own bundles (constructor arguments, for example
 * {@code "problem-messages"} for {@code problem-messages.properties} and
 * {@code problem-messages_sw.properties} on the service classpath), then the chassis catalogue.
 * Details are {@link MessageFormat} patterns; avoid single quotes in them. A code without a message
 * falls back to REQUEST_REJECTED (4xx) or INTERNAL_ERROR (5xx) text.
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#03")
public final class ProblemMessages {

    /** English, the default language. */
    public static final Locale ENGLISH = Locale.ENGLISH;

    /** Kiswahili. */
    public static final Locale KISWAHILI = Locale.of("sw");

    private static final String CHASSIS_BUNDLE = "com.smss.chassis.problem.messages";
    private static final ResourceBundle.Control NO_FALLBACK =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private final List<String> bundles;

    /** Chassis catalogue, preceded by the given service bundles (base names, highest priority first). */
    public ProblemMessages(String... serviceBundles) {
        List<String> names = new ArrayList<>(List.of(Objects.requireNonNull(serviceBundles, "serviceBundles")));
        names.add(CHASSIS_BUNDLE);
        this.bundles = List.copyOf(names);
    }

    /** The first supported language among the caller's preferences, else {@link #ENGLISH}. */
    public static Locale select(List<Locale> preferred) {
        if (preferred != null) {
            for (Locale l : preferred) {
                if (KISWAHILI.getLanguage().equals(l.getLanguage())) {
                    return KISWAHILI;
                }
                if (ENGLISH.getLanguage().equals(l.getLanguage())) {
                    return ENGLISH;
                }
            }
        }
        return ENGLISH;
    }

    /**
     * Returns {@code problem} with a missing title and detail filled in {@code locale}; given values
     * are kept. {@code detailArgs} fill the detail placeholders.
     */
    public Problem complete(Problem problem, Locale locale, Object... detailArgs) {
        Locale lang = select(List.of(Objects.requireNonNull(locale, "locale")));
        String title = problem.title() != null ? problem.title() : text(problem, "title", lang);
        String detail = problem.detail() != null ? problem.detail()
                : new MessageFormat(text(problem, "detail", lang), lang).format(detailArgs == null ? new Object[0] : detailArgs);
        return new Problem(problem.type(), title, problem.status(), detail, problem.instance(), problem.code(),
                problem.ruleKey(), problem.ruleVersion());
    }

    private String text(Problem problem, String part, Locale lang) {
        String found = lookup(problem.code() + "." + part, lang);
        if (found == null) {
            String generic = problem.status() >= 500 ? ProblemCodes.INTERNAL_ERROR : ProblemCodes.REQUEST_REJECTED;
            found = lookup(generic + "." + part, lang);
        }
        return found;
    }

    private String lookup(String key, Locale lang) {
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        ClassLoader loader = context != null ? context : ProblemMessages.class.getClassLoader();
        for (String name : bundles) {
            try {
                ResourceBundle bundle = ResourceBundle.getBundle(name, lang, loader, NO_FALLBACK);
                if (bundle.containsKey(key)) {
                    return bundle.getString(key);
                }
            } catch (MissingResourceException e) {
                // service bundle not on the classpath: try the next one
            }
        }
        return null;
    }
}
