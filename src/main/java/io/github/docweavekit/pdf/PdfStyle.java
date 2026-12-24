package io.github.docweavekit.pdf;

import java.util.*;
import java.util.function.Consumer;

/** Immutable ordered property overrides, validated at definition time. */
public final class PdfStyle {
    private final Map<String, Consumer<Styles.Style>> properties;

    private PdfStyle(Map<String, Consumer<Styles.Style>> values) {
        properties = Collections.unmodifiableMap(values);
    }

    public static PdfStyle style() { return new PdfStyle(Collections.emptyMap()); }

    public PdfStyle set(String name, String value) {
        Consumer<Styles.Style> change = Styles.Style.compile(name, value);
        Map<String, Consumer<Styles.Style>> copy = new LinkedHashMap<>(properties);
        copy.remove(name);
        copy.put(name, change);
        return new PdfStyle(copy);
    }

    public PdfStyle derive(PdfStyle overrides) {
        if (properties.isEmpty()) return Objects.requireNonNull(overrides);
        if (overrides.properties.isEmpty()) return this;
        Map<String, Consumer<Styles.Style>> copy = new LinkedHashMap<>(properties);
        overrides.properties.forEach((key, change) -> {
            copy.remove(key);
            copy.put(key, change);
        });
        return new PdfStyle(copy);
    }

    public static PdfStyle combine(PdfStyle first, PdfStyle... rest) {
        PdfStyle result = Objects.requireNonNull(first);
        for (PdfStyle next : rest) result = result.derive(next);
        return result;
    }

    public PdfStyle justify() { return align("justify"); }
    /** Immutable starting point for a named variant. Chaining never mutates this style. */
    public PdfStyle derive() { return this; }
    public PdfStyle bold() { return bold(true); }
    public PdfStyle italic() { return italic(true); }
    public PdfStyle italic(boolean value) { return set("font-style", value ? "italic" : "normal"); }
    public PdfStyle wrap() { return wrap(true); }
    public PdfStyle noWrap() { return wrap(false); }
    public PdfStyle left() { return align("left"); }
    public PdfStyle center() { return align("center"); }
    public PdfStyle right() { return align("right"); }
    public PdfStyle bold(boolean value) { return set("font-weight",value ? "bold" : "normal"); }
    public PdfStyle wrap(boolean value) { return set("white-space",value ? "normal" : "nowrap"); }
    public PdfStyle color(String value) { return set("color",value); }
    public PdfStyle background(String value) { return set("background",value); }
    public PdfStyle align(String value) { return set("text-align",value); }
    public PdfStyle fontSize(double points) { return size(points); }
    public PdfStyle fontSize(String length) { return set("font-size",length); }
    public PdfStyle size(double points) { return set("font-size",Double.toString(points)); }
    public PdfStyle font(String family) { return set("font-family",family); }
    /** All aliases must be registered. The first face covering each code point wins. */
    public PdfStyle font(String first, String second, String... remaining) {
        StringJoiner names = new StringJoiner(",");
        names.add(Objects.requireNonNull(first)).add(Objects.requireNonNull(second));
        for (String name : remaining) names.add(Objects.requireNonNull(name));
        return font(names.toString());
    }
    void apply(Styles.Style target) { for (Consumer<Styles.Style> change : properties.values()) change.accept(target); }
}
