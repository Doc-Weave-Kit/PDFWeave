package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import io.github.docweavekit.pdf.Styles.Style;

import java.util.*;
import java.util.function.Function;

/** A row source is only advanced as far as the next unbreakable group. */
public final class Table extends Block<Table> {
    private final double[] weights;
    private final Column.Grid grid;
    private double width, percent;
    private boolean center;

    private static final class Insets extends Padded<Insets> {}

    private Insets defaults;

    private Insets insets() {
        if (defaults == null) defaults = new Insets();
        return defaults;
    }

    public Table cellPadding(double v) {
        insets().padding(v);
        return this;
    }

    public Table cellPadding(double vertical, double horizontal) {
        insets().padding(vertical, horizontal);
        return this;
    }

    public Table cellPadding(double top, double right, double bottom, double left) {
        insets().padding(top, right, bottom, left);
        return this;
    }

    public Table cellPaddingTop(double v) {
        insets().paddingTop(v);
        return this;
    }

    public Table cellPaddingRight(double v) {
        insets().paddingRight(v);
        return this;
    }

    public Table cellPaddingBottom(double v) {
        insets().paddingBottom(v);
        return this;
    }

    public Table cellPaddingLeft(double v) {
        insets().paddingLeft(v);
        return this;
    }

    Table(Column[] columns) {
        super("table");
        grid = new Column.Grid(columns);
        weights = null;
    }

    public Table width(String value) {
        String s = value.trim();
        if (s.endsWith("%")) {
            String percent = s.substring(0,s.length()-1).trim();
            if (!percent.matches("[0-9]*\\.?[0-9]+")) throw new IllegalArgumentException("Invalid percentage");
            return widthPercent(Double.parseDouble(percent));
        }
        return width(points(s));
    }

    public Table width(double points) {
        width = positive(points);
        percent = 0;
        return this;
    }

    public Table widthPercent(double pct) {
        if (pct > 100) throw new IllegalArgumentException("Width exceeds 100%");
        percent = positive(pct);
        width = 0;
        return this;
    }

    public Table center() {
        center = true;
        return this;
    }

    double preferred(Style s, double available) {
        if (width != 0) return width;
        if (percent != 0) return available * percent / 100;
        double natural = grid == null ? 0 : grid.natural();
        return natural == 0 ? available : natural + s.pad[1] + s.pad[3];
    }

    double requiredWidth(Style style) {
        if (width > 0) return width;
        double inner =
                grid == null
                        ? 1
                        : grid.remainder
                                ? (grid.points + 1) / (1 - grid.fraction)
                                : Math.max(1, grid.natural());
        return (inner + style.pad[1] + style.pad[3]) / (percent > 0 ? percent / 100 : 1);
    }

    private double outer(Style s, double available) {
        double result = preferred(s, available);
        if (result > available + .001)
            throw new IllegalArgumentException(
                    "Table wider than container: " + result + " > " + available);
        return result;
    }

    double[] gridOffsets(double inner) {
        return grid == null ? offsets(inner, weights) : grid.offsets(inner);
    }

    @Override
    Box measure(PdfWeave pdf, Style parent, double available) {
        Style s = style(pdf, parent);
        double w = outer(s, available);
        return content(pdf, s, s.inner(w)).wrap(s, w).shift(center ? (available - w) / 2 : 0, 0);
    }

    private final List<Cell[]> headers = new ArrayList<>();
    private final List<Iterable<Cell[]>> sources = new ArrayList<>();
    private boolean repeat = true;

    Table(double[] weights) {
        super("table");
        if (weights.length == 0) throw new IllegalArgumentException("Empty table grid");
        grid = null;
        this.weights = weights.clone();
        for (double weight : weights) positive(weight);
    }

    public Table repeatHeader(boolean enabled) {
        repeat = enabled;
        return this;
    }

    public Table header(String... values) {
        return header(cells(values));
    }

    public Table header(Cell... row) {
        headers.add(row.clone());
        return this;
    }

    public Table row(String... values) {
        return row(cells(values));
    }

    public Table row(Cell... row) {
        return rows(Collections.singletonList(row.clone()));
    }

    public Table rows(Iterable<Cell[]> rows) {
        sources.add(rows);
        return this;
    }

    /** Maps each record only when its group is ready for layout. */
    public <T> Table rows(Iterable<T> records, Function<? super T, Cell[]> mapper) {
        Objects.requireNonNull(records);
        Objects.requireNonNull(mapper);
        return rows(
                () ->
                        new Iterator<Cell[]>() {
                            final Iterator<T> source = records.iterator();

                            public boolean hasNext() {
                                return source.hasNext();
                            }

                            public Cell[] next() {
                                return mapper.apply(source.next());
                            }
                        });
    }

    private Iterator<Cell[]> body() {
        return new Iterator<Cell[]>() {
            int index = 0;
            Iterator<Cell[]> current = Collections.<Cell[]>emptyList().iterator();

            public boolean hasNext() {
                while (!current.hasNext() && index < sources.size())
                    current = sources.get(index++).iterator();
                return current.hasNext();
            }

            public Cell[] next() {
                if (!hasNext()) throw new NoSuchElementException();
                return current.next();
            }
        };
    }

    private Box head(PdfWeave pdf, Style s, double[] x) {
        List<Box> list = new ArrayList<>();
        Iterator<Cell[]> it = headers.iterator();
        while (it.hasNext()) list.add(group(pdf, s, x, it, true));
        return Box.stack(list, 0);
    }

    @Override
    Box content(PdfWeave pdf, Style s, double w) {
        List<Box> all = new ArrayList<>();
        double[] x = gridOffsets(w);
        all.add(head(pdf, s, x));
        Iterator<Cell[]> it = body();
        while (it.hasNext()) all.add(group(pdf, s, x, it, false));
        return Box.stack(all, 0);
    }

    @Override
    void flow(Flow f) {
        Style s = style(f.pdf, f.root);
        double w = outer(s, f.width), dx = center ? (f.width - w) / 2 : 0;
        double[] x = gridOffsets(s.inner(w));
        Box header = head(f.pdf, s, x);
        Iterator<Cell[]> it = body();
        List<Box> part = new ArrayList<>();
        part.add(header);
        double h = header.h;
        boolean hasRow = false;
        while (it.hasNext()) {
            Box b = group(f.pdf, s, x, it, false);
            if (s.height(h + b.h) > f.remaining() + .001) {
                if (hasRow) {
                    f.add(Box.stack(part, 0).wrap(s, w).shift(dx, 0));
                    part = new ArrayList<>();
                    h = 0;
                    if (repeat) {
                        part.add(header);
                        h = header.h;
                    }
                }
                f.next();
                if (s.height(h + b.h) > f.remaining() + .001)
                    throw new IllegalArgumentException(
                            "Table row group including header exceeds a page");
            }
            part.add(b);
            h += b.h;
            hasRow = true;
        }
        f.add(Box.stack(part, 0).wrap(s, w).shift(dx, 0));
    }

    private static final class Slot {
        final Style style;
        final Box content;
        final int from, to;
        final double x, w;
        double baselineOffset = Double.NaN;

        Slot(Style style, Box content, int from, int to, double x, double w) {
            this.style = style;
            this.content = content;
            this.from = from;
            this.to = to;
            this.x = x;
            this.w = w;
        }
    }

    // Extend the group until every open rowspan closes. Each row is a lower bound
    // on its end position, including the constraints imposed by earlier spans.
    private Box group(PdfWeave pdf, Style s, double[] x, Iterator<Cell[]> it, boolean header) {
        int[] until = new int[x.length - 1];
        List<Slot> slots = new ArrayList<>();
        List<Double> y = new ArrayList<>();
        y.add(0d);
        Map<Integer, Double> minimum = new HashMap<>();
        int end = 1;
        for (int r = 0; r < end; r++) {
            pdf.out.checkpoint();
            if (!it.hasNext()) throw new IllegalArgumentException("Unfinished rowspan");
            int first = slots.size();
            double ascent = 0, descent = 0;
            int col = 0;
            Style row = pdf.styles.resolve(s, "tr", "");
            for (Cell cell : it.next()) {
                pdf.out.checkpoint();
                while (col < until.length && until[col] > r) col++;
                if (cell.cols > until.length - col || cell.rows > Integer.MAX_VALUE - r)
                    throw new IllegalArgumentException("Cell outside grid");
                int stop = r + cell.rows;
                for (int k = col; k < col + cell.cols; k++) {
                    if (until[k] > r) throw new IllegalArgumentException("Overlapping spans");
                    until[k] = stop;
                }
                end = Math.max(end, stop);
                Style st = cell.style(pdf, row, header, defaults);
                double width = x[col + cell.cols] - x[col];
                Box content =
                        cell.value
                                .render()
                                .measure(pdf, st, st.inner(width))
                                .shift(cell.dx, cell.dy);
                if (cell.rows == 1
                        && st.vertical.equals("baseline")
                        && Double.isFinite(content.baseline)) {
                    ascent = Math.max(ascent, st.pad[0] + content.baseline);
                    descent = Math.max(descent, st.pad[2] + content.h - content.baseline);
                }
                minimum.merge(stop, y.get(r) + st.height(content.h), Math::max);
                slots.add(new Slot(st, content, r, stop, x[col], width));
                col += cell.cols;
            }
            for (int v : until)
                if (v <= r) throw new IllegalArgumentException("Incomplete table row");
            if (ascent > 0) {
                for (int i = first; i < slots.size(); i++) {
                    Slot a = slots.get(i);
                    if (a.to == r + 1
                            && a.style.vertical.equals("baseline")
                            && Double.isFinite(a.content.baseline))
                        a.baselineOffset = ascent - a.content.baseline;
                }
            }
            y.add(Math.max(y.get(r) + ascent + descent, minimum.getOrDefault(r + 1, 0d)));
        }
        return new Box(
                y.get(end),
                (c, left, top) -> {
                    for (Slot a : slots) {
                        double dy = y.get(a.from), h = y.get(a.to) - dy;
                        if (a.style.radius > 0) c.panel(a.style, left + a.x, top + dy, a.w, h);
                        else c.fill(a.style.bg, left + a.x, top + dy, a.w, h);
                        a.content.draw(
                                c,
                                left + a.x + a.style.pad[3],
                                top
                                        + dy
                                        + (Double.isNaN(a.baselineOffset)
                                                ? a.style.offset(h, a.content.h)
                                                : a.baselineOffset));
                    }
                    for (Slot a : slots)
                        if (a.style.radius == 0)
                            c.edges(
                                    a.style,
                                    left + a.x,
                                    top + y.get(a.from),
                                    a.w,
                                    y.get(a.to) - y.get(a.from));
                });
    }
}
