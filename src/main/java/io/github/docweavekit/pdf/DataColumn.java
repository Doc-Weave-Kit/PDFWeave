package io.github.docweavekit.pdf;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/** A typed column. The table snapshots its definition at construction. */
public class DataColumn<T> {
    final String title;
    final Function<T,?> getter;
    Column width;
    private PdfStyle style;
    private String pattern;
    final java.util.List<java.util.function.BiConsumer<Object,Blocks.Cell>> rules = new java.util.ArrayList<>();
    Function<Object,Component> renderer;

    @FunctionalInterface
    public interface Getter<T,V> extends Function<T,V> {}

    /** Keep V on the fluent API without changing the original DataColumn<T> signature. */
    public static final class Typed<T,V> extends DataColumn<T> {
        Typed(String title, Getter<T,V> getter) { super(title,getter); }

        @SuppressWarnings("unchecked")
        public Typed<T,V> styleIf(java.util.function.Predicate<? super V> test, PdfStyle change) {
            Objects.requireNonNull(test);
            Objects.requireNonNull(change);
            rules.add((value,cell) -> { if (test.test((V)value)) cell.style(change); });
            return this;
        }

        @SuppressWarnings("unchecked")
        public Typed<T,V> render(Function<? super V,? extends Component> painter) {
            Objects.requireNonNull(painter);
            renderer = value -> painter.apply((V)value);
            return this;
        }
        @Override public Typed<T,V> width(double w) { super.width(w); return this; }
        @Override public Typed<T,V> width(String w) { super.width(w); return this; }
        @Override public Typed<T,V> auto() { super.auto(); return this; }
        @Override public Typed<T,V> right() { super.right(); return this; }
        @Override public Typed<T,V> center() { super.center(); return this; }
        @Override public Typed<T,V> left() { super.left(); return this; }
        @Override public Typed<T,V> format(String pattern) { super.format(pattern); return this; }
        @Override public Typed<T,V> style(PdfStyle first, PdfStyle... rest) {
            super.style(first,rest);
            return this;
        }
    }

    DataColumn(String title, Function<T,?> getter) {
        this.title = Objects.requireNonNull(title);
        this.getter = Objects.requireNonNull(getter);
    }

    public DataColumn<T> width(String length) {
        String v = length.trim();
        width = v.endsWith("%") ? Blocks.percent(Double.parseDouble(v.substring(0,v.length()-1)))
                : Blocks.fixed(v);
        return this;
    }
    public DataColumn<T> width(double points) { width = Blocks.fixed(points); return this; }
    public DataColumn<T> auto() { width = Blocks.auto(); return this; }
    public DataColumn<T> style(PdfStyle first, PdfStyle... rest) {
        PdfStyle override = PdfStyle.combine(first,rest);
        style = style == null ? override : style.derive(override);
        return this;
    }
    public DataColumn<T> right() { return style(PdfStyle.style().right()); }
    public DataColumn<T> center() { return style(PdfStyle.style().center()); }
    public DataColumn<T> left() { return style(PdfStyle.style().left()); }

    public DataColumn<T> format(String pattern) {
        this.pattern = new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.ROOT)).toPattern();
        return this;
    }

    DataColumn<T> snapshot() {
        DataColumn<T> copy = new DataColumn<>(title,getter);
        copy.width = width;
        copy.style = style;
        copy.pattern = pattern;
        copy.rules.addAll(rules);
        copy.renderer = renderer;
        return copy;
    }

    Function<T,Blocks.Cell> mapper() {
        PdfStyle local = style;
        DecimalFormat format = pattern == null ? null :
                new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.ROOT));
        return record -> {
            Object value = getter.apply(record);
            Object display = renderer != null && value != null
                    ? Objects.requireNonNull(renderer.apply(value),"Null column component") : value;
            Blocks.Cell cell = display instanceof Component ? Blocks.cell((Component)display)
                    : Blocks.cell(value == null ? "" : format == null ? value.toString() : format.format(value));
            if (local != null) cell.style(local);
            if (value != null) rules.forEach(rule -> rule.accept(value,cell));
            return cell;
        };
    }
}
