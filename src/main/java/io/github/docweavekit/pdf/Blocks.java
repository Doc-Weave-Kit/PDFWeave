package io.github.docweavekit.pdf;

import io.github.docweavekit.pdf.Fonts.Glyph;
import io.github.docweavekit.pdf.Styles.Style;

import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import javax.imageio.ImageIO;

/** Code-only component factories. All lengths are PDF points. */
public final class Blocks {
    private Blocks() {}

    static double positive(double v) {
        if (!(v > 0 && Double.isFinite(v)))
            throw new IllegalArgumentException("Expected a positive length: " + v);
        return v;
    }

    static double nonnegative(double v) {
        if (v == 0) return v;
        return positive(v);
    }

    public abstract static class Block<B extends Block<B>> implements Component {
        final String element;
        String classes = "";

        Block(String element) {
            this.element = element;
        }

        @SuppressWarnings("unchecked")
        public B css(String classes) {
            this.classes = classes;
            return (B) this;
        }

        public final Block<?> render() {
            return this;
        }

        final Box measure(PdfWeave pdf, Style parent, double width) {
            Style s = pdf.styles.resolve(parent, element, classes);
            return content(pdf, s, s.inner(width)).wrap(s, width);
        }

        abstract Box content(PdfWeave pdf, Style style, double width);

        void flow(Flow flow) {
            flow.add(measure(flow.pdf, flow.root, flow.width));
        }
    }

    public static Text text(String value) {
        return new Text().add(value);
    }

    public static Text rich() {
        return new Text();
    }

    public static final class Text extends Block<Text> {
        final List<Run> runs = new ArrayList<>();

        Text() {
            super("text");
        }

        public Text add(String value) {
            return span(value, "");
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
            return Box.stack(lines(pdf, s, w), 0);
        }

        @Override
        void flow(Flow f) {
            Style s = f.pdf.styles.resolve(f.root, element, classes);
            List<Box> lines = lines(f.pdf, s, s.inner(f.width));
            int start = 0;
            while (start < lines.size()) {
                int end = start;
                double h = 0;
                while (end < lines.size()
                        && s.height(h + lines.get(end).h) <= f.remaining() + 0.001)
                    h += lines.get(end++).h;
                if (end == start) {
                    f.next();
                    continue;
                }
                f.add(Box.stack(lines.subList(start, end), 0).wrap(s, f.width));
                start = end;
                if (start < lines.size()) f.next();
            }
        }

        private List<Box> lines(PdfWeave pdf, Style s, double width) {
            List<Box> result = new ArrayList<>();
            Line line = new Line(s);
            List<Letter> word = new ArrayList<>();
            double wordWidth = 0;
            for (Run r : runs) {
                Style st = pdf.styles.resolve(s, "span", r.css);
                Fonts.Face face = pdf.fonts.get(st.family, st.bold, st.italic);
                String value =
                        r.value.replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ");
                for (int pos = 0; pos < value.length(); ) {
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
                        if (line.width + wordWidth > width + .001 && line.width > 0 && cp != 32) {
                            result.add(line.box(width));
                            line = new Line(s);
                        }
                        for (Letter item : word) {
                            if (item.g.cp == 32 && line.width + item.width > width) continue;
                            if (line.width + item.width > width + .001) {
                                result.add(line.box(width));
                                line = new Line(s);
                            }
                            line.add(item);
                        }
                        word.clear();
                        wordWidth = 0;
                        if (cp == '\n') {
                            result.add(line.box(width));
                            line = new Line(s);
                        }
                    }
                }
            }
            result.add(line.box(width));
            return result;
        }
    }

    private static final class Run {
        final String value, css, action;

        Run(String value, String css, String action) {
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

        Box box(double area) {
            double dx =
                    s.align.equals("center")
                            ? (area - width) / 2
                            : s.align.equals("right") ? area - width : 0;
            return new Box(
                    h,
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
                                i++;
                            }
                            c.fill(first.style.bg, x, y, w, h);
                            c.text(font, codes.toString(), x, baseline, first.style);
                            if (first.action != null) {
                                c.link(first.action, x, y, w, h);
                                c.line(
                                        first.style.color,
                                        .55,
                                        x,
                                        baseline + 1.5,
                                        x + w,
                                        baseline + 1.5);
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
                for (Component child : children) boxes.add(child.render().measure(pdf, s, w));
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

    public static final class Picture extends Block<Picture> {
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
            if (svg == null) c.image(image, x, y, w, h);
            else c.vector(svg, x, y, w, h);
        }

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

    public static final class Cell {
        final Component value;
        String classes = "", bg;
        int rows = 1, cols = 1;
        final Boolean[] edges = new Boolean[4];

        Cell(Component value) {
            this.value = value;
        }

        public Cell css(String classes) {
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

        Style style(PdfWeave pdf, Style parent, boolean header) {
            Style s = pdf.styles.resolve(parent, header ? "th" : "td", classes);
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
