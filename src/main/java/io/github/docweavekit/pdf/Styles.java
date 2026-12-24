package io.github.docweavekit.pdf;

import java.awt.Color;
import java.util.*;
import java.util.function.Consumer;


final class Styles {
    private final List<Theme.Entry> defaults = new ArrayList<>();
    void add(Theme theme) { theme.appendTo(defaults); }

    Style resolve(Style parent, String element, String classes) {
        Style s = new Style();
        s.element = element;
        s.roles = classes.isEmpty() ? Collections.emptySet() :
                new LinkedHashSet<>(Arrays.asList(classes.split("\\s+")));
        s.context = parent == null ? Collections.emptySet() : parent.context;
        if (!s.roles.isEmpty()) {
            s.context = new HashSet<>(s.context);
            s.context.addAll(s.roles);
        }
        if (parent != null) {
            s.family = parent.family;
            s.bold = parent.bold;
            s.italic = parent.italic;
            s.color = parent.color;
            s.size = parent.size;
            s.leading = parent.leading;
            s.align = parent.align;
            s.wrap = parent.wrap;
            s.lineGap = parent.lineGap;
        }
        if (element.equals("node")) {
            s.align = "center";
            Arrays.fill(s.pad, 8);
            s.bg = new Color(0xeaf3fa);
        }
        if (element.equals("td") || element.equals("th")) {
            s.vertical = "baseline";
            Arrays.fill(s.pad, 5);
            if (element.equals("th")) s.bold = true;
        }
        for (Theme.Entry entry : defaults) entry.apply(s, element, parent);
        return s;
    }

    static double length(String s) {
        return Lengths.points(s);
    }

    static Color color(String v) {
        if ("transparent".equals(v) || "none".equals(v)) return null;
        if (v.matches("#[0-9a-fA-F]{3}")) v = v.replaceAll("([0-9a-fA-F])", "$1$1");
        if (v.startsWith("#") && v.length() == 7) return Color.decode(v);
        switch (v.toLowerCase(Locale.ROOT)) {
            case "black":
                return Color.BLACK;
            case "white":
                return Color.WHITE;
            case "gray":
            case "grey":
                return Color.GRAY;
            case "red":
                return Color.RED;
            case "green":
                return new Color(0x008000);
            case "blue":
                return Color.BLUE;
            case "yellow":
                return Color.YELLOW;
            case "orange":
                return new Color(0xffa500);
            default:
                throw new IllegalArgumentException("Unsupported color " + v);
        }
    }

    static final class Stroke {
        boolean visible = true;
        double width = 1;
        Color color = Color.BLACK;

        Stroke(Stroke other) {
            visible = other.visible;
            color = other.color;
            width = other.width;
        }

        Stroke(String spec) {
            for (String part : spec.split("\\s+")) {
                if (part.equals("solid")) continue;
                if (part.equals("none") || part.equals("hidden")) visible = false;
                else if (part.matches("(?i)[.0-9]+(pt|px|cm|mm|in|pc)?")) width = length(part);
                else color = color(part);
            }
        }
    }

    static final class Style {
        String element;
        Set<String> roles, context;
        String family = "Helvetica", align = "left", vertical = "middle";
        double size = 11, leading = 1.35, min;
        boolean matched, bold, italic, wrap = true;
        double minWidth, maxWidth, radius, lineGap, dx, dy;
        Map<String, String> options;

        void option(String key, String value) {
            if (options == null) options = new LinkedHashMap<>();
            options.remove(key);
            options.put(key, value);
        }

        String optionOr(String key, String fallback) {
            return options == null ? fallback : options.getOrDefault(key, fallback);
        }

        Color color = new Color(0x182c40), bg;
        final double[] pad = new double[4];
        final Stroke[] edge = new Stroke[4];

        static Consumer<Style> compile(String k, String v) {
            switch (k) {
                case "font-family":
                    String family = v.trim().replace("\"", "").replace("'", "");
                    if (family.isEmpty()) throw new IllegalArgumentException("Empty font alias");
                    if (family.indexOf(',') >= 0)
                        for (String name : family.split(",",-1))
                            if (name.trim().isEmpty()) throw new IllegalArgumentException("Empty font alias");
                    return s -> s.family = family;
                case "font-size":
                    double size = length(v);
                    if (size == 0) throw new IllegalArgumentException(k);
                    return s -> s.size = size;
                case "font-weight":
                    if (!v.matches("normal|bold|[1-9]00")) throw new IllegalArgumentException(v);
                    boolean bold = v.equals("bold") || v.matches("[6-9]00");
                    return s -> s.bold = bold;
                case "font-style":
                    if (!v.matches("normal|italic")) throw new IllegalArgumentException(v);
                    boolean italic = v.equals("italic");
                    return s -> s.italic = italic;
                case "line-height":
                    double leading = Double.parseDouble(v);
                    if (!(leading > 0 && Double.isFinite(leading)))
                        throw new IllegalArgumentException(v);
                    return s -> s.leading = leading;
                case "color":
                    Color color = Objects.requireNonNull(color(v));
                    return s -> s.color = color;
                case "background":
                case "background-color":
                    Color bg = color(v);
                    return s -> s.bg = bg;
                case "line-gap":
                    double lineGap = length(v);
                    return s -> s.lineGap = lineGap;
                case "white-space":
                    if (!v.matches("normal|nowrap")) throw new IllegalArgumentException(v);
                    boolean wrap = !v.equals("nowrap");
                    return s -> s.wrap = wrap;
                case "min-width":
                    double minWidth = length(v);
                    return s -> s.minWidth = minWidth;
                case "max-width":
                    double maxWidth = Blocks.positive(length(v));
                    return s -> s.maxWidth = maxWidth;
                case "border-radius":
                    double radius = length(v);
                    return s -> s.radius = radius;
                case "tree-align":
                case "node-align":
                case "level-align":
                case "tree-direction":
                case "level-gap":
                case "sibling-gap":
                case "node-width":
                case "min-node-height":
                    Tree.validateOption(k, v);
                    return s -> s.option(k, v);
                case "line-type":
                case "stroke":
                case "stroke-width":
                case "stroke-radius":
                case "stroke-dasharray":
                case "arrow-start":
                case "arrow-end":
                case "arrow-size":
                case "arrow-color":
                case "arrow-gap":
                case "arrow-length":
                case "arrow-width":
                    new Connector().property(k, v);
                    return s -> s.option(k, v);
                case "min-height":
                    double min = length(v);
                    return s -> s.min = min;
                case "text-align":
                    if (!v.matches("left|right|center|justify")) throw new IllegalArgumentException(v);
                    String align = v;
                    return s -> s.align = align;
                case "vertical-align":
                    if (!v.matches("top|middle|bottom|baseline"))
                        throw new IllegalArgumentException(v);
                    String vertical = v;
                    return s -> s.vertical = vertical;
                case "padding":
                    String[] p = v.split("\\s+");
                    if (p.length > 4) throw new IllegalArgumentException(v);
                    double[] pad = new double[4];
                    pad[0] = length(p[0]);
                    pad[1] = p.length > 1 ? length(p[1]) : pad[0];
                    pad[2] = p.length > 2 ? length(p[2]) : pad[0];
                    pad[3] = p.length > 3 ? length(p[3]) : pad[1];
                    return s -> System.arraycopy(pad, 0, s.pad, 0, 4);
                default:
                    if (k.startsWith("padding-") && SIDES.contains(k.substring(8))) {
                        int side = SIDES.indexOf(k.substring(8));
                        double inset = length(v);
                        return s -> s.pad[side] = inset;
                    }
                    if (k.equals("border") || k.startsWith("border-")) return border(k, v);
                    throw new IllegalArgumentException("Unsupported property " + k);
            }
        }

        private static final List<String> SIDES = Arrays.asList("top", "right", "bottom", "left");

        private static Consumer<Style> border(String key, String value) {
            String[] parts = key.split("-", -1);
            int side = parts.length > 1 ? SIDES.indexOf(parts[1]) : -1;
            int at = side < 0 ? 1 : 2;
            if (parts.length > at + 1) throw new IllegalArgumentException(key);
            // Never share mutable strokes between resolved cells or documents.
            Consumer<Stroke> patch;
            switch (parts.length == at ? "*" : parts[at]) {
                case "*":
                    Stroke stroke = new Stroke(value);
                    return s -> {
                        for (int i = 0; i < 4; i++)
                            if (side < 0 || i == side) s.edge[i] = new Stroke(stroke);
                    };
                case "color":
                    Color c = color(value);
                    patch = edge -> edge.color = c;
                    break;
                case "width":
                    double w = length(value);
                    patch = edge -> edge.width = w;
                    break;
                case "style":
                    if (!value.matches("solid|hidden|none")) throw new IllegalArgumentException(value);
                    boolean visible = value.equals("solid");
                    patch = edge -> edge.visible = visible;
                    break;
                default: throw new IllegalArgumentException(key);
            }
            return s -> {
                for (int i = 0; i < 4; i++) {
                    if (side >= 0 && side != i) continue;
                    if (s.edge[i] == null) s.edge[i] = new Stroke("none");
                    patch.accept(s.edge[i]);
                }
            };
        }

        double inner(double w) {
            return Blocks.positive(w - pad[1] - pad[3]);
        }

        double height(double content) {
            return Math.max(min, pad[0] + content + pad[2]);
        }

        double offset(double h, double content) {
            double free = h - pad[0] - pad[2] - content;
            return pad[0]
                    + (vertical.equals("top") ? 0 : vertical.equals("bottom") ? free : free / 2);
        }
    }
}
