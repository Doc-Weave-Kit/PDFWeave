package io.github.docweavekit.pdf;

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
        double requestedWidth;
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

    public static Component ensureSpace(double points) { return new Reserve(positive(points)); }
    public static Component ensureSpace(String length) { return ensureSpace(points(length)); }

    static final class Reserve extends Block<Reserve> {
        final double required;
        Reserve(double required) { super("ensureSpace"); this.required=required; }
        Box content(PdfWeave pdf, Style style, double w) {
            throw new IllegalArgumentException("ensureSpace requires a paginated flow");
        }
        @Override void flow(Flow f) {
            if (f.page.height!=0 && f.remaining()+.001<required) f.pageBreak();
        }
    }

    public static Component pageBreak() { return new Break(); }

    static final class Break extends Block<Break> {
        Break() { super("pageBreak"); }
        Box content(PdfWeave pdf, Style s, double width) {
            throw new IllegalArgumentException("Cannot break an atomic container");
        }
        @Override void flow(Flow f) { f.pageBreak(); }
    }

    public enum PageDecoration { CLONE, CONTINUOUS }

    public static final class Sequence extends Block<Sequence> {
        final Iterable<Component> items;
        Bands bands;
        private Bands bands() { return bands==null ? bands=new Bands() : bands; }
        public Sequence firstHeader(Component header) { bands().first=header; return this; }
        public Sequence continuationHeader(Component header) { bands().next=header; return this; }
        public Sequence repeatHeader(Component header) { return firstHeader(header).continuationHeader(header); }
        public Sequence repeatFooter(Component footer) { bands().footer=footer; return this; }
        private final double gap;
        PageDecoration decoration=PageDecoration.CLONE;
        public Sequence pageDecoration(PageDecoration value) {
            decoration=Objects.requireNonNull(value);
            return this;
        }
        // Horizontal layout needs a visibility decision before distributing widths.
        // Use one iterator, including when a provider cannot be replayed.
        Sequence horizontal(PdfWeave pdf) {
            Iterator<Component> iterator = pdf.items(items).iterator();
            if (!iterator.hasNext()) return null;
            Sequence view = new Sequence(() -> iterator,gap);
            view.decoration=decoration;
            view.margin=margin;
            view.span=span;
            view.overflow=overflow;
            view.minScale=minScale;
            view.inline = inline;
            view.together = together;
            view.keep = keep;
            view.avoid = avoid;
            view.bands=bands;
            view.ratio=ratio;
            view.fill=fill;
            view.classes = classes;
            view.id = id;
            view.flex = flex;
            view.basis = basis;
            copyPadding(view);
            return view;
        }

        Sequence(Iterable<Component> items) { this(items,-1); }
        Sequence(Iterable<Component> items, double gap) {
            super(gap < 0 ? "fragment" : "flow");
            this.items = items;
            this.gap = gap;
        }
        Box content(PdfWeave pdf, Style s, double width) {
            List<Box> result = new ArrayList<>();
            double height = 0;
            double spacing = gap < 0 ? s.containerGap : gap;
            s.containerGap = spacing;
            for (Component item : pdf.items(items)) {
                pdf.out.checkpoint();
                Box box = pdf.render(item).measure(pdf,s,width);
                if (box == Box.HIDDEN) continue;
                height += box.h + (result.isEmpty() ? 0 : spacing);
                checkHeight(pdf,height);
                result.add(box);
            }
            if (result.isEmpty()) return Box.HIDDEN;
            Box body=Box.stack(result,spacing);
            if (bands==null) return body;
            Bands local=bands.copy();
            local.measure(pdf,s,width,1);
            return local.surround(body);
        }
        @Override void flow(Flow f) {
            Style s = f.current;
            if (gap < 0 && inline == null && classes.isEmpty() && margin==null && !hasPadding() && !s.matched && !keep && !avoid && bands==null) {
                f.render(items);
                return;
            }
            Flow child = new Flow(f, s, gap, keep, decoration);
            child.preferWhole=avoid;
            child.bands(bands);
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

    public static <T,V> DataColumn.Typed<T,V> column(String title, DataColumn.Getter<T,V> getter) {
        return new DataColumn.Typed<>(title,getter);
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

    public enum Overflow { ERROR, CLIP, ELLIPSIS, SHRINK }

    public abstract static class Block<B extends Block<B>> extends Padded<B> implements Component {
        final String element;
        String id;
        Column basis;
        double flex;
        @SuppressWarnings("unchecked")
        public B basis(Column column) {
            basis = Objects.requireNonNull(column);
            flex = 0;
            return (B)this;
        }
        @SuppressWarnings("unchecked")
        public B flex(double weight) {
            basis = null;
            flex = positive(weight);
            return (B)this;
        }
        public B minWidth(double pt) { return style(PdfStyle.style().set("min-width",Double.toString(pt))); }
        public B maxWidth(double pt) { return style(PdfStyle.style().set("max-width",Double.toString(pt))); }
        public B minHeight(double pt) { return style(PdfStyle.style().set("min-height",Double.toString(pt))); }
        public B maxHeight(double pt) { return style(PdfStyle.style().set("max-height",Double.toString(pt))); }
        public B fixedHeight(double pt) { return style(PdfStyle.style().set("height",Double.toString(pt))); }

        public B radius(double v) { return style(PdfStyle.style().radius(v)); }
        public B radius(String v) { return style(PdfStyle.style().radius(v)); }
        public B radius(double a,double b,double c,double d) { return style(PdfStyle.style().radius(a,b,c,d)); }
        public B radius(String a,String b,String c,String d) { return style(PdfStyle.style().radius(a,b,c,d)); }
        public B radiusTop(double v) { return style(PdfStyle.style().radiusTop(v)); }
        public B radiusTop(String v) { return style(PdfStyle.style().radiusTop(v)); }
        public B radiusBottom(double v) { return style(PdfStyle.style().radiusBottom(v)); }
        public B radiusBottom(String v) { return style(PdfStyle.style().radiusBottom(v)); }
        public B clip(boolean v) { return style(PdfStyle.style().clip(v)); }
        public B radiusTopLeft(double v) { return style(PdfStyle.style().radiusTopLeft(v)); }
        public B radiusTopLeft(String v) { return style(PdfStyle.style().radiusTopLeft(v)); }
        public B radiusTopRight(double v) { return style(PdfStyle.style().radiusTopRight(v)); }
        public B radiusTopRight(String v) { return style(PdfStyle.style().radiusTopRight(v)); }
        public B radiusBottomRight(double v) { return style(PdfStyle.style().radiusBottomRight(v)); }
        public B radiusBottomRight(String v) { return style(PdfStyle.style().radiusBottomRight(v)); }
        public B radiusBottomLeft(double v) { return style(PdfStyle.style().radiusBottomLeft(v)); }
        public B radiusBottomLeft(String v) { return style(PdfStyle.style().radiusBottomLeft(v)); }
        public B gradient(String top,String bottom) { return style(PdfStyle.style().gradient(top,bottom)); }
        public B shadow() { return style(PdfStyle.style().shadow()); }
        public B shadow(Shadow value) { return style(PdfStyle.style().shadow(value)); }
        public B shadow(Consumer<Shadow.Builder> config) { return style(PdfStyle.style().shadow(config)); }
        public B noShadow() { return style(PdfStyle.style().noShadow()); }
        double ratio;
        boolean fill;
        public B fixedWidth(double pt) {
            positive(pt);
            return minWidth(pt).maxWidth(pt).basis(fixed(pt));
        }
        @SuppressWarnings("unchecked")
        public B aspectRatio(double widthOverHeight) { ratio=positive(widthOverHeight); return (B)this; }
        @SuppressWarnings("unchecked")
        public B fillRemaining() { fill=true; return (B)this; }

        int span=1;
        @SuppressWarnings("unchecked")
        public B colSpan(int count) {
            if (count<1) throw new IllegalArgumentException("Grid span must be positive");
            span=count;
            return (B)this;
        }

        double[] margin;
        @SuppressWarnings("unchecked")
        private B edgeMargin(int side,double value) {
            if (margin==null) margin=new double[4];
            margin[side]=nonnegative(value);
            return (B)this;
        }
        public B margin(double all) { return margin(all,all); }
        public B margin(double y,double x) { return margin(y,x,y,x); }
        public B margin(double t,double r,double b,double l) {
            return marginTop(t).marginRight(r).marginBottom(b).marginLeft(l);
        }
        public B margin(String all) { return margin(points(all)); }
        public B margin(String y,String x) { return margin(points(y),points(x)); }
        public B margin(String t,String r,String b,String l) {
            return margin(points(t),points(r),points(b),points(l));
        }
        public B marginTop(double v) { return edgeMargin(0,v); }
        public B marginTop(String v) { return marginTop(points(v)); }
        public B marginRight(double v) { return edgeMargin(1,v); }
        public B marginRight(String v) { return marginRight(points(v)); }
        public B marginBottom(double v) { return edgeMargin(2,v); }
        public B marginBottom(String v) { return marginBottom(points(v)); }
        public B marginLeft(double v) { return edgeMargin(3,v); }
        public B marginLeft(String v) { return marginLeft(points(v)); }
        public B marginX(double v) { return marginLeft(v).marginRight(v); }
        public B marginX(String v) { return marginX(points(v)); }
        public B marginY(double v) { return marginTop(v).marginBottom(v); }
        public B marginY(String v) { return marginY(points(v)); }

        Overflow overflow = Overflow.ERROR;
        double minScale = .5;

        @SuppressWarnings("unchecked")
        public B overflow(Overflow value) {
            if (value==Overflow.ELLIPSIS && !(this instanceof Text))
                throw new IllegalArgumentException("ELLIPSIS requires text");
            overflow=Objects.requireNonNull(value);
            return (B)this;
        }

        public B shrinkToFit(double minimum) {
            if (positive(minimum)>1) throw new IllegalArgumentException("Scale must be in (0,1]");
            minScale=minimum;
            return overflow(Overflow.SHRINK);
        }

        boolean together, keep, avoid;

        @SuppressWarnings("unchecked")
        public B id(String name) {
            if (name.trim().isEmpty()) throw new IllegalArgumentException("Empty component id");
            id = name;
            return (B)this;
        }

        @SuppressWarnings("unchecked")
        public B avoidBreak() { avoid=true; together=false; return (B)this; }

        @SuppressWarnings("unchecked")
        public B keepTogether() { avoid=false; together = true; return (B)this; }

        @SuppressWarnings("unchecked")
        public B keepWithNext() { keep = true; return (B)this; }

        String label() { return id == null ? element : element + "#" + id; }

        void checkHeight(PdfWeave pdf, double height) {
            if (pdf.clipping == 0 && height > pdf.atomicLimit + .001)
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

        void defaults(Style s) {}

        Style style(PdfWeave pdf, Style parent) {
            Style s = pdf.styles.resolve(parent, element, classes);
            defaults(s);
            s.label = label();
            if (margin!=null) s.margin=margin.clone();
            s.ratio=ratio;
            s.overflow=overflow;
            s.minScale=minScale;
            if (inline != null) inline.apply(s);
            applyPadding(s);
            return s;
        }

        Box measure(PdfWeave pdf, Style parent, double width) {
            Style s = style(pdf, parent);
            width = s.constrain(width);
            boolean clip = s.fixedHeight>0 || s.maxHeight>0;
            if (clip) pdf.clipping++;
            try { return content(pdf, s, s.inner(width)).wrap(s, width); }
            finally { if (clip) pdf.clipping--; }
        }

        abstract Box content(PdfWeave pdf, Style style, double width);

        void flow(Flow flow) {
            flow.atomic(this);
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

    public static Heading heading(int level,String anchor,String title) {
        return new Heading(level,anchor,title,true);
    }
    public static Heading bookmark(int level,String anchor,String title) {
        return new Heading(level,anchor,title,false);
    }
    public static TableOfContents toc(Heading... plan) { return new TableOfContents(plan); }
    public static PageReference pageRef(String anchor) { return new PageReference(Objects.requireNonNull(anchor)); }
    public static PageReference totalPages() { return new PageReference(null); }

    public static Code code(String source) { return new Code(source); }
    public static Card card(Component... children) { return new Card(children); }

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
        Map<Integer,PdfStyle> paragraphs;
        int limit = Integer.MAX_VALUE;
        boolean dots;

        public Text maxLines(int n) { positive(n); limit = n; return this; }
        public Text ellipsis() { dots = true; return this; }
        public Text justifyLastLine(boolean flag) { return style(PdfStyle.style().justifyLastLine(flag)); }
        public Text firstLineIndent(double v) { return style(PdfStyle.style().firstLineIndent(v)); }
        public Text hangingIndent(double v) { return style(PdfStyle.style().hangingIndent(v)); }
        public Text letterSpacing(double v) { return style(PdfStyle.style().letterSpacing(v)); }
        public Text wordSpacing(double v) { return style(PdfStyle.style().wordSpacing(v)); }
        public Text paragraphGap(double v) { return style(PdfStyle.style().paragraphGap(v)); }
        public Text lineHeight(double v) { return style(PdfStyle.style().lineHeight(v)); }
        public Text justifyLimit(double v) { return style(PdfStyle.style().justifyLimit(v)); }
        public Text underline(boolean value) { return style(PdfStyle.style().underline(value)); }
        public Text underline(TextDecoration value) { return style(PdfStyle.style().underline(value)); }
        public Text underline(Consumer<TextDecoration.Builder> fn) { return underline(TextDecoration.of(fn)); }
        public Text strikeThrough(boolean value) { return style(PdfStyle.style().strikeThrough(value)); }
        public Text strikeThrough(TextDecoration value) { return style(PdfStyle.style().strikeThrough(value)); }
        public Text strikeThrough(Consumer<TextDecoration.Builder> fn) { return strikeThrough(TextDecoration.of(fn)); }
        public Text underline() { return style(PdfStyle.style().underline()); }
        public Text strikeThrough() { return style(PdfStyle.style().strikeThrough()); }
        public Text justifyLastLine() { return style(PdfStyle.style().justifyLastLine()); }
        public Text superscript() { return style(PdfStyle.style().superscript()); }
        public Text subscript() { return style(PdfStyle.style().subscript()); }
        public Text superscript(String value) { return span(value, PdfStyle.style().superscript()); }
        public Text subscript(String value) { return span(value, PdfStyle.style().subscript()); }
        public Text underline(String value) { return span(value, PdfStyle.style().underline()); }
        public Text strikeThrough(String value) { return span(value, PdfStyle.style().strikeThrough()); }


        /** Horizontal slot width inside row or columns. */
        public Text width(double pt) { return basis(fixed(pt)); }
        public Text width(String value) {
            String v=value.trim();
            return basis(v.endsWith("%") ? percent(Double.parseDouble(v.substring(0,v.length()-1))) : fixed(v));
        }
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

        Style paragraphStyle(PdfWeave pdf, Style base, int index) {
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

        public Text wingdings(int set,int slot) {
            return span(Wingdings.code(slot),PdfStyle.style().font(Wingdings.family(set)));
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

        public Text inlineCode(String value) {
            return span(value,PdfStyle.style().font("Courier").background("#eff1f4"));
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
            return new TextLayout(this,pdf,s).measure(w);
        }

        @Override
        void flow(Flow f) {
            Style s = f.current;
            new TextLayout(this,f.pdf,s).flow(f,orphans,widows);
        }

        double[] intrinsic(PdfWeave pdf, Style s) {
            return new TextLayout(this,pdf,s).intrinsic();
        }
    }

    static final class Run {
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

    public static Group stack(double gap, Component... children) {
        return new Group(null, gap, children);
    }

    /** Atomic horizontal group. Unconstrained text takes its natural width. */
    public enum Area { PAGE, MARGIN, BODY }
    public enum Position {
        TOP_LEFT, TOP_CENTER, TOP_RIGHT,
        CENTER_LEFT, CENTER, CENTER_RIGHT,
        BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT;
        double x(double remaining) { return (ordinal()%3)*remaining/2; }
        double y(double remaining) { return (ordinal()/3)*remaining/2; }
    }

    public static Layer place(Position position,Component component) {
        return new Layer(position,component);
    }
    public static Layer center(Component component) { return place(Position.CENTER,component); }
    public static Layer bottomRight(Component component) { return place(Position.BOTTOM_RIGHT,component); }

    public static final class Layer {
        final Position position;
        final Component component;
        double dx,dy,width,rotation,opacity=1;
        int order;
        public Layer zIndex(int z) { order=z; return this; }
        public Layer rotate(double degrees) { rotation=finite(degrees); return this; }
        public Layer opacity(double value) {
            if (nonnegative(value)>1) throw new IllegalArgumentException("Opacity exceeds 1");
            opacity=value;
            return this;
        }
        Box paint(Box b,double w) {
            if (rotation==0 && opacity==1) return b;
            double angle=rotation,alpha=opacity;
            return new Box(b.h,b.baseline,(c,x,y)->c.layer(x+w/2,y+b.h/2,angle,alpha,()->b.draw(c,x,y)));
        }
        Layer(Position position,Component component) {
            this.position=Objects.requireNonNull(position);
            this.component=Objects.requireNonNull(component);
        }
        public Layer offset(double x,double y) { dx=finite(x); dy=finite(y); return this; }
        public Layer width(double w) { width=positive(w); return this; }
        public Layer width(String w) { return width(points(w)); }
    }

    public static Overlay overlay(Component base,Layer... layers) { return new Overlay(base,layers); }

    public static final class Overlay extends Block<Overlay> {
        private final Component base;
        private final Layer[] layers;
        Overlay(Component base,Layer[] layers) {
            super("overlay");
            this.base=Objects.requireNonNull(base);
            this.layers=layers.clone();
            Arrays.sort(this.layers,Comparator.comparingInt(l->l.order));
        }
        Box content(PdfWeave pdf,Style style,double width) {
            Box background=pdf.render(base).measure(pdf,style,width);
            if (background==Box.HIDDEN) return background;
            List<Box> boxes=new ArrayList<>();
            List<Box> behind=new ArrayList<>();
            for (Layer layer:layers) {
                Block<?> block=pdf.render(layer.component);
                double w=layer.width>0 ? layer.width : Grid.preferred(block,pdf,style,width);
                Box b=block.measure(pdf,style,w);
                if (b==Box.HIDDEN) continue;
                double x=layer.position.x(width-w)+layer.dx;
                double y=layer.position.y(background.h-b.h)+layer.dy;
                if (x<-.001 || y<-.001 || x+w>width+.001 || y+b.h>background.h+.001)
                    throw new IllegalArgumentException("Layer outside overlay bounds");
                (layer.order<0 ? behind : boxes).add(layer.paint(b,w).shift(x,y));
            }
            return new Box(background.h,background.baseline,(c,x,y)->{
                for (Box layer:behind) layer.draw(c,x,y);
                background.draw(c,x,y);
                for (Box layer:boxes) layer.draw(c,x,y);
            });
        }
    }

    public static final class LayoutContext {
        private final double width;
        private final double available, bodyWidth, bodyHeight;
        private final PageContext page;
        private final int fragment;
        LayoutContext(double width,PdfWeave pdf) {
            this.width=width;
            Flow f=pdf.measuring;
            PageFrame frame=f==null ? null : f.physical();
            page=frame==null ? null : frame.context;
            available=f==null || f.page.height==0 ? Double.NaN : Math.max(0,f.remaining());
            bodyWidth=frame==null ? width : frame.bodyWidth;
            bodyHeight=frame==null || f.page.height==0 ? Double.NaN : frame.capacity;
            fragment=f==null ? 1 : f.fragment();
        }
        public PageContext page() { return page; }
        public int fragmentNumber() { return fragment; }
        public double availableHeight() { return available; }
        public double bodyWidth() { return bodyWidth; }
        public double bodyHeight() { return bodyHeight; }
        public double width() { return width; }
    }

    /** Select an atomic layout. The factory may be called again at a different width. */
    public static Responsive responsive(java.util.function.Function<LayoutContext,Component> factory) {
        return new Responsive(factory);
    }

    public static final class Responsive extends Block<Responsive> {
        private final java.util.function.Function<LayoutContext,Component> factory;
        Responsive(java.util.function.Function<LayoutContext,Component> factory) {
            super("responsive");
            this.factory=Objects.requireNonNull(factory);
        }
        Box content(PdfWeave pdf,Style style,double width) {
            // Different branches may visit completely different providers.
            Remeasure outer=pdf.active;
            try {
                pdf.active=null;
                return factory.apply(new LayoutContext(width,pdf)).render().measure(pdf,style,width);
            } finally { pdf.active=outer; }
        }
    }

    public static Grid wrap(Component... children) { return new Grid(0,Arrays.asList(children)); }
    public static Grid wrap(Iterable<? extends Component> children) { return new Grid(0,children); }
    public static Grid grid(int columns,Component... children) { return grid(columns,Arrays.asList(children)); }
    public static Grid grid(int columns,Iterable<? extends Component> children) {
        if (columns<1) throw new IllegalArgumentException("Grid needs at least one column");
        return new Grid(columns,children);
    }

    public static Group row(Component... children) { return row(0,children); }

    public static Group row(double gap, Component... children) {
        double[] weights = new double[children.length];
        Arrays.fill(weights,1);
        return new Group("row",weights,gap,children);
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

    public enum AlignItems { START, CENTER, END, BASELINE, STRETCH }
    public enum JustifyContent { START, CENTER, END, SPACE_BETWEEN, SPACE_AROUND }

    public static final class Group extends Block<Group> {
        final double[] weights;
        double gap;
        public Group gap(double value) { gap = nonnegative(value); return this; }

        final Component[] children;
        AlignItems alignment = AlignItems.START;
        JustifyContent justify = JustifyContent.START;

        public Group alignItems(AlignItems value) {
            alignment = Objects.requireNonNull(value);
            return this;
        }

        public Group justifyContent(JustifyContent value) {
            justify = Objects.requireNonNull(value);
            return this;
        }


        Group(double[] weights, double gap, Component[] children) {
            this(weights == null ? "stack" : "columns",weights,gap,children);
        }

        Group(String element,double[] weights,double gap,Component[] children) {
            super(element);
            this.weights = weights;
            this.gap = nonnegative(gap);
            this.children = children.clone();
        }

        Box content(PdfWeave pdf, Style s, double w) {
            return ContainerLayout.measure(this,pdf,s,w);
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

    /** Flexible slot in a row or in the root body of a fixed page. */
    public static Spacer spacer() { return spacer(1); }
    public static Spacer spacer(double weight) { return new Spacer(positive(weight)); }

    public static final class Spacer extends Block<Spacer> {
        Spacer(double weight) { super("spacer"); flex=weight; }
        Box content(PdfWeave pdf,Style style,double width) {
            return new Box(0,(c,x,y)->{});
        }
        @Override void flow(Flow f) { f.spacer(flex); }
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

    /** How intrinsic image dimensions map into a frame. */
    public enum Fit { CONTAIN, COVER, FIT_WIDTH, FIT_HEIGHT, SCALE_DOWN, NONE, FILL }

    public static final class Picture extends Visual<Picture> {
        BufferedImage image;
        Svg svg;
        final double aspectRatio;
        final double sourceWidth;
        double width, height, zoom = 1, anchorX = .5, anchorY = .5;
        Fit fit;
        boolean scaled;

        Picture(BufferedImage image) {
            super("image");
            this.image = image;
            sourceWidth = image.getWidth();
            aspectRatio = (double) image.getHeight() / image.getWidth();
        }

        Picture(Svg svg) {
            super("image");
            this.svg = svg;
            sourceWidth = svg.width;
            aspectRatio = svg.height / svg.width;
        }

        private Picture(Picture resource) {
            super("image");
            svg = resource.svg;
            image = resource.image;
            aspectRatio = resource.aspectRatio;
            sourceWidth = resource.sourceWidth;
        }

        Picture view() { return new Picture(this); }

        public Picture fit(Fit value) { fit = Objects.requireNonNull(value); return this; }
        public Picture fitWidth() { return fit(Fit.FIT_WIDTH); }
        public Picture fitHeight() { return fit(Fit.FIT_HEIGHT); }
        public Picture cover() { return fit(Fit.COVER); }
        public Picture contain() { return fit(Fit.CONTAIN); }
        public Picture scaleDown() { return fit(Fit.SCALE_DOWN); }

        /** Uniform zoom. With no explicit dimensions this scales the intrinsic size. */
        public Picture scale(double factor) {
            zoom = positive(factor);
            scaled = true;
            return this;
        }

        /** Align the image in its frame. (0,0) is top left, (.5,.5) is center. */
        public Picture position(double x, double y) {
            if (nonnegative(x)>1 || nonnegative(y)>1)
                throw new IllegalArgumentException("Image position must be in [0,1]");
            anchorX = x;
            anchorY = y;
            return this;
        }

        public Picture height(String value) { return height(points(value)); }
        public Picture height(double h) {
            height = positive(h);
            width = 0;
            return this;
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

        double preferred(double available) {
            if (width > 0) return width;
            if (height > 0) return height / aspectRatio;
            if (scaled || fit == Fit.NONE || fit == Fit.SCALE_DOWN) return sourceWidth;
            return available;
        }

        double naturalWidth(double fallback) {
            return preferred(fallback) * (width>0 && height>0 ? 1 : zoom);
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
            return PictureLayout.measure(this,s,w);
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
        private Object payload;

        /** Optional original value retained for page-local subtotal callbacks. */
        public Cell data(Object value) { payload=value; return this; }
        public <T> T dataAs(Class<T> type) { return type.cast(payload); }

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
                    PdfStyle common, PdfStyle stripe, PdfStyle column) {
            return CellLayout.resolve(this,pdf,parent,header,defaults,common,stripe,column);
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
