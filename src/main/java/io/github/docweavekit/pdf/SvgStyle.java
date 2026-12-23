package io.github.docweavekit.pdf;

import org.w3c.dom.*;

import java.awt.Color;
import java.util.*;
import java.util.regex.*;

/** Presentation attributes, document CSS and element-local declarations. */
final class SvgStyle {
    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^{}]+)\\}");
    private static final Pattern PART = Pattern.compile("([.#]?)([-\\w]+|\\*)");
    private static final Set<String> PROPS =
            new HashSet<>(
                    Arrays.asList(
                            ("color display visibility opacity clip-path clip-rule mask mask-type"
                                 + " filter transform fill fill-rule fill-opacity stroke"
                                 + " stroke-width stroke-opacity stroke-linecap stroke-linejoin"
                                 + " stroke-dasharray stroke-dashoffset stroke-miterlimit"
                                 + " vector-effect paint-order stop-color stop-opacity flood-color"
                                 + " flood-opacity font-size font-family font-weight font-style"
                                 + " text-anchor dominant-baseline letter-spacing marker-start"
                                 + " marker-mid marker-end")
                                    .split(" ")));
    private final List<Rule> rules = new ArrayList<>();

    private static final class Rule {
        final String[] path;
        final Map<String, String> declarations;
        int score;

        Rule(String selector, String body) {
            path = selector.trim().replace(">", " > ").split("\\s+");
            declarations = parse(body);
            Matcher m = PART.matcher(selector);
            while (m.find())
                score +=
                        m.group(1).equals("#")
                                ? 10000
                                : m.group(1).equals(".") ? 100 : m.group().equals("*") ? 0 : 1;
        }

        boolean matches(Element e) {
            int i = path.length - 1;
            if (!matchesOne(e, path[i--])) return false;
            Node parent = e.getParentNode();
            while (i >= 0) {
                boolean direct = path[i].equals(">");
                if (direct && --i < 0) return false;
                while (parent instanceof Element && !matchesOne((Element) parent, path[i])) {
                    if (direct) return false;
                    parent = parent.getParentNode();
                }
                if (!(parent instanceof Element)) return false;
                parent = parent.getParentNode();
                i--;
            }
            return true;
        }

        private boolean matchesOne(Element e, String selector) {
            Matcher m = PART.matcher(selector);
            int pos = 0;
            while (m.find()) {
                if (m.start() != pos) return false;
                pos = m.end();
                String value = m.group(2);
                if (m.group(1).equals("#")) {
                    if (!value.equals(e.getAttribute("id"))) return false;
                } else if (m.group(1).equals(".")) {
                    if (!Arrays.asList(e.getAttribute("class").split("\\s+")).contains(value))
                        return false;
                } else if (!value.equals("*") && !value.equals(e.getLocalName())) return false;
            }
            return pos == selector.length() && pos != 0;
        }
    }

    void add(String css) {
        Matcher m = RULE.matcher(css.replaceAll("(?s)/\\*.*?\\*/", ""));
        while (m.find())
            for (String key : m.group(1).split(",")) rules.add(new Rule(key, m.group(2)));
        rules.sort(Comparator.comparingInt(r -> r.score));
    }

    static Map<String, String> parse(String body) {
        Map<String, String> values = new HashMap<>();
        for (String kv : body.split(";")) {
            int i = kv.indexOf(':');
            if (i > 0)
                values.put(
                        kv.substring(0, i).trim().toLowerCase(Locale.ROOT),
                        kv.substring(i + 1).trim());
        }
        return values;
    }

    Map<String, String> resolve(Element e, Map<String, String> inherited) {
        Map<String, String> values = new HashMap<>(inherited);
        for (String name :
                new String[] {
                    "filter",
                    "opacity",
                    "display",
                    "clip-path",
                    "mask",
                    "transform",
                    "vector-effect"
                }) values.remove(name);
        NamedNodeMap attrs = e.getAttributes();
        for (int i = 0; i < attrs.getLength(); i++) {
            Node a = attrs.item(i);
            if (PROPS.contains(a.getNodeName())) values.put(a.getNodeName(), a.getNodeValue());
        }
        Map<String, String> important = new HashMap<>();
        for (Rule rule : rules) if (rule.matches(e)) apply(rule.declarations, values, important);
        if (e.hasAttribute("style")) apply(parse(e.getAttribute("style")), values, important);
        values.putAll(important);
        for (String key : new ArrayList<>(values.keySet()))
            if (values.get(key).equals("inherit")) {
                if (inherited.containsKey(key)) values.put(key, inherited.get(key));
                else values.remove(key);
            }
        if ("currentColor".equalsIgnoreCase(values.get("color")))
            values.put("color", inherited.getOrDefault("color", "black"));
        String size = values.get("font-size");
        if (size != null && (size.endsWith("em") || size.endsWith("%"))) {
            double parent = Svg.num(inherited.get("font-size"), 16);
            values.put(
                    "font-size",
                    Double.toString(parent * Svg.num(size, 1) / (size.endsWith("em") ? 16 : 1)));
        }
        return values;
    }

    static String paint(Map<String, String> style, String key, String fallback) {
        String value = style.getOrDefault(key, fallback);
        return "currentColor".equalsIgnoreCase(value)
                ? style.getOrDefault("color", "black")
                : value;
    }

    private void apply(
            Map<String, String> src, Map<String, String> dest, Map<String, String> important) {
        src.forEach(
                (k, v) -> {
                    if (v.endsWith("!important"))
                        important.put(k, v.substring(0, v.length() - 10).trim());
                    else dest.put(k, v);
                });
    }

    static double clamp(double x) {
        return Math.max(0, Math.min(1, x));
    }

    static int channel(double v) {
        return (int) Math.round(255 * clamp(v));
    }

    private static double hue(double n, double h, double s, double l) {
        double k = (n + h / 30) % 12;
        return l - s * Math.min(l, 1 - l) * Math.max(-1, Math.min(Math.min(k - 3, 9 - k), 1));
    }

    static Color color(String value, double alpha) {
        String v = value.trim().toLowerCase(Locale.ROOT);
        Color c;
        if (v.matches("#[0-9a-f]{4}|#[0-9a-f]{8}")) {
            if (v.length() == 5) v = v.replaceAll("([0-9a-f])", "$1$1");
            alpha *= Integer.parseInt(v.substring(7), 16) / 255d;
            c = Color.decode(v.substring(0, 7));
        } else if (v.startsWith("rgb") || v.startsWith("hsl")) {
            String[] a =
                    v.substring(v.indexOf('(') + 1, v.lastIndexOf(')')).trim().split("[,/\\s]+");
            if (a.length < 3 || a.length > 4)
                throw new IllegalArgumentException("Invalid color " + v);
            if (a.length == 4) alpha *= Svg.num(a[3], 1);
            if (v.startsWith("hsl")) {
                double h = (Double.parseDouble(a[0].replace("deg", "")) % 360 + 360) % 360,
                        s = Svg.num(a[1], 0),
                        l = Svg.num(a[2], 0);
                c =
                        new Color(
                                channel(hue(0, h, s, l)),
                                channel(hue(8, h, s, l)),
                                channel(hue(4, h, s, l)));
            } else {
                int[] rgb = new int[3];
                for (int i = 0; i < 3; i++)
                    rgb[i] = channel(Svg.num(a[i], 0) / (a[i].endsWith("%") ? 1 : 255));
                c = new Color(rgb[0], rgb[1], rgb[2]);
            }
        } else c = Styles.color(NAMES.getOrDefault(v, v));
        return c == null
                ? new Color(0, true)
                : new Color(c.getRed(), c.getGreen(), c.getBlue(), channel(alpha));
    }

    private static final Map<String, String> NAMES = new HashMap<>();

    static {
        for (String pair :
                ("navy:000080 teal:008080 aqua:00ffff cyan:00ffff silver:c0c0c0 lime:00ff00"
                     + " maroon:800000 olive:808000 purple:800080 fuchsia:ff00ff magenta:ff00ff"
                     + " gold:ffd700 pink:ffc0cb coral:ff7f50 salmon:fa8072 tomato:ff6347"
                     + " indigo:4b0082 violet:ee82ee rebeccapurple:663399 darkgray:a9a9a9"
                     + " lightgray:d3d3d3 steelblue:4682b4 skyblue:87ceeb royalblue:4169e1"
                     + " dodgerblue:1e90ff brown:a52a2a crimson:dc143c")
                        .split(" ")) {
            String[] p = pair.split(":");
            NAMES.put(p[0], "#" + p[1]);
        }
    }
}
