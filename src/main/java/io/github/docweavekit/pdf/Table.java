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
    private PageDecoration decoration=PageDecoration.CLONE;
    public Table pageDecoration(PageDecoration value) { decoration=Objects.requireNonNull(value); return this; }
    private TableLayout policy;
    private Function<TableLayout.Context,PdfStyle> cellRule;
    public Table layout(TableLayout value) { policy=Objects.requireNonNull(value); return this; }
    public Table cellStyle(Function<TableLayout.Context,PdfStyle> value) {
        cellRule=Objects.requireNonNull(value);
        return this;
    }
    private boolean collapse() { return policy!=null || cellRule!=null; }
    private Box rowsBox(List<Box> boxes,Style panel,double width) {
        Box content=Box.stack(boxes,0);
        return collapse() ? GridLines.wrap(content,panel,width) : content;
    }
    private PdfStyle rules(Rows rows,int col,Cell cell,boolean header) {
        PdfStyle section=header ? headerStyle : bodyStyle;
        if (!collapse()) return section;
        PdfStyle rule=policy==null ? null : policy.rule(rows.section);
        if (cellRule!=null) {
            PdfStyle custom=cellRule.apply(new TableLayout.Context(rows.section,rows.number,col,cell));
            if (custom!=null) rule=rule==null ? custom : rule.derive(custom);
        }
        return rule==null ? section : section==null ? rule : rule.derive(section);
    }
    private PdfStyle headerStyle, bodyStyle, alternate;

    public Table headerStyle(PdfStyle first, PdfStyle... rest) {
        headerStyle = PdfStyle.combine(first,rest);
        return this;
    }

    public Table bodyStyle(PdfStyle first, PdfStyle... rest) {
        bodyStyle = PdfStyle.combine(first,rest);
        return this;
    }

    public Table alternateBackground(String color) {
        alternate = PdfStyle.style().background(color);
        return this;
    }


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
        return natural == 0 ? available : natural + s.horizontal();
    }

    double requiredWidth(Style style) {
        if (width > 0) return width;
        double inner =
                grid == null
                        ? 1
                        : grid.remainder
                                ? (grid.points + 1) / (1 - grid.fraction)
                                : Math.max(1, grid.natural());
        return (inner + style.horizontal()) / (percent > 0 ? percent / 100 : 1);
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
        double w = outer(s, s.constrain(available));
        s.constrain(w);
        boolean clip = s.fixedHeight>0 || s.maxHeight>0;
        if (clip) pdf.clipping++;
        try { return content(pdf,s,s.inner(w)).wrap(s,w).shift(center ? (available-w)/2 : 0,0); }
        finally { if (clip) pdf.clipping--; }
    }

    private final List<Cell[]> headers = new ArrayList<>();
    private final List<Iterable<Cell[]>> sources = new ArrayList<>();
    private boolean repeat = true;
    private double reserve;
    private Function<List<Cell[]>,Component> subtotal;
    private Component continuation;
    private final Set<Long> breaks=new HashSet<>();

    /** One-based body rows. Rowspan groups are indivisible. */
    public Table breakBefore(long row) {
        if (row<1) throw new IllegalArgumentException("Expected a positive row");
        breaks.add(row);
        return this;
    }
    public Table continuation(Component label) {
        continuation=Objects.requireNonNull(label);
        return this;
    }
    public Table pageFooter(double height,Function<List<Cell[]>,Component> factory) {
        reserve=positive(height);
        subtotal=Objects.requireNonNull(factory);
        return this;
    }
    private Box summary(PdfWeave pdf,Style s,double width,List<Cell[]> rows) {
        Component value=subtotal.apply(Collections.unmodifiableList(rows));
        Box b=value==null ? Box.HIDDEN : pdf.render(value).measure(pdf,s,width);
        if (b.h>reserve+.001) throw new IllegalArgumentException("Table page footer exceeds reserved height");
        return new Box(reserve,b.paint);
    }

    private int firstRows, lastRows, footerRows;

    public Table minRowsOnFirstPage(int count) { firstRows=minimum(count); return this; }
    public Table minRowsOnLastPage(int count) { lastRows=minimum(count); return this; }
    public Table keepFooterWithRows(int count) { footerRows=minimum(count); return this; }
    private static int minimum(int count) {
        if (count<0) throw new IllegalArgumentException("Row minimum cannot be negative");
        return count;
    }
    private final List<Cell[]> footers = new ArrayList<>();
    private final Map<Integer,PdfStyle> columnStyles = new HashMap<>();
    private Component empty;

    public Table footer(String... values) { return footer(cells(values)); }
    public Table footer(Cell... cells) { footers.add(cells.clone()); return this; }
    public Table empty(Component message) { empty = Objects.requireNonNull(message); return this; }

    /** Zero-based physical indices. The starting column owns a spanning cell. */
    public Table columnStyle(PdfStyle style, int... indices) {
        int count = grid == null ? weights.length : grid.columns.length;
        for (int i : indices) {
            if (i < 0 || i >= count) throw new IllegalArgumentException("Invalid column " + i);
            columnStyles.merge(i,style,PdfStyle::derive);
        }
        return this;
    }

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

    private static final class Rows implements Iterator<Cell[]> {
        final String section;
        final Iterator<Cell[]> input;
        long number;
        Rows(Iterator<Cell[]> input) { this(input,"body"); }
        Rows(Iterator<Cell[]> input,String section) { this.input=input; this.section=section; }
        public boolean hasNext() { return input.hasNext(); }
        List<Cell[]> capture;
        public Cell[] next() {
            number++;
            Cell[] value=input.next();
            if (capture!=null) capture.add(value.clone());
            return value;
        }
    }

    // Each section has a separate iterator so a rowspan cannot consume a summary row.
    private final class Sections {
        final Rows data;
        final Rows summary = new Rows(footers.iterator(),"footer");
        final boolean hasData;
        boolean placeholder;
        Sections(PdfWeave pdf) {
            data = new Rows(pdf.items(Table.this::source).iterator());
            hasData = data.hasNext();
            placeholder = !hasData && empty != null;
        }
        boolean hasNext() {
            return placeholder || data.hasNext() || (hasData && summary.hasNext());
        }
        Rows next(int columns) {
            if (placeholder) {
                placeholder = false;
                Cell[] message = {cell(empty).colspan(columns)};
                return new Rows(Collections.singletonList(message).iterator(),"empty");
            }
            return data.hasNext() ? data : summary;
        }
    }

    private Iterator<Cell[]> source() {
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
        Rows it = new Rows(headers.iterator(),"header");
        while (it.hasNext()) list.add(group(pdf, s, x, it, true));
        return Box.stack(list, 0);
    }

    @Override
    Box content(PdfWeave pdf, Style s, double w) {
        List<Box> all = new ArrayList<>();
        double[] x = gridOffsets(w);
        all.add(head(pdf, s, x));
        Sections it = new Sections(pdf);
        if (subtotal!=null) it.data.capture=new ArrayList<>();
        double height = all.get(0).h+reserve;
        while (it.hasNext()) {
            Box group = group(pdf,s,x,it.next(x.length-1),false);
            height += group.h;
            if (pdf.clipping==0 && s.height(height) > pdf.atomicLimit + .001)
                throw rowError(pdf,it.data,"atomic table requires at least " + PdfOutput.n(s.height(height))
                        + " pt, available at most " + PdfOutput.n(pdf.atomicLimit) + " pt");
            all.add(group);
        }
        if (subtotal!=null && it.hasData) all.add(summary(pdf,s,w,it.data.capture));
        return rowsBox(all,s,w);
    }

    // Replay just the pending rowspan group if the next page has a different grid.
    private Function<double[],Box> movable(Flow f, Style s, Rows rows) {
        if (!f.variable) return x -> group(f.pdf,s,x,rows,false);
        long before = rows.number;
        Remeasure inputs = new Remeasure();
        return x -> inputs.measure(f.pdf,() -> {
            Rows cursor = new Rows(inputs.iterator(() -> rows),rows.section);
            cursor.number = before;
            return group(f.pdf,s,x,cursor,false);
        });
    }

    private final class Part {
        final Style style;
        final double available, w;
        final boolean movable;
        final double[] x;
        final List<Box> boxes = new ArrayList<>();
        final List<Function<double[],Box>> layouts = new ArrayList<>();
        double h;
        boolean firstAttempt=true;

        Part(Style s, double available, boolean movable) {
            this.movable = movable;
            this.style = s;
            this.available = available;
            w = outer(s,available);
            s.constrain(w);
            x = gridOffsets(s.inner(w));
        }

        void add(Box b, Function<double[],Box> layout) {
            boxes.add(b);
            if (movable) layouts.add(layout);
            h += b.h;
        }

        List<Cell[]> accepted;
        void complete(PdfWeave pdf) {
            if (accepted==null) return;
            Function<double[],Box> footer=x->summary(pdf,style,x[x.length-1],accepted);
            add(footer.apply(x),footer);
        }
        boolean continued;
        Box box(boolean last) {
            Style panel=decoration==PageDecoration.CLONE ? style : style.fragment(!continued,last);
            Box b = rowsBox(boxes,panel,panel.inner(w)).wrap(panel,w).shift(center ? (available-w)/2 : 0,0);
            if (movable) b.resize = width -> {
                Part resized = new Part(style,style.constrain(width),false);
                for (Function<double[],Box> layout : layouts) resized.add(layout.apply(resized.x),layout);
                resized.continued=continued;
                return resized.box(last);
            };
            return b;
        }
    }

    /** Keep only the requested leading or trailing window plus one rowspan group.
     * A group is measured once per width and never asks the source for a second copy.
     */
    private final class Pending {
        final Function<double[],Box> layout;
        final long number, count;
        final List<Cell[]> captured;
        Box box;
        double width;

        Pending(Flow f,Style s,Sections it,Part part) {
            number=it.data.number+it.summary.number+1;
            Rows rows=it.next(part.x.length-1);
            long start=rows.number;
            captured=subtotal!=null && rows==it.data ? new ArrayList<>() : null;
            rows.capture=captured;
            layout=movable(f,s,rows);
            box=layout.apply(part.x);
            width=part.w;
            rows.capture=null;
            count=rows==it.data ? rows.number-start : 0;
            if (!breaks.isEmpty()) for (long i=start+2;i<=start+count;i++)
                if (breaks.contains(i)) throw rowError(f.pdf,rows,"break inside rowspan group");
        }
        Box at(Part part) {
            if (part.w!=width) {
                box=layout.apply(part.x);
                width=part.w;
            }
            return box;
        }
    }

    @Override
    void flow(Flow f) {
        Style s = f.current;
        boolean movable = f.variable && (keep || f.movable);
        Part part = new Part(s,f.width,movable);
        Remeasure inputs = f.variable ? new Remeasure() : null;
        Function<double[],Box> title = x -> inputs == null ? head(f.pdf,s,x) :
                inputs.measure(f.pdf,() -> head(f.pdf,s,x));
        Box header = title.apply(part.x);
        part.add(header,title);
        Sections it = new Sections(f.pdf);
        boolean hasRow=false, first=true, relaxed=false;
        double footerHeight=it.hasData ? reserve : 0;
        int tail=Math.max(lastRows,footers.isEmpty() ? 0 : footerRows);
        Deque<Pending> window=new ArrayDeque<>();
        long buffered=0, placed=0;
        while (!window.isEmpty() || it.hasNext()) {
            while (it.hasNext() && (window.isEmpty() || (tail>0 && buffered<=tail)
                    || (first && buffered<firstRows))) {
                Pending group=new Pending(f,s,it,part);
                window.addLast(group);
                buffered+=group.count;
            }
            Pending next=window.getFirst();
            Box b=next.at(part);
            boolean trailing=tail>0 && buffered<=tail && !it.hasNext();
            double planned=b.h;
            if (!relaxed && (first && firstRows>0 || trailing)) {
                planned=0;
                long n=0;
                for (Pending candidate:window) {
                    planned+=candidate.at(part).h;
                    n+=candidate.count;
                    if (!trailing && n>=firstRows) break;
                }
            }
            boolean forced=hasRow && next.count>0 && breaks.contains(next.number);
            boolean overflow=s.height(part.h+b.h+footerHeight)>f.remaining()+.001;
            boolean move=s.height(part.h+planned+footerHeight)>f.remaining()+.001 && !relaxed &&
                    (hasRow && placed>=firstRows || !hasRow && f.canAdvance());
            if (avoid && hasRow && overflow && !f.variable && f.canAdvance() && part.firstAttempt) {
                part.firstAttempt=false;
                f.next(s.height(part.h+b.h+footerHeight),", avoidBreak");
                overflow=s.height(part.h+b.h+footerHeight)>f.remaining()+.001;
                move=false;
            }
            if (overflow || move || forced) {
                if (hasRow) {
                    if (footerHeight>0 && part.accepted==null) part.accepted=Collections.emptyList();
                    part.complete(f.pdf);
                    f.add(part.box(false));
                }
                boolean show=!hasRow || repeat;
                double reserved=show ? header.h : 0;
                String detail=", row "+next.number+", header "+PdfOutput.n(reserved)+" pt";
                if (!overflow) detail+=trailing ? ", keep tail" : ", keep first rows";
                else if (placed<firstRows || relaxed) detail+=", row minimum relaxed";
                f.next(s.height(reserved+b.h+footerHeight),detail);
                double oldWidth=part.w;
                part=new Part(s,f.width,movable);
                part.continued=hasRow;
                if (show && oldWidth!=part.w) header=title.apply(part.x);
                if (hasRow && continuation!=null) {
                    Function<double[],Box> label=x->f.pdf.render(continuation).measure(f.pdf,s,x[x.length-1]);
                    part.add(label.apply(part.x),label);
                }
                if (show) part.add(header,title);
                b=next.at(part);
                double required=s.height(part.h+b.h+footerHeight);
                if (required>f.remaining()+.001) throw f.exceeds(required,detail);
                // On an empty page the minimum is best effort. Always place one whole group.
                relaxed=trailing;
            }
            if (next.captured!=null) {
                if (part.accepted==null) part.accepted=new ArrayList<>();
                part.accepted.addAll(next.captured);
            }
            part.add(b,next.layout);
            first=false;
            hasRow=true;
            placed+=next.count;
            buffered-=next.count;
            window.removeFirst();
        }
        if (!hasRow && s.height(part.h) > f.remaining()+.001) {
            f.next(s.height(part.h),", header");
            double oldWidth = part.w;
            part = new Part(s,f.width,movable);
            part.add(oldWidth == part.w ? header : title.apply(part.x),title);
        }
        if (footerHeight>0 && part.accepted==null) part.accepted=Collections.emptyList();
        part.complete(f.pdf);
        f.add(part.box(true));
    }

    private static final class Slot {
        final Style style;
        final Box content;
        final int from, to;
        final double x, w;
        long row;
        int column;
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

    private IllegalArgumentException rowError(PdfWeave pdf, Rows rows, String message) {
        return new IllegalArgumentException(label() + ", page " + (pdf.pageCount()+1)
                + ", row " + rows.number + ": " + message);
    }

    // Extend the group until every open rowspan closes. Each row is a lower bound
    // on its end position, including the constraints imposed by earlier spans.
    private Box group(PdfWeave pdf, Style s, double[] x, Rows it, boolean header) {
        String section = it.section;
        int[] until = new int[x.length - 1];
        List<Slot> slots = new ArrayList<>();
        List<Double> y = new ArrayList<>();
        y.add(0d);
        Map<Integer, Double> minimum = new HashMap<>();
        int end = 1;
        for (int r = 0; r < end; r++) {
            pdf.out.checkpoint();
            if (!it.hasNext()) throw rowError(pdf,it,"Unfinished rowspan");
            int first = slots.size();
            double ascent = 0, descent = 0;
            int col = 0;
            Style row = pdf.styles.resolve(s, "tr", "");
            for (Cell cell : it.next()) {
                pdf.out.checkpoint();
                while (col < until.length && until[col] > r) col++;
                if (cell.cols > until.length - col || cell.rows > Integer.MAX_VALUE - r)
                    throw rowError(pdf,it,"Cell outside grid");
                int stop = r + cell.rows;
                for (int k = col; k < col + cell.cols; k++) {
                    if (until[k] > r) throw rowError(pdf,it,"Overlapping spans");
                    until[k] = stop;
                }
                end = Math.max(end, stop);
                Style st = cell.style(pdf, row, header, defaults,
                        rules(it,col,cell,header), it.section.equals("body") && it.number%2==0 ? alternate : null,
                        header ? null : columnStyles.get(col));
                double width = x[col + cell.cols] - x[col];
                st.label = label()+" "+it.section+" row "+it.number+" col "+col;
                st.constrain(width);
                Box content =
                        pdf.render(cell.value)
                                .measure(pdf, st, st.inner(width))
                                .shift(cell.dx, cell.dy);
                if (cell.rows == 1 && st.fixedHeight==0 && st.maxHeight==0
                        && st.vertical.equals("baseline")
                        && Double.isFinite(content.baseline)) {
                    ascent = Math.max(ascent, st.pad[0] + content.baseline);
                    descent = Math.max(descent, st.pad[2] + content.h - content.baseline);
                }
                minimum.merge(stop, y.get(r) + st.height(content.h), Math::max);
                Slot slot = new Slot(st,content,r,stop,x[col],width);
                slot.row=it.number;
                slot.column=col;
                slots.add(slot);
                col += cell.cols;
            }
            for (int v : until)
                if (v <= r) throw rowError(pdf,it,"Incomplete table row");
            if (ascent > 0) {
                for (int i = first; i < slots.size(); i++) {
                    Slot a = slots.get(i);
                    if (a.to == r + 1 && a.style.fixedHeight==0 && a.style.maxHeight==0
                            && a.style.vertical.equals("baseline")
                            && Double.isFinite(a.content.baseline))
                        a.baselineOffset = ascent - a.content.baseline;
                }
            }
            y.add(Math.max(y.get(r) + ascent + descent, minimum.getOrDefault(r + 1, 0d)));
            if (pdf.clipping==0 && r + 1 < end && y.get(r+1) > pdf.atomicLimit + .001)
                throw rowError(pdf,it,"rowspan exceeds body height " + pdf.atomicLimit + " pt");
        }
        return new Box(
                y.get(end),
                (c, left, top) -> {
                    for (Slot a : slots) {
                        double dy = y.get(a.from), h = y.get(a.to) - dy;
                        String cell = (c.pdf.trace==null && c.pdf.marks.isEmpty()) ? null :
                                section+" r"+a.row+" c"+a.column;
                        c.enter(a.style,left+a.x,top+dy,a.w,h,a.content.h,cell);
                        if (a.style.radius > 0) c.panel(a.style, left + a.x, top + dy, a.w, h);
                        else c.fill(a.style.bg, left + a.x, top + dy, a.w, h);
                        double px = left + a.x + a.style.pad[3];
                        double py = top + dy + (Double.isNaN(a.baselineOffset)
                                ? a.style.offset(h,a.content.h) : a.baselineOffset);
                        if (a.style.fixedHeight>0 || a.style.maxHeight>0) {
                            double limit=a.style.height(a.content.h);
                            c.clipped(px,top+dy+a.style.pad[0],a.style.inner(a.w),
                                    Math.max(0,limit-a.style.pad[0]-a.style.pad[2]),
                                    ()->a.content.draw(c,px,py));
                        } else a.content.draw(c,px,py);
                        c.leave(a.style,left+a.x,top+dy,a.w,h,a.content.h,a.content.baseline,cell);
                    }
                    for (Slot a : slots)
                        if (a.style.radius == 0 && collapse())
                            c.grid.cell(a.style,left+a.x,top+y.get(a.from),a.w,y.get(a.to)-y.get(a.from));
                        else if (a.style.radius==0)
                            c.edges(
                                    a.style,
                                    left + a.x,
                                    top + y.get(a.from),
                                    a.w,
                                    y.get(a.to) - y.get(a.from));
                });
    }
}
