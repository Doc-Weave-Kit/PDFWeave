package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import io.github.docweavekit.pdf.Styles.Style;

import java.util.*;
import java.util.function.Function;

/** A row source is only advanced as far as the next unbreakable group. */
public final class Table extends Block<Table> {
    private final double[] weights;
    private final List<Cell[]> headers = new ArrayList<>();
    private final List<Iterable<Cell[]>> sources = new ArrayList<>();
    private boolean repeat = true;

    Table(double[] weights) {
        super("table");
        if (weights.length == 0) throw new IllegalArgumentException("Empty table grid");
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

    private Box head(PdfWeave pdf, Style s, double w) {
        List<Box> list = new ArrayList<>();
        Iterator<Cell[]> it = headers.iterator();
        while (it.hasNext()) list.add(group(pdf, s, w, it, true));
        return Box.stack(list, 0);
    }

    @Override
    Box content(PdfWeave pdf, Style s, double w) {
        List<Box> all = new ArrayList<>();
        all.add(head(pdf, s, w));
        Iterator<Cell[]> it = body();
        while (it.hasNext()) all.add(group(pdf, s, w, it, false));
        return Box.stack(all, 0);
    }

    @Override
    void flow(Flow f) {
        Style s = f.pdf.styles.resolve(f.root, element, classes);
        double w = s.inner(f.width);
        Box header = head(f.pdf, s, w);
        Iterator<Cell[]> it = body();
        List<Box> part = new ArrayList<>();
        part.add(header);
        double h = header.h;
        boolean hasRow = false;
        while (it.hasNext()) {
            Box b = group(f.pdf, s, w, it, false);
            if (s.height(h + b.h) > f.remaining() + .001) {
                if (hasRow) {
                    f.add(Box.stack(part, 0).wrap(s, f.width));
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
        f.add(Box.stack(part, 0).wrap(s, f.width));
    }

    private static final class Slot {
        final Style style;
        final Box content;
        final int from, to;
        final double x, w;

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
    private Box group(PdfWeave pdf, Style s, double w, Iterator<Cell[]> it, boolean header) {
        double[] x = offsets(w, weights);
        int[] until = new int[weights.length];
        List<Slot> slots = new ArrayList<>();
        List<Double> y = new ArrayList<>();
        y.add(0d);
        Map<Integer, Double> minimum = new HashMap<>();
        int end = 1;
        for (int r = 0; r < end; r++) {
            if (!it.hasNext()) throw new IllegalArgumentException("Unfinished rowspan");
            int col = 0;
            Style row = pdf.styles.resolve(s, "tr", "");
            for (Cell cell : it.next()) {
                while (col < until.length && until[col] > r) col++;
                if (cell.cols > until.length - col || cell.rows > Integer.MAX_VALUE - r)
                    throw new IllegalArgumentException("Cell outside grid");
                int stop = r + cell.rows;
                for (int k = col; k < col + cell.cols; k++) {
                    if (until[k] > r) throw new IllegalArgumentException("Overlapping spans");
                    until[k] = stop;
                }
                end = Math.max(end, stop);
                Style st = cell.style(pdf, row, header);
                double width = x[col + cell.cols] - x[col];
                Box content = cell.value.render().measure(pdf, st, st.inner(width));
                minimum.merge(stop, y.get(r) + st.height(content.h), Math::max);
                slots.add(new Slot(st, content, r, stop, x[col], width));
                col += cell.cols;
            }
            for (int v : until)
                if (v <= r) throw new IllegalArgumentException("Incomplete table row");
            y.add(Math.max(y.get(r), minimum.getOrDefault(r + 1, 0d)));
        }
        return new Box(
                y.get(end),
                (c, left, top) -> {
                    for (Slot a : slots) {
                        double dy = y.get(a.from), h = y.get(a.to) - dy;
                        c.fill(a.style.bg, left + a.x, top + dy, a.w, h);
                        a.content.draw(
                                c,
                                left + a.x + a.style.pad[3],
                                top + dy + a.style.offset(h, a.content.h));
                    }
                    for (Slot a : slots)
                        c.edges(
                                a.style,
                                left + a.x,
                                top + y.get(a.from),
                                a.w,
                                y.get(a.to) - y.get(a.from));
                });
    }
}
