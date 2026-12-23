package io.github.docweavekit.pdf;

import java.awt.Color;
import java.util.*;
import java.util.regex.*;

final class Styles {
    private final List<Rule> rules = new ArrayList<>();
    private final Map<String, String> vars = new HashMap<>();

    static final class Tag {
        final String name;
        final Set<String> classes;
        final Tag parent;

        Tag(String name, String css, Tag parent) {
            this.name = name;
            this.parent = parent;
            classes = new HashSet<>(Arrays.asList(css.split("\\s+")));
        }

        boolean matches(String part) {
            String[] s = part.split("\\.");
            if (!s[0].isEmpty() && !s[0].equals("*") && !s[0].equals(name)) return false;
            for (int i = 1; i < s.length; i++) if (!classes.contains(s[i])) return false;
            return true;
        }
    }

    private static final class Rule {
        final String[] selector;
        final String key, value;
        final int weight;

        Rule(String path, String key, String value) {
            selector = path.trim().split("\\s+");
            this.key = key;
            this.value = value;
            int score = 0;
            for (String part : selector) {
                if (part.isEmpty() || !part.matches("(?:\\*|[\\w-]+)?(?:\\.[\\w-]+)*"))
                    throw new IllegalArgumentException("Unsupported selector " + part);
                if (!part.startsWith(".") && !part.startsWith("*")) score++;
                score += 100 * (part.length() - part.replace(".", "").length());
            }
            weight = score;
        }

        boolean matches(Tag t) {
            int i = selector.length - 1;
            if (!t.matches(selector[i--])) return false;
            for (t = t.parent; i >= 0; i--) {
                while (t != null && !t.matches(selector[i])) t = t.parent;
                if (t == null) return false;
                t = t.parent;
            }
            return true;
        }
    }

    void parse(String input) {
        String css = input.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "");
        Deque<List<String>> levels = new ArrayDeque<>();
        levels.push(Collections.singletonList(""));
        int start = 0;
        for (int i = 0; i < css.length(); i++) {
            char c = css.charAt(i);
            if (c != ';' && c != '{' && c != '}') continue;
            String token = css.substring(start, i).trim();
            start = i + 1;
            if (c == '{') {
                List<String> paths = new ArrayList<>();
                for (String parent : levels.peek())
                    for (String part : token.split(","))
                        paths.add(
                                (part.contains("&")
                                                ? part.replace("&", parent)
                                                : parent + " " + part)
                                        .trim());
                levels.push(paths);
            } else {
                if (!token.isEmpty()) {
                    int k = token.indexOf(':');
                    if (k < 1) throw new IllegalArgumentException("Expected property: " + token);
                    String key = token.substring(0, k).trim(),
                            value = token.substring(k + 1).trim();
                    Matcher m = Pattern.compile("\\$[\\w-]+").matcher(value);
                    StringBuffer buffer = new StringBuffer();
                    while (m.find()) {
                        if (!vars.containsKey(m.group()))
                            throw new IllegalArgumentException("Unknown " + m.group());
                        m.appendReplacement(buffer, Matcher.quoteReplacement(vars.get(m.group())));
                    }
                    m.appendTail(buffer);
                    value = buffer.toString();
                    if (key.startsWith("$")) vars.put(key, value);
                    else {
                        if (levels.size() == 1)
                            throw new IllegalArgumentException("Missing selector");
                        new Style().set(key, value);
                        for (String path : levels.peek()) rules.add(new Rule(path, key, value));
                    }
                }
                if (c == '}') {
                    if (levels.size() == 1) throw new IllegalArgumentException("Extra }");
                    levels.pop();
                }
            }
        }
        if (levels.size() != 1 || !css.substring(start).trim().isEmpty())
            throw new IllegalArgumentException("Incomplete stylesheet");
        rules.sort(Comparator.comparingInt(r -> r.weight));
    }

    Style resolve(Style parent, String element, String classes) {
        Style s = new Style();
        s.tag = new Tag(element, classes, parent == null ? null : parent.tag);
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
        for (Rule rule : rules) if (rule.matches(s.tag)) s.set(rule.key, rule.value);
        return s;
    }

    static double length(String s) {
        double v = Double.parseDouble(s.replaceFirst("(pt|px)$", ""));
        if (!Double.isFinite(v) || v < 0) throw new IllegalArgumentException(s);
        return v;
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

        Stroke(String spec) {
            for (String part : spec.split("\\s+")) {
                if (part.equals("solid")) continue;
                if (part.equals("none") || part.equals("hidden")) visible = false;
                else if (part.matches("[.0-9]+(pt|px)?")) width = length(part);
                else color = color(part);
            }
        }
    }

    static final class Style {
        Tag tag;
        String family = "Helvetica", align = "left", vertical = "middle";
        double size = 11, leading = 1.35, min;
        boolean bold, italic, wrap = true;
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

        void set(String k, String v) {
            switch (k) {
                case "font-family":
                    family = v.replace("\"", "").replace("'", "");
                    break;
                case "font-size":
                    size = length(v);
                    if (size == 0) throw new IllegalArgumentException(k);
                    break;
                case "font-weight":
                    if (!v.matches("normal|bold|[1-9]00")) throw new IllegalArgumentException(v);
                    bold = v.equals("bold") || v.matches("[6-9]00");
                    break;
                case "font-style":
                    if (!v.matches("normal|italic")) throw new IllegalArgumentException(v);
                    italic = v.equals("italic");
                    break;
                case "line-height":
                    leading = Double.parseDouble(v);
                    if (!(leading > 0 && Double.isFinite(leading)))
                        throw new IllegalArgumentException(v);
                    break;
                case "color":
                    color = Objects.requireNonNull(color(v));
                    break;
                case "background":
                case "background-color":
                    bg = color(v);
                    break;
                case "line-gap":
                    lineGap = length(v);
                    break;
                case "white-space":
                    if (!v.matches("normal|nowrap")) throw new IllegalArgumentException(v);
                    wrap = !v.equals("nowrap");
                    break;
                case "min-width":
                    minWidth = length(v);
                    break;
                case "max-width":
                    maxWidth = Blocks.positive(length(v));
                    break;
                case "border-radius":
                    radius = length(v);
                    break;
                case "tree-align":
                case "node-align":
                case "level-align":
                case "tree-direction":
                case "level-gap":
                case "sibling-gap":
                case "node-width":
                case "min-node-height":
                    Tree.validateOption(k, v);
                    option(k, v);
                    break;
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
                    option(k, v);
                    break;
                case "min-height":
                    min = length(v);
                    break;
                case "text-align":
                    if (!v.matches("left|right|center")) throw new IllegalArgumentException(v);
                    align = v;
                    break;
                case "vertical-align":
                    if (!v.matches("top|middle|bottom|baseline"))
                        throw new IllegalArgumentException(v);
                    vertical = v;
                    break;
                case "padding":
                    String[] p = v.split("\\s+");
                    if (p.length > 4) throw new IllegalArgumentException(v);
                    pad[0] = length(p[0]);
                    pad[1] = p.length > 1 ? length(p[1]) : pad[0];
                    pad[2] = p.length > 2 ? length(p[2]) : pad[0];
                    pad[3] = p.length > 3 ? length(p[3]) : pad[1];
                    break;
                default:
                    if (k.startsWith("padding-") && SIDES.contains(k.substring(8))) {
                        pad[SIDES.indexOf(k.substring(8))] = length(v);
                    } else if (k.equals("border") || k.startsWith("border-")) {
                        border(k, v);
                    } else throw new IllegalArgumentException("Unsupported property " + k);
            }
        }

        private static final List<String> SIDES = Arrays.asList("top", "right", "bottom", "left");

        private void border(String key, String value) {
            String[] parts = key.split("-", -1);
            int side = parts.length > 1 ? SIDES.indexOf(parts[1]) : -1;
            int at = side < 0 ? 1 : 2;
            if (parts.length > at + 1) throw new IllegalArgumentException(key);
            for (int i = 0; i < 4; i++) {
                if (side >= 0 && i != side) continue;
                if (parts.length == at) {
                    edge[i] = new Stroke(value);
                    continue;
                }
                if (edge[i] == null) {
                    edge[i] = new Stroke("none");
                }
                switch (parts[at]) {
                    case "color":
                        edge[i].color = color(value);
                        break;
                    case "width":
                        edge[i].width = length(value);
                        break;
                    case "style":
                        if (!value.matches("solid|hidden|none"))
                            throw new IllegalArgumentException(value);
                        edge[i].visible = value.equals("solid");
                        break;
                    default:
                        throw new IllegalArgumentException(key);
                }
            }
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
