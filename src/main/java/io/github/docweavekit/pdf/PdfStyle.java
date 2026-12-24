package io.github.docweavekit.pdf;

import java.util.*;

/** Immutable ordered property overrides, validated at definition time. */
public final class PdfStyle {
    private final Map<String,String> properties;
    private PdfStyle(Map<String,String> values) { properties = Collections.unmodifiableMap(values); }
    public static PdfStyle style() { return new PdfStyle(Collections.emptyMap()); }

    public PdfStyle set(String name, String value) {
        new Styles.Style().set(name,value);
        Map<String,String> copy = new LinkedHashMap<>(properties);
        copy.remove(name);
        copy.put(name,value);
        return new PdfStyle(copy);
    }
    public PdfStyle derive(PdfStyle overrides) {
        PdfStyle result = this;
        for (Map.Entry<String,String> entry : overrides.properties.entrySet())
            result = result.set(entry.getKey(),entry.getValue());
        return result;
    }
    public PdfStyle bold(boolean value) { return set("font-weight",value ? "bold" : "normal"); }
    public PdfStyle wrap(boolean value) { return set("white-space",value ? "normal" : "nowrap"); }
    public PdfStyle color(String value) { return set("color",value); }
    public PdfStyle background(String value) { return set("background",value); }
    public PdfStyle size(double points) { return set("font-size",Double.toString(points)); }
    public PdfStyle font(String family) { return set("font-family",family); }
    void apply(Styles.Style target) { properties.forEach(target::set); }
}
