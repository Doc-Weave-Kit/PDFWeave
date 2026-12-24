package io.github.docweavekit.pdf;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/** A typed column. The table snapshots its definition at construction. */
public final class DataColumn<T> {
    final String title;
    final Function<T,?> getter;
    Column width;
    private PdfStyle style;
    private String pattern;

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
        return copy;
    }

    Function<T,Blocks.Cell> mapper() {
        PdfStyle local = style;
        DecimalFormat format = pattern == null ? null :
                new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.ROOT));
        return record -> {
            Object value = getter.apply(record);
            Blocks.Cell cell = value instanceof Component ? Blocks.cell((Component)value)
                    : Blocks.cell(value == null ? "" : format == null ? value.toString() : format.format(value));
            return local == null ? cell : cell.style(local);
        };
    }
}
