package io.github.docweavekit.pdf;

import java.awt.Color;
import java.util.*;
import java.util.function.Consumer;

/** Immutable partial override. Unspecified properties inherit from earlier styles. */
public final class TextDecoration {
    public enum Pattern { SOLID, DOUBLE, DOTTED, DASHED, WAVY, DASH_DOT }
    final Pattern pattern;
    final Color color;
    final double width,offset,dash,gap,dots,separation,amplitude,wavelength;
    final Map<String,Object> values;
    static final TextDecoration DEFAULT=new Builder().build();

    TextDecoration(Map<String,Object> source) {
        values=Collections.unmodifiableMap(new LinkedHashMap<>(source));
        pattern=(Pattern)source.getOrDefault("pattern",Pattern.SOLID);
        color=(Color)source.get("color");
        width=value("width");
        offset=value("offset");
        dash=value("dash");
        gap=value("gap");
        dots=value("dots");
        separation=value("separation");
        amplitude=value("amplitude");
        wavelength=value("wavelength");
    }
    private double value(String name) { return (Double)values.getOrDefault(name,0d); }
    TextDecoration merge(TextDecoration override) {
        if (this==DEFAULT || override.values.size()==0 && values.isEmpty()) return override;
        Map<String,Object> result=new LinkedHashMap<>(values);
        result.putAll(override.values);
        return new TextDecoration(result);
    }
    public static TextDecoration of(Consumer<Builder> config) {
        Builder b=new Builder();
        config.accept(b);
        return b.build();
    }
    public static final class Builder {
        private final Map<String,Object> values=new LinkedHashMap<>();
        private Builder set(String name,Object value) { values.put(name,value); return this; }
        private Builder dimension(String name,double value) {
            if (Blocks.positive(value)<.001) throw new IllegalArgumentException("Dimension below PDF precision");
            return set(name,value);
        }
        public Builder pattern(Pattern value) { return set("pattern",Objects.requireNonNull(value)); }
        public Builder solid() { return pattern(Pattern.SOLID); }
        public Builder doubleLine() { return pattern(Pattern.DOUBLE); }
        public Builder dotted() { return pattern(Pattern.DOTTED); }
        public Builder dashed() { return pattern(Pattern.DASHED); }
        public Builder wavy() { return pattern(Pattern.WAVY); }
        public Builder dashDot() { return pattern(Pattern.DASH_DOT); }
        public Builder color(String value) { return set("color",Objects.requireNonNull(Styles.color(value))); }
        public Builder width(double value) { return dimension("width",value); }
        public Builder offset(double value) { return set("offset",Blocks.finite(value)); }
        public Builder dashLength(double value) { return dimension("dash",value); }
        public Builder gap(double value) { return dimension("gap",value); }
        public Builder dotSpacing(double value) { return dimension("dots",value); }
        public Builder doubleGap(double value) { return dimension("separation",value); }
        public Builder amplitude(double value) { return dimension("amplitude",value); }
        public Builder wavelength(double value) { return dimension("wavelength",value); }
        public TextDecoration build() { return new TextDecoration(values); }
    }
}
