package io.github.docweavekit.pdf;

import java.awt.Color;
import java.util.*;
import java.util.function.Consumer;


final class Styles {
    // Store rule indices, never resolved styles. Each cell still owns mutable strokes.
    private final List<Theme.Entry> defaults = new ArrayList<>();
    private final Map<String,BitSet> elements = new HashMap<>(), roles = new HashMap<>(),
            scopes = new HashMap<>();
    private final Map<List<?>,Theme.Entry[]> matches = new LinkedHashMap<>();
    private final Map<String,Set<String>> tokens = new HashMap<>();
    private static final int LIMIT = 512;

    void add(Theme theme) {
        int start = defaults.size();
        theme.appendTo(defaults);
        for (int i=start;i<defaults.size();i++) {
            Theme.Entry e = defaults.get(i);
            elements.computeIfAbsent(e.element,k->new BitSet()).set(i);
            roles.computeIfAbsent(e.role,k->new BitSet()).set(i);
            scopes.computeIfAbsent(e.scope,k->new BitSet()).set(i);
        }
        matches.clear();
    }

    private BitSet allowed(Map<String,BitSet> index,Set<String> keys) {
        BitSet selected=new BitSet();
        if (index.containsKey(null)) selected.or(index.get(null));
        for (String key:keys) if (index.containsKey(key)) selected.or(index.get(key));
        return selected;
    }

    private Theme.Entry[] matching(Style s,Style parent) {
        Set<String> ancestors=parent==null ? Collections.emptySet() : parent.context;
        List<?> key=Arrays.asList(s.element,s.roles,ancestors);
        Theme.Entry[] result=matches.get(key);
        if (result!=null) return result;
        BitSet bits=allowed(elements,Collections.singleton(s.element));
        bits.and(allowed(roles,s.roles));
        bits.and(allowed(scopes,ancestors));
        result=new Theme.Entry[bits.cardinality()];
        int pos=0;
        for (int i=bits.nextSetBit(0);i>=0;i=bits.nextSetBit(i+1)) result[pos++]=defaults.get(i);
        if (matches.size()>=LIMIT) matches.clear();
        matches.put(key,result);
        return result;
    }

    Style resolve(Style parent, String element, String classes) {
        Style s = new Style();
        s.element = element;
        if (tokens.size()>=LIMIT) tokens.clear();
        s.roles = classes.isEmpty() ? Collections.emptySet() :
                tokens.computeIfAbsent(classes,k->new LinkedHashSet<>(Arrays.asList(k.split("\\s+"))));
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
            s.firstIndent = parent.firstIndent;
            s.hanging = parent.hanging;
            s.letter = parent.letter;
            s.word = parent.word;
            s.paragraphGap = parent.paragraphGap;
            s.stretch = parent.stretch;
            s.justifyLast = parent.justifyLast;
            s.underline = parent.underline;
            s.strike = parent.strike;
            s.underlineSet=parent.underlineSet;
            s.under=parent.under;
            s.through=parent.through;
            s.script = parent.script;
            s.containerGap = parent.containerGap;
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
        if (defaults.size()<=8) {
            for (Theme.Entry entry : defaults) entry.apply(s, element, parent);
        } else {
            Theme.Entry[] rules=matching(s,parent);
            s.matched=rules.length>0;
            for (Theme.Entry entry:rules) entry.style.apply(s);
        }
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
        String pattern="solid";
        double[] dashes() {
            if (pattern.equals("dashed")) return new double[]{4*width,2*width};
            if (pattern.equals("dotted")) return new double[]{0,2.5*width};
            return null;
        }
        double width = 1;
        Color color = Color.BLACK;

        Stroke(Stroke other) {
            visible = other.visible;
            pattern = other.pattern;
            color = other.color;
            width = other.width;
        }

        Stroke(String spec) {
            for (String part : spec.split("\\s+")) {
                if (part.equals("solid") || part.equals("dashed") || part.equals("dotted")) {
                    pattern=part;
                    continue;
                }
                if (part.equals("none") || part.equals("hidden")) visible = false;
                else if (part.matches("(?i)[.0-9]+(pt|px|cm|mm|in|pc)?")) width = length(part);
                else color = color(part);
            }
        }
    }

    static final class Style implements Cloneable {
        String element;
        Set<String> roles, context;
        String family = "Helvetica", align = "left", vertical = "middle";
        double size = 11, leading = 1.35, min;
        boolean matched, bold, italic, wrap = true;
        double firstIndent, hanging, letter, word, paragraphGap, containerGap;
        double stretch = Double.POSITIVE_INFINITY;
        boolean justifyLast, underline, strike, underlineSet;
        TextDecoration under=TextDecoration.DEFAULT, through=TextDecoration.DEFAULT;
        int script;
        String label;
        Blocks.Overflow overflow=Blocks.Overflow.ERROR;
        double minScale=.5;
        double maxHeight, fixedHeight, ratio;
        boolean computed;
        double contentLimit() {
            double limit=fixedHeight>0 ? fixedHeight : maxHeight;
            return limit==0 ? Double.POSITIVE_INFINITY : limit-pad[0]-pad[2];
        }
        double minWidth, maxWidth, radius, lineGap, dx, dy;
        Shadow shadow;
        Color from,to;
        double[] corners;
        boolean clip=true;
        void corner(int i,double v) {
            if (corners==null) corners=new double[]{radius,radius,radius,radius};
            corners[i]=v;
            radius=Math.max(Math.max(corners[0],corners[1]),Math.max(corners[2],corners[3]));
        }
        Style fragment(boolean first,boolean last) {
            if (first && last) return this;
            Style s=snapshot();
            if (!first) { s.edge[0]=null; s.corner(0,0); s.corner(1,0); }
            if (!last) { s.edge[2]=null; s.corner(2,0); s.corner(3,0); }
            return s;
        }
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
        double[] pad = new double[4];
        Stroke[] edge = new Stroke[4];
        double[] margin;
        double outside(int side) { return margin==null ? 0 : margin[side]; }
        double horizontal() { return pad[1]+pad[3]+outside(1)+outside(3); }
        double verticalInsets() { return pad[0]+pad[2]+outside(0)+outside(2); }
        Style snapshot() {
            try {
                Style copy=(Style)super.clone();
                copy.pad=pad.clone();
                if (corners!=null) copy.corners=corners.clone();
                copy.edge=edge.clone();
                if (margin!=null) copy.margin=margin.clone();
                return copy;
            } catch (CloneNotSupportedException impossible) { throw new AssertionError(impossible); }
        }

        static Consumer<Style> compile(String k, String v) {
            switch (k) {
                case "first-line-indent":
                case "hanging-indent":
                case "letter-spacing":
                case "word-spacing":
                case "paragraph-gap":
                case "justify-limit":
                    double amount = length(v);
                    switch (k) {
                        case "first-line-indent": return s -> s.firstIndent = amount;
                        case "hanging-indent": return s -> s.hanging = amount;
                        case "letter-spacing": return s -> s.letter = amount;
                        case "word-spacing": return s -> s.word = amount;
                        case "paragraph-gap": return s -> s.paragraphGap = amount;
                        default: return s -> s.stretch = amount;
                    }
                case "justify-last-line":
                case "underline":
                case "strike-through":
                    if (!v.equals("true") && !v.equals("false")) throw new IllegalArgumentException(v);
                    boolean flag = Boolean.parseBoolean(v);
                    if (k.equals("underline")) return s -> { s.underlineSet=true; s.underline=flag; if (!flag) s.under=TextDecoration.DEFAULT; };
                    if (k.equals("strike-through")) return s -> { s.strike=flag; if (!flag) s.through=TextDecoration.DEFAULT; };
                    return s -> s.justifyLast = flag;
                case "script":
                    if (!v.matches("super|sub|normal")) throw new IllegalArgumentException(v);
                    int level = v.equals("super") ? 1 : v.equals("sub") ? -1 : 0;
                    return s -> s.script = level;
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
                    return s -> { s.bg=bg; s.from=s.to=null; };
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
                    return s -> { s.radius=radius; s.corners=null; };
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
                case "max-height":
                    double maximum = Blocks.positive(length(v));
                    return s -> s.maxHeight = maximum;
                case "height":
                    double fixed = Blocks.positive(length(v));
                    return s -> s.fixedHeight = fixed;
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
                    if (!value.matches("solid|hidden|none|dotted|dashed")) throw new IllegalArgumentException(value);
                    boolean visible = !value.equals("none") && !value.equals("hidden");
                    patch = edge -> { edge.visible=visible; edge.pattern=value; };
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

        double constrain(double available) {
            double w = maxWidth == 0 ? available : Math.min(maxWidth, available);
            if (w < minWidth-.001 || w <= horizontal())
                throw new IllegalArgumentException(label + " needs more width, available " + w + " pt");
            if (ratio>0) {
                double expected=(w-outside(1)-outside(3))/ratio;
                if (!Double.isFinite(expected) || (!computed && fixedHeight>0 && Math.abs(fixedHeight-expected)>.001))
                    throw new IllegalArgumentException("Conflicting aspect ratio for "+label);
                computed=true;
                fixedHeight=expected;
            }
            if ((maxHeight>0 && (min>maxHeight || fixedHeight>maxHeight || pad[0]+pad[2]>maxHeight))
                    || (fixedHeight>0 && (fixedHeight<min || pad[0]+pad[2]>fixedHeight)))
                throw new IllegalArgumentException("Conflicting height limits for " + label);
            return w;
        }

        double inner(double w) {
            return Blocks.positive(w-horizontal());
        }

        double height(double content) {
            double outer=outside(0)+outside(2);
            if (fixedHeight>0) return fixedHeight+outer;
            double natural = Math.max(min, pad[0] + content + pad[2]);
            return outer+(maxHeight > 0 ? Math.min(maxHeight,natural) : natural);
        }

        double offset(double h, double content) {
            double free = h - pad[0] - pad[2] - content;
            if (free < 0) return pad[0];
            return pad[0]
                    + (vertical.equals("top") ? 0 : vertical.equals("bottom") ? free : free / 2);
        }
    }
}
