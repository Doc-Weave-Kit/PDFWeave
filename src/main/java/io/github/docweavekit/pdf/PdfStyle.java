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
        if ("false".equals(value) && ("underline".equals(name) || "strike-through".equals(name)))
            return property(name+".reset",change).property(name,change);
        return property(name,change);
    }

    private PdfStyle property(String name,Consumer<Styles.Style> change) {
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

    public PdfStyle radius(double v) { return radius(v,v,v,v); }
    public PdfStyle radius(String v) { return radius(Blocks.points(v)); }
    public PdfStyle radius(double a,double b,double c,double d) { return radiusTopLeft(a).radiusTopRight(b).radiusBottomRight(c).radiusBottomLeft(d); }
    public PdfStyle radius(String a,String b,String c,String d) { return radius(Blocks.points(a),Blocks.points(b),Blocks.points(c),Blocks.points(d)); }
    public PdfStyle radiusTop(double v) { return radiusTopLeft(v).radiusTopRight(v); }
    public PdfStyle radiusTop(String v) { return radiusTop(Blocks.points(v)); }
    public PdfStyle radiusBottom(double v) { return radiusBottomLeft(v).radiusBottomRight(v); }
    public PdfStyle radiusBottom(String v) { return radiusBottom(Blocks.points(v)); }
    public PdfStyle clip(boolean v) { return property("clip",s->s.clip=v); }
    public PdfStyle radiusTopLeft(double v) { return corner(0,v); }
    public PdfStyle radiusTopLeft(String v) { return radiusTopLeft(Blocks.points(v)); }
    public PdfStyle radiusTopRight(double v) { return corner(1,v); }
    public PdfStyle radiusTopRight(String v) { return radiusTopRight(Blocks.points(v)); }
    public PdfStyle radiusBottomRight(double v) { return corner(2,v); }
    public PdfStyle radiusBottomRight(String v) { return radiusBottomRight(Blocks.points(v)); }
    public PdfStyle radiusBottomLeft(double v) { return corner(3,v); }
    public PdfStyle radiusBottomLeft(String v) { return radiusBottomLeft(Blocks.points(v)); }
    private PdfStyle corner(int index,double value) {
        Blocks.nonnegative(value);
        return property("corner"+index,s->s.corner(index,value));
    }
    public PdfStyle gradient(String top,String bottom) {
        java.awt.Color a=Objects.requireNonNull(Styles.color(top)),b=Objects.requireNonNull(Styles.color(bottom));
        return property("gradient",s->{ s.from=a; s.to=b; });
    }
    public PdfStyle shadow() { return shadow(Shadow.MEDIUM); }
    public PdfStyle shadow(Shadow value) { return property("shadow",s->s.shadow=value); }
    public PdfStyle shadow(Consumer<Shadow.Builder> config) { return shadow(Shadow.of(config)); }
    public PdfStyle noShadow() { return shadow((Shadow)null); }
    public enum BorderStyle { NONE, SOLID, DASHED, DOTTED }
    public PdfStyle border(Blocks.Side side,double width,String color,BorderStyle pattern) {
        String value=Blocks.positive(width)+" "+pattern.name().toLowerCase(Locale.ROOT)+" "+color;
        return set("border-"+side.name().toLowerCase(Locale.ROOT),value);
    }

    public PdfStyle firstLineIndent(double value) { return set("first-line-indent", Double.toString(value)); }
    public PdfStyle hangingIndent(double value) { return set("hanging-indent", Double.toString(value)); }
    public PdfStyle letterSpacing(double value) { return set("letter-spacing", Double.toString(value)); }
    public PdfStyle wordSpacing(double value) { return set("word-spacing", Double.toString(value)); }
    public PdfStyle paragraphGap(double value) { return set("paragraph-gap", Double.toString(value)); }
    public PdfStyle lineHeight(double value) { return set("line-height", Double.toString(value)); }
    public PdfStyle justifyLimit(double value) { return set("justify-limit", Double.toString(value)); }
    private PdfStyle decoration(boolean strike,TextDecoration value) {
        Objects.requireNonNull(value);
        String key=strike ? "strike-through" : "underline";
        PdfStyle result=set(key,"true");
        for (Map.Entry<String,Object> entry:value.values.entrySet()) {
            TextDecoration part=new TextDecoration(Collections.singletonMap(entry.getKey(),entry.getValue()));
            result=result.property(key+"."+entry.getKey(),s->{
                if (strike) s.through=s.through.merge(part);
                else s.under=s.under.merge(part);
            });
        }
        return result;
    }
    public PdfStyle underline(TextDecoration value) { return decoration(false,value); }
    public PdfStyle underline(Consumer<TextDecoration.Builder> value) { return underline(TextDecoration.of(value)); }
    public PdfStyle strikeThrough(TextDecoration value) { return decoration(true,value); }
    public PdfStyle strikeThrough(Consumer<TextDecoration.Builder> value) { return strikeThrough(TextDecoration.of(value)); }
    public PdfStyle underline(boolean value) { return set("underline", Boolean.toString(value)); }
    public PdfStyle underline() { return underline(true); }
    public PdfStyle strikeThrough(boolean value) { return set("strike-through", Boolean.toString(value)); }
    public PdfStyle strikeThrough() { return strikeThrough(true); }
    public PdfStyle justifyLastLine(boolean value) { return set("justify-last-line", Boolean.toString(value)); }
    public PdfStyle justifyLastLine() { return justifyLastLine(true); }
    public PdfStyle superscript() { return set("script","super"); }
    public PdfStyle subscript() { return set("script","sub"); }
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
