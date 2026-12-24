package io.github.docweavekit.pdf;

import io.github.docweavekit.pdf.Fonts.Glyph;
import io.github.docweavekit.pdf.Styles.Style;

import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;

import javax.imageio.ImageIO;

/** Code-only component factories. All lengths are PDF points. */
public final class Blocks {
    private Blocks() {}
    public static PdfList list(Iterable<? extends Component> items) { return new PdfList(items); }
    public static PdfList list(Component... items) { return list(Arrays.asList(items)); }
    /** Convert a nonnegative absolute length for any point-based API. */
    public static double points(String value) { return Lengths.points(value); }

    public static CanvasBlock canvas(String height, Consumer<Drawing> painter) {
        return canvas(points(height), painter);
    }
    public static CanvasBlock canvas(String width, String height, Consumer<Drawing> painter) {
        return canvas(points(width), points(height), painter);
    }
    public static CanvasBlock canvas(double width, double height, Consumer<Drawing> painter) {
        return canvas(height,painter).width(width);
    }
    public static CanvasBlock canvas(double height, Consumer<Drawing> painter) {
        return new CanvasBlock(height,painter);
    }
    public static final class CanvasBlock extends Block<CanvasBlock> {
        final double height;
        final Consumer<Drawing> painter;
        private double requestedWidth;
        private boolean clip;

        public CanvasBlock width(String value) { return width(points(value)); }
        public CanvasBlock width(double value) { requestedWidth = positive(value); return this; }
        public CanvasBlock clip() { return clip(true); }
        public CanvasBlock clip(boolean value) { clip = value; return this; }

        @Override Box measure(PdfWeave pdf, Style parent, double available) {
            if (requestedWidth > available + .001)
                throw new IllegalArgumentException("Canvas exceeds available width");
            return super.measure(pdf,parent,requestedWidth == 0 ? available : requestedWidth);
        }

        CanvasBlock(double height, Consumer<Drawing> painter) {
            super("canvas");
            this.height = positive(height);
            this.painter = Objects.requireNonNull(painter);
        }
        Box content(PdfWeave pdf, Style style, double width) {
            Consumer<Drawing> paint = clip ? d -> d.clip(0,0,width,height,painter) : painter;
            return new Box(height,(c,x,y) -> new Drawing(c,style,width,height).paint(x,y,paint));
        }
    }

    public static <T> Sequence each(Iterable<T> items, java.util.function.Function<? super T,Component> map) {
        return new Sequence(() -> new Iterator<Component>() {
            final Iterator<T> input = items.iterator();
            public boolean hasNext() { return input.hasNext(); }
            public Component next() { return map.apply(input.next()); }
        });
    }
    public static Sequence fragment(Component... children) { return new Sequence(Arrays.asList(children)); }
    public static Sequence when(boolean show, java.util.function.Supplier<Component> child) {
        return show ? fragment(child.get()) : fragment();
    }
    public static Sequence flow(Component... children) { return flow(0,children); }
    public static Sequence flow(double gap, Component... children) {
        return new Sequence(Arrays.asList(children), nonnegative(gap));
    }

    public static Component pageBreak() { return new Break(); }

    private static final class Break extends Block<Break> {
        Break() { super("pageBreak"); }
        Box content(PdfWeave pdf, Style s, double width) {
            throw new IllegalArgumentException("Cannot break an atomic container");
        }
        @Override void flow(Flow f) { f.pageBreak(); }
    }

    public static final class Sequence extends Block<Sequence> {
        private final Iterable<Component> items;
        private final double gap;
        Sequence(Iterable<Component> items) { this(items,-1); }
        Sequence(Iterable<Component> items, double gap) {
            super(gap < 0 ? "fragment" : "flow");
            this.items = items;
            this.gap = gap;
        }
        Box content(PdfWeave pdf, Style s, double width) {
            List<Box> result = new ArrayList<>();
            double height = 0;
            for (Component item : items) {
                pdf.out.checkpoint();
                Box box = item.render().measure(pdf,s,width);
                height += box.h + (result.isEmpty() ? 0 : Math.max(0,gap));
                checkHeight(pdf,height);
                result.add(box);
            }
            return Box.stack(result,Math.max(0,gap));
        }
        @Override void flow(Flow f) {
            Style s = style(f.pdf, f.root);
            if (gap < 0 && inline == null && classes.isEmpty() && !hasPadding() && !s.matched) {
                f.render(items);
                return;
            }
            Flow child = new Flow(f, s, Math.max(0,gap));
            child.render(items);
            child.finish();
        }
    }

    public static Column[] columnsOf(Column... values) {
        return Arrays.stream(values).filter(Objects::nonNull).toArray(Column[]::new);
    }
    public static <T> Column[] columnsOf(Iterable<T> items, java.util.function.Function<T,Column> map) {
        List<Column> columns = new ArrayList<>();
        for (T item : items) {
            Column col = map.apply(item);
            if (col != null) columns.add(col);
        }
        return columns.toArray(new Column[0]);
    }

    static double positive(double v) {
        if (!(v > 0 && Double.isFinite(v)))
            throw new IllegalArgumentException("Expected a positive length: " + v);
        return v;
    }

    static double nonnegative(double v) {
        if (v == 0) return v;
        return positive(v);
    }

    static double finite(double v) {
        if (!Double.isFinite(v)) throw new IllegalArgumentException("Non-finite offset");
        return v;
    }

    public static Column fixed(String value) { return fixed(points(value)); }
    public static Column fixed(double points) {
        return new Column(Column.Unit.POINTS, points);
    }

    public static Column percent(double pct) {
        return new Column(Column.Unit.PERCENT, pct);
    }

    public static Column auto() {
        return new Column(Column.Unit.AUTO, 0);
    }

    public static <T> DataColumn<T> column(String title, java.util.function.Function<T,?> getter) {
        return new DataColumn<>(title,getter);
    }

    @SafeVarargs
    public static <T> DataTable<T> table(DataColumn<T> first, DataColumn<T>... more) {
        List<DataColumn<T>> columns = new ArrayList<>();
        columns.add(first);
        for (DataColumn<T> column : more) columns.add(column);
        return new DataTable<>(columns);
    }

    public static Table table(Column[] columns) {
        return new Table(columns);
    }

    public static Table table(Column first, Column... more) {
        Column[] columns = new Column[more.length + 1];
        columns[0] = first;
        System.arraycopy(more, 0, columns, 1, more.length);
        return new Table(columns);
    }

    public static Tree tree(Tree.Node root) {
        return new Tree(root);
    }

    public static Tree.Node node(String value, Tree.Node... children) {
        return node(text(value), children);
    }

    public static Tree.Node node(String label, Number count, Tree.Node... children) {
        return node(stack(3, text(label), rich().bold(count.toString())), children);
    }

    public static Tree.Node node(Component component, Tree.Node... children) {
        return new Tree.Node(component, children);
    }

    public abstract static class Block<B extends Block<B>> extends Padded<B> implements Component {
        final String element;
        private String id;
        boolean together, keep;

        @SuppressWarnings("unchecked")
        public B id(String name) {
            if (name.trim().isEmpty()) throw new IllegalArgumentException("Empty component id");
            id = name;
            return (B)this;
        }

        @SuppressWarnings("unchecked")
        public B keepTogether() { together = true; return (B)this; }

        @SuppressWarnings("unchecked")
        public B keepWithNext() { keep = true; return (B)this; }

        String label() { return id == null ? element : element + "#" + id; }

        void checkHeight(PdfWeave pdf, double height) {
            if (height > pdf.atomicLimit + .001)
                throw new IllegalArgumentException("Atomic " + label() + ", page " + (pdf.pageCount()+1)
                        + ": required at least " + PdfOutput.n(height) + " pt, available at most "
                        + PdfOutput.n(pdf.atomicLimit) + " pt");
        }

        String classes = "";
        PdfStyle inline;

        @SuppressWarnings("unchecked")
        public B style(PdfStyle value) {
            inline = inline == null ? Objects.requireNonNull(value) : inline.derive(value);
            return (B)this;
        }

        Block(String element) {
            this.element = element;
        }

        public B style(PdfStyle first, PdfStyle... rest) {
            return style(PdfStyle.combine(first, rest));
        }

        @SuppressWarnings("unchecked")
        public B role(String classes) {
            this.classes = classes;
            return (B) this;
        }

        public final Block<?> render() {
            return this;
        }

        Style style(PdfWeave pdf, Style parent) {
            Style s = pdf.styles.resolve(parent, element, classes);
            if (inline != null) inline.apply(s);
            applyPadding(s);
            return s;
        }

        Box measure(PdfWeave pdf, Style parent, double width) {
            Style s = style(pdf, parent);
            return content(pdf, s, s.inner(width)).wrap(s, width);
        }

        abstract Box content(PdfWeave pdf, Style style, double width);

        void flow(Flow flow) {
            flow.add(measure(flow.pdf, flow.root, flow.width));
        }
    }

    /** A translation affects painting and link targets, never layout measurements. */
    public abstract static class Visual<B extends Visual<B>> extends Block<B> {
        double dx, dy;

        Visual(String element) {
            super(element);
        }

        @SuppressWarnings("unchecked")
        public final B offset(double x, double y) {
            dx = finite(x);
            dy = finite(y);
            return (B) this;
        }

        public final B offsetX(double x) {
            return offset(x, dy);
        }

        public final B offsetY(double y) {
            return offset(dx, y);
        }
    }

    public static Text text(String value) {
        return new Text().add(value);
    }

    public static Text rich() {
        return new Text();
    }

    public static final class Text extends Visual<Text> {
        final List<Run> runs = new ArrayList<>();

        Text() {
            super("text");
        }

        private Double lineGap;
        private Boolean wrap;
        private int orphans = 1, widows = 1;
        private Map<Integer,PdfStyle> paragraphs;

        public Text justify() { return style(PdfStyle.style().justify()); }
        public Text left() { return style(PdfStyle.style().left()); }
        public Text center() { return style(PdfStyle.style().center()); }
        public Text right() { return style(PdfStyle.style().right()); }
        public Text orphans(int lines) { positive(lines); orphans = lines; return this; }
        public Text widows(int lines) { positive(lines); widows = lines; return this; }

        /** Starts a paragraph without adding a blank line. Runs until the next paragraph. */
        public Text paragraph(PdfStyle first, PdfStyle... rest) {
            if (paragraphs == null) paragraphs = new HashMap<>();
            paragraphs.put(runs.size(), PdfStyle.combine(first,rest));
            return this;
        }

        public Text paragraph(String value, PdfStyle first, PdfStyle... rest) {
            return paragraph(first,rest).add(value);
        }

        private Style paragraphStyle(PdfWeave pdf, Style base, int index) {
            Style local = pdf.styles.resolve(base,"paragraph","");
            paragraphs.get(index).apply(local);
            return local;
        }


        public Text gap(double value) {
            lineGap = nonnegative(value);
            return this;
        }

        public Text wrap(boolean enabled) {
            wrap = enabled;
            return this;
        }

        public Text noWrap() {
            return wrap(false);
        }

        public Text span(String value, String classes, double x, double y) {
            runs.add(new Run(value, classes, null, finite(x), finite(y)));
            return this;
        }

        /** Adjust only the last run, including its link and underline. */
        public Text runOffset(double x, double y) {
            if (runs.isEmpty()) throw new IllegalStateException("Add a run first");
            int i = runs.size() - 1;
            Run r = runs.get(i);
            runs.set(i, new Run(r.value, r.css, r.action, finite(x), finite(y), r.inline));
            return this;
        }

        @Override
        Style style(PdfWeave pdf, Style parent) {
            Style s = super.style(pdf, parent);
            if (lineGap != null) s.lineGap = lineGap;
            if (wrap != null) s.wrap = wrap;
            return s;
        }

        public Text add(String value) {
            return span(value, "");
        }

        public Text span(String value, PdfStyle style) {
            runs.add(new Run(value, "", null, 0, 0, Objects.requireNonNull(style)));
            return this;
        }

        public Text span(String value, PdfStyle first, PdfStyle... rest) {
            return span(value, PdfStyle.combine(first,rest));
        }

        public Text span(String value, String classes) {
            runs.add(new Run(value, classes, null));
            return this;
        }

        public Text bold(String value) {
            return span(value, "bold");
        }

        public Text link(String value, String url) {
            URI uri = URI.create(url);
            if (uri.getHost() == null
                    || !("https".equalsIgnoreCase(uri.getScheme())
                            || "http".equalsIgnoreCase(uri.getScheme())))
                throw new IllegalArgumentException("Expected an HTTP(S) URL");
            return action(value, "url:" + uri.toASCIIString());
        }

        public Text jump(String value, String anchor) {
            return action(value, "goto:" + anchor);
        }

        public Text page(String value, int number) {
            if (number < 1) throw new IllegalArgumentException("Page numbers start at 1");
            return action(value, "page:" + number);
        }

        public Text attachment(String value, String filename) {
            return action(value, "file:" + filename);
        }

        private Text action(String value, String action) {
            runs.add(new Run(value, "link", action));
            return this;
        }

        Box content(PdfWeave pdf, Style s, double w) {
            return Box.stack(lines(pdf, s, w, null), s.lineGap).shift(dx, dy);
        }

        @Override
        void flow(Flow f) {
            Style s = style(f.pdf, f.root);
            NavigableSet<Integer> boundaries = new TreeSet<>();
            boundaries.add(0);
            List<Box> lines = lines(f.pdf, s, s.inner(f.width), boundaries);
            boundaries.add(lines.size());
            int start = 0;
            while (start < lines.size()) {
                int end = start;
                double height = 0;
                while (end < lines.size()) {
                    double next = height + (end == start ? 0 : s.lineGap) + lines.get(end).h;
                    if (s.height(next) > f.remaining() + .001) break;
                    height = next;
                    end++;
                }
                if (end < lines.size() && !boundaries.contains(end)) {
                    // Never borrow widow lines from an unrelated paragraph.
                    int from = Math.max(start,boundaries.floor(end));
                    end = Math.min(end, boundaries.higher(end)-widows);
                    if (end-from < orphans) end = from;
                }
                if (end <= start) {
                    int count = boundaries.higher(start)-start;
                    int minimum = Math.min(count, orphans);
                    if (count-minimum < widows) minimum = count;
                    double needed = (minimum-1)*s.lineGap;
                    for (int i = 0; i < minimum; i++) needed += lines.get(start+i).h;
                    f.next(s.height(needed), ", line " + (start+1));
                    continue;
                }
                f.add(
                        Box.stack(lines.subList(start, end), s.lineGap)
                                .shift(dx, dy)
                                .wrap(s, f.width));
                start = end;
                if (start < lines.size()) f.next(s.height(lines.get(start).h), ", line " + (start+1));
            }
        }

        /** Unwrapped advance and widest glyph, measured using the same metrics as painting. */
        double[] intrinsic(PdfWeave pdf, Style s) {
            double width = 0, line = 0, min = 0;
            Style paragraph = s;
            for (int index = 0; index < runs.size(); index++) {
                if (paragraphs != null && paragraphs.containsKey(index)) {
                    paragraph = paragraphStyle(pdf,s,index);
                    width = Math.max(width,line);
                    line = 0;
                }
                Run r = runs.get(index);
                Style st = r.style(pdf, paragraph);
                Fonts.GlyphSource face = pdf.fonts.resolve(st.family, st.bold, st.italic);
                String value = r.normalized();
                for (int i = 0; i < value.length(); ) {
                    if ((i & 255) < 2) pdf.out.checkpoint();
                    int cp = value.codePointAt(i);
                    i += Character.charCount(cp);
                    if (cp == 10) {
                        width = Math.max(width, line);
                        line = 0;
                        continue;
                    }
                    double w = face.glyph(cp, pdf.out).width * st.size / 1000;
                    line += w;
                    min = Math.max(min, w);
                }
            }
            width = Math.max(width, line);
            return new double[] {s.wrap ? min : width, width};
        }

        private List<Box> lines(PdfWeave pdf, Style s, double width, Set<Integer> boundaries) {
            List<Box> result = new ArrayList<>();
            Line line = new Line(s);
            List<Letter> word = new ArrayList<>();
            double wordWidth = 0;
            Style paragraph = s;
            for (int index = 0; index < runs.size(); index++) {
                if (paragraphs != null && paragraphs.containsKey(index)) {
                    if (index > 0) result.add(line.box(width,false));
                    if (boundaries != null) boundaries.add(result.size());
                    paragraph = paragraphStyle(pdf,s,index);
                    line = new Line(paragraph);
                }
                Run r = runs.get(index);
                Style st = r.style(pdf, paragraph);
                Fonts.GlyphSource face = pdf.fonts.resolve(st.family, st.bold, st.italic);
                String value = r.normalized();
                st.dx = r.dx;
                st.dy = r.dy;
                for (int pos = 0; pos < value.length(); ) {
                    if ((pos & 255) < 2) pdf.out.checkpoint();
                    int cp = value.codePointAt(pos);
                    pos += Character.charCount(cp);
                    if (cp != '\n') {
                        Letter l = new Letter(face.glyph(cp, pdf.out), st, r.action);
                        if (l.width > width + .001)
                            throw new IllegalArgumentException("Text area narrower than a glyph");
                        word.add(l);
                        wordWidth += l.width;
                    }
                    if (pos == value.length()
                            || cp == '\n'
                            || cp == ' '
                            || cp == '-'
                            || cp >= 0x2e80
                            || value.charAt(pos) == ' '
                            || value.charAt(pos) == '\n') {
                        if (!paragraph.wrap && line.width + wordWidth > width + .001)
                            throw new IllegalArgumentException(
                                    "Unwrapped text exceeds available width " + width);
                        if (line.width + wordWidth > width + .001 && line.width > 0 && cp != 32) {
                            result.add(line.box(width,true));
                            line = new Line(paragraph);
                        }
                        for (Letter item : word) {
                            if (item.g.cp == 32 && line.width + item.width > width) continue;
                            if (line.width + item.width > width + .001) {
                                result.add(line.box(width,true));
                                line = new Line(paragraph);
                            }
                            line.add(item);
                        }
                        word.clear();
                        wordWidth = 0;
                        if (cp == '\n') {
                            result.add(line.box(width,false));
                            line = new Line(paragraph);
                        }
                    }
                }
            }
            result.add(line.box(width,false));
            return result;
        }
    }

    private static final class Run {
        final String value, css, action;
        final PdfStyle inline;
        final double dx, dy;

        Style style(PdfWeave pdf, Style parent) {
            Style result = pdf.styles.resolve(parent, "span", css);
            if (inline != null) inline.apply(result);
            return result;
        }

        String normalized() {
            return value.replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ");
        }

        Run(String value, String css, String action) {
            this(value, css, action, 0, 0);
        }

        Run(String value, String css, String action, double dx, double dy) {
            this(value, css, action, dx, dy, null);
        }

        Run(String value, String css, String action, double dx, double dy, PdfStyle inline) {
            this.inline = inline;
            this.dx = dx;
            this.dy = dy;
            this.value = Objects.requireNonNull(value);
            this.css = css;
            this.action = action;
        }
    }

    private static final class Letter {
        final Glyph g;
        final Style style;
        final String action;
        final double width;

        Letter(Glyph g, Style style, String action) {
            this.g = g;
            this.style = style;
            this.action = action;
            width = g.width * style.size / 1000;
        }
    }

    private static final class Line {
        final List<Letter> items = new ArrayList<>();
        final Style s;
        double width, h, size;

        Line(Style s) {
            this.s = s;
            h = s.size * s.leading;
            size = s.size;
        }

        void add(Letter item) {
            items.add(item);
            width += item.width;
            h = Math.max(h, item.style.size * item.style.leading);
            size = Math.max(size, item.style.size);
        }

        private static boolean cjk(int cp) {
            Character.UnicodeScript script = Character.UnicodeScript.of(cp);
            return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
                    || script == Character.UnicodeScript.KATAKANA || script == Character.UnicodeScript.HANGUL;
        }

        // Keep leading indentation. Expand only internal spaces or CJK boundaries,
        // never a final line, a hard break or the letters of an unbroken Latin word.
        private double[] expansion(double area) {
            int last = items.size()-1;
            while (last >= 0 && items.get(last).g.cp == ' ') width -= items.remove(last--).width;
            if (last < 1 || area <= width) return null;
            double[] gaps = new double[items.size()];
            int count = 0;
            boolean seen = false;
            for (int i = 0; i < last; i++) {
                int cp = items.get(i).g.cp, next = items.get(i+1).g.cp;
                if (cp != ' ') seen = true;
                if ((seen && cp == ' ' && next != ' ') || (cjk(cp) && cjk(next))) {
                    gaps[i] = 1;
                    count++;
                }
            }
            if (count == 0) return null;
            double delta = (area-width)/count;
            for (int i = 0; i < last; i++) gaps[i] *= delta;
            return gaps;
        }

        Box box(double area, boolean softBreak) {
            double[] gaps = softBreak && s.align.equals("justify") ? expansion(area) : null;
            double dx =
                    s.align.equals("center")
                            ? (area - width) / 2
                            : s.align.equals("right") ? area - width : 0;
            return new Box(
                    h,
                    h / 2 + size * .34,
                    (c, x, y) -> {
                        x += dx;
                        double baseline = y + h / 2 + size * .34;
                        for (int i = 0; i < items.size(); ) {
                            Letter first = items.get(i);
                            int font = first.g.id;
                            StringBuilder codes = new StringBuilder();
                            double w = 0;
                            while (i < items.size()) {
                                Letter next = items.get(i);
                                if (next.style != first.style || next.g.id != font) break;
                                w += next.width;
                                codes.append(next.g.encoded);
                                if (gaps != null && gaps[i] > 0) {
                                    w += gaps[i];
                                    codes.append("> ").append(PdfOutput.n(-1000*gaps[i]/next.style.size))
                                            .append(" <");
                                }
                                i++;
                            }
                            double left = x + first.style.dx,
                                    top = y + first.style.dy,
                                    base = baseline + first.style.dy;
                            c.fill(first.style.bg, left, top, w, h);
                            c.text(font, codes.toString(), left, base, first.style, gaps != null);
                            if (first.action != null) {
                                c.link(first.action, left, top, w, h);
                                c.line(
                                        first.style.color,
                                        .55,
                                        left,
                                        base + 1.5,
                                        left + w,
                                        base + 1.5);
                            }
                            x += w;
                        }
                    });
        }
    }

    public static Group stack(double gap, Component... children) {
        return new Group(null, gap, children);
    }

    public static Group columns(double gap, Component... children) {
        double[] weights = new double[children.length];
        Arrays.fill(weights, 1);
        return columns(weights, gap, children);
    }

    public static Group columns(double[] weights, double gap, Component... children) {
        if (weights.length != children.length || children.length == 0)
            throw new IllegalArgumentException("One weight per column");
        return new Group(weights.clone(), gap, children);
    }

    public static final class Group extends Block<Group> {
        final double[] weights;
        final double gap;
        final Component[] children;

        Group(double[] weights, double gap, Component[] children) {
            super(weights == null ? "stack" : "columns");
            this.weights = weights;
            this.gap = nonnegative(gap);
            this.children = children.clone();
        }

        Box content(PdfWeave pdf, Style s, double w) {
            List<Box> boxes = new ArrayList<>();
            if (weights == null) {
                double height = 0;
                for (Component child : children) {
                    Box box = child.render().measure(pdf,s,w);
                    height += box.h + (boxes.isEmpty() ? 0 : gap);
                    checkHeight(pdf,height);
                    boxes.add(box);
                }
                return Box.stack(boxes, gap);
            }
            double[] offsets = offsets(w - gap * (weights.length - 1), weights);
            double max = 0;
            for (int i = 0; i < children.length; i++) {
                Box box = children[i].render().measure(pdf, s, offsets[i + 1] - offsets[i]);
                boxes.add(box);
                max = Math.max(max, box.h);
            }
            return new Box(
                    max,
                    (c, x, y) -> {
                        for (int i = 0; i < boxes.size(); i++)
                            boxes.get(i).draw(c, x + offsets[i] + i * gap, y);
                    });
        }
    }

    static double[] offsets(double w, double[] weights) {
        positive(w);
        double total = 0;
        for (double v : weights) total += positive(v);
        double[] x = new double[weights.length + 1];
        for (int i = 0; i < weights.length; i++) x[i + 1] = x[i] + w * weights[i] / total;
        return x;
    }

    public static Space space(double h) {
        return new Space(h);
    }

    public static final class Space extends Block<Space> {
        final double h;

        Space(double h) {
            super("space");
            this.h = nonnegative(h);
        }

        Box content(PdfWeave pdf, Style s, double w) {
            return new Box(nonnegative(h), (c, x, y) -> {});
        }
    }

    public static Picture image(Path path) throws IOException {
        return image(Files.readAllBytes(path));
    }

    public static Picture image(byte[] encoded) throws IOException {
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(encoded));
        if (img == null) throw new IOException("Unsupported image");
        return image(img);
    }

    public static Picture image(BufferedImage img) {
        return new Picture(Objects.requireNonNull(img));
    }

    /** Keep the SVG as a PDF vector form. The SVG may contain its own bitmap images. */
    public static Picture svg(String xml) {
        return new Picture(Svg.parse(xml));
    }

    /** Explicit bitmap mode. Scale is measured in pixels per SVG viewport unit. */
    public static Picture svg(String xml, double scale) {
        return svg(xml).rasterize(scale);
    }

    public static Picture svg(Path path) throws IOException {
        return svg(new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
    }

    /** Explicit bitmap mode at the requested pixels per SVG viewport unit. */
    public static Picture svg(Path path, double scale) throws IOException {
        return svg(path).rasterize(scale);
    }

    public static final class Picture extends Visual<Picture> {
        BufferedImage image;
        Svg svg;
        final double aspectRatio;
        double width, height;

        Picture(BufferedImage image) {
            super("image");
            this.image = image;
            aspectRatio = (double) image.getHeight() / image.getWidth();
        }

        Picture(Svg svg) {
            super("image");
            this.svg = svg;
            aspectRatio = svg.height / svg.width;
        }

        /** Rasterize the SVG once, keeping display size, classes and positioning. */
        public Picture rasterize(double scale) {
            if (svg == null) throw new IllegalStateException("Picture is already a bitmap");
            image = new SvgRaster(svg, positive(scale)).render(svg.root);
            svg = null;
            return this;
        }

        public Picture rasterize() {
            return rasterize(2);
        }

        double ratio() {
            return aspectRatio;
        }

        void paint(Canvas c, double x, double y, double w, double h) {
            x += dx;
            y += dy;
            if (svg == null) c.image(image, x, y, w, h);
            else c.vector(svg, x, y, w, h);
        }

        public Picture width(String value) { return width(points(value)); }
        public Picture size(String w, String h) { return size(points(w),points(h)); }
        public Picture width(double w) {
            width = positive(w);
            height = 0;
            return this;
        }

        public Picture size(double w, double h) {
            width = positive(w);
            height = positive(h);
            return this;
        }

        Box content(PdfWeave pdf, Style s, double w) {
            double actual = width == 0 ? w : Math.min(w, width);
            double h = actual * (height == 0 ? ratio() : height / width);
            double dx =
                    s.align.equals("center")
                            ? (w - actual) / 2
                            : s.align.equals("right") ? w - actual : 0;
            return new Box(h, (c, x, y) -> paint(c, x + dx, y, actual, h));
        }
    }

    public enum Side {
        TOP,
        RIGHT,
        BOTTOM,
        LEFT
    }

    public static Cell cell(String label) {
        return cell(text(label));
    }

    public static Cell cell(Component value) {
        return new Cell(value);
    }

    public static final class Cell extends Padded<Cell> {
        final Component value;
        String classes = "", bg;
        int rows = 1, cols = 1;
        final Boolean[] edges = new Boolean[4];

        double dx, dy;

        public Cell offset(double x, double y) {
            dx = finite(x);
            dy = finite(y);
            return this;
        }

        public Cell offsetX(double x) {
            return offset(x, dy);
        }

        public Cell offsetY(double y) {
            return offset(dx, y);
        }

        Cell(Component value) {
            this.value = value;
        }

        PdfStyle inline;

        public Cell style(PdfStyle value) {
            inline = inline == null ? Objects.requireNonNull(value) : inline.derive(value);
            return this;
        }

        public Cell style(PdfStyle first, PdfStyle... rest) {
            return style(PdfStyle.combine(first, rest));
        }

        public Cell role(String classes) {
            this.classes = classes;
            return this;
        }

        public Cell colspan(int n) {
            positive(n);
            cols = n;
            return this;
        }

        public Cell rowspan(int n) {
            positive(n);
            rows = n;
            return this;
        }

        public Cell background(String color) {
            bg = color;
            return this;
        }

        public Cell border(boolean show, Side... sides) {
            if (sides.length == 0) Arrays.fill(edges, show);
            for (Side side : sides) edges[side.ordinal()] = show;
            return this;
        }

        Style style(PdfWeave pdf, Style parent, boolean header, Padded<?> defaults,
                    PdfStyle common, PdfStyle stripe) {
            Style s = pdf.styles.resolve(parent, header ? "th" : "td", classes);
            if (common != null) common.apply(s);
            if (stripe != null) stripe.apply(s);
            if (defaults != null) defaults.applyPadding(s);
            if (inline != null) inline.apply(s);
            applyPadding(s);
            if (bg != null) s.bg = Styles.color(bg);
            for (int i = 0; i < 4; i++)
                if (edges[i] != null) {
                    if (!edges[i]) s.edge[i] = null;
                    else if (s.edge[i] == null) s.edge[i] = new Styles.Stroke("1 solid #243b53");
                    else {
                        s.edge[i].visible = true;
                        if (s.edge[i].width == 0) s.edge[i].width = 1;
                    }
                }
            return s;
        }
    }

    public static Cell[] cells(String... values) {
        Cell[] row = new Cell[values.length];
        for (int i = 0; i < values.length; i++) row[i] = cell(values[i]);
        return row;
    }

    public static Table table(double... weights) {
        return new Table(weights);
    }
}
