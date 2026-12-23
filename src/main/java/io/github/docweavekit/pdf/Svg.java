package io.github.docweavekit.pdf;

import org.w3c.dom.*;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.io.*;
import java.util.*;
import java.util.List;
import java.util.regex.*;

import javax.xml.XMLConstants;
import javax.xml.parsers.*;

/** Local SVG subset, rendered on a transparent Java2D surface. No resource resolver. */
final class Svg {
    private final Map<String, Element> ids = new HashMap<>();
    private final List<String[]> css = new ArrayList<>();
    private final Set<Element> active = new HashSet<>();
    private int width, height, visits;
    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^{}]+)\\}");
    private static final Pattern TRANSFORM = Pattern.compile("(\\w+)\\s*\\(([^)]*)\\)");
    private static final Pattern NUM = Pattern.compile(SvgPath.NUMBER);

    static BufferedImage render(String xml, double scale) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            DocumentBuilder parser = f.newDocumentBuilder();
            parser.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());
            Element root =
                    parser.parse(new InputSource(new StringReader(xml))).getDocumentElement();
            return new Svg().renderRoot(root, scale);
        } catch (IOException | SAXException | ParserConfigurationException ex) {
            throw new IllegalArgumentException("Invalid SVG", ex);
        }
    }

    private BufferedImage renderRoot(Element root, double scale) {
        if (!root.getLocalName().equals("svg")) throw new IllegalArgumentException("Expected svg");
        index(root, 0);
        double[] view = numbers(root.getAttribute("viewBox"));
        if (view.length != 0 && view.length != 4)
            throw new IllegalArgumentException("Invalid viewBox");
        double w = attr(root, "width", view.length == 4 ? view[2] : 300),
                h = attr(root, "height", view.length == 4 ? view[3] : 150);
        width = (int) Math.ceil(w * scale);
        height = (int) Math.ceil(h * scale);
        if (width < 1 || height < 1 || (long) width * height > 16000000L)
            throw new IllegalArgumentException("SVG outside 1..16M pixels");
        BufferedImage img = surface();
        Graphics2D g = img.createGraphics();
        try {
            if (view.length == 4) {
                double z =
                        Math.min(
                                width / Blocks.positive(view[2]),
                                height / Blocks.positive(view[3]));
                g.translate((width - view[2] * z) / 2, (height - view[3] * z) / 2);
                g.scale(z, z);
                g.translate(-view[0], -view[1]);
            } else g.scale(width / w, height / h);
            draw(root, g, Collections.emptyMap(), false);
        } finally {
            g.dispose();
        }
        return img;
    }

    private BufferedImage surface() {
        return new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    }

    private static List<Element> children(Element e) {
        List<Element> result = new ArrayList<>();
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
            if (n instanceof Element) result.add((Element) n);
        return result;
    }

    private void index(Element e, int depth) {
        if (depth > 80) throw new IllegalArgumentException("SVG nesting too deep");
        if (e.hasAttribute("id") && ids.put(e.getAttribute("id"), e) != null)
            throw new IllegalArgumentException("Duplicate SVG id");
        if (e.getLocalName().equals("style")) {
            Matcher m = RULE.matcher(e.getTextContent().replaceAll("(?s)/\\*.*?\\*/", ""));
            while (m.find())
                for (String key : m.group(1).split(","))
                    css.add(new String[] {key.trim(), m.group(2)});
        }
        for (Element child : children(e)) index(child, depth + 1);
    }

    static double[] numbers(String v) {
        Matcher m = NUM.matcher(v);
        List<Double> vals = new ArrayList<>();
        while (m.find()) vals.add(Double.parseDouble(m.group()));
        return vals.stream().mapToDouble(d -> d).toArray();
    }

    static double num(String value, double fallback) {
        if (value == null || value.isEmpty()) return fallback;
        if (value.endsWith("%"))
            return Double.parseDouble(value.substring(0, value.length() - 1)) / 100;
        return Double.parseDouble(value.replaceFirst("(px|pt)$", ""));
    }

    static double attr(Element e, String key, double fallback) {
        return num(e.getAttribute(key), fallback);
    }

    private static void declarations(Map<String, String> map, String value) {
        for (String kv : value.split(";")) {
            int i = kv.indexOf(':');
            if (i > 0) map.put(kv.substring(0, i).trim(), kv.substring(i + 1).trim());
        }
    }

    private Map<String, String> style(Element e, Map<String, String> inherited) {
        Map<String, String> m = new HashMap<>(inherited);
        m.remove("filter");
        m.remove("opacity");
        m.remove("display");
        for (String name :
                new String[] {
                    "fill",
                    "fill-rule",
                    "fill-opacity",
                    "stroke",
                    "stroke-opacity",
                    "stroke-width",
                    "stroke-linecap",
                    "stroke-linejoin",
                    "opacity",
                    "filter",
                    "stop-color",
                    "stop-opacity",
                    "flood-color",
                    "flood-opacity",
                    "display",
                    "font-family",
                    "font-size",
                    "font-weight",
                    "text-anchor"
                }) if (e.hasAttribute(name)) m.put(name, e.getAttribute(name));
        List<String> classes = Arrays.asList(e.getAttribute("class").split("\\s+"));
        for (String[] rule : css) {
            String sel = rule[0];
            if (sel.equals(e.getLocalName())
                    || sel.equals("#" + e.getAttribute("id"))
                    || sel.equals("*")
                    || (sel.startsWith(".") && classes.contains(sel.substring(1))))
                declarations(m, rule[1]);
        }
        declarations(m, e.getAttribute("style"));
        return m;
    }

    private Element ref(String value) {
        if (value.startsWith("url(") && value.endsWith(")"))
            value = value.substring(4, value.length() - 1).trim();
        if (!value.startsWith("#") || !ids.containsKey(value.substring(1)))
            throw new IllegalArgumentException("Unknown or external SVG reference " + value);
        return ids.get(value.substring(1));
    }

    private static void transform(Graphics2D g, String str) {
        Matcher m = TRANSFORM.matcher(str);
        while (m.find()) {
            double[] a = numbers(m.group(2));
            switch (m.group(1)) {
                case "translate":
                    g.translate(a[0], a.length > 1 ? a[1] : 0);
                    break;
                case "scale":
                    g.scale(a[0], a.length > 1 ? a[1] : a[0]);
                    break;
                case "rotate":
                    g.rotate(
                            Math.toRadians(a[0]), a.length > 2 ? a[1] : 0, a.length > 2 ? a[2] : 0);
                    break;
                case "matrix":
                    g.transform(new AffineTransform(a));
                    break;
                case "skewX":
                    g.shear(Math.tan(Math.toRadians(a[0])), 0);
                    break;
                case "skewY":
                    g.shear(0, Math.tan(Math.toRadians(a[0])));
                    break;
                default:
                    throw new IllegalArgumentException("Unknown transform " + m.group());
            }
        }
    }

    private void draw(Element e, Graphics2D parent, Map<String, String> inherited, boolean viaUse) {
        if (++visits > 100000 || active.size() > 80 || !active.add(e))
            throw new IllegalArgumentException("Cyclic or excessive SVG");
        Graphics2D g = (Graphics2D) parent.create();
        try {
            String tag = e.getLocalName();
            if (Arrays.asList(
                                    "defs",
                                    "style",
                                    "title",
                                    "desc",
                                    "metadata",
                                    "linearGradient",
                                    "radialGradient",
                                    "filter")
                            .contains(tag)
                    || tag.equals("symbol") && !viaUse) return;
            Map<String, String> s = style(e, inherited);
            if ("none".equals(s.get("display"))) return;
            transform(g, e.getAttribute("transform"));
            float opacity = (float) num(s.get("opacity"), 1);
            String filter = s.getOrDefault("filter", "none");
            if (!filter.equals("none") || opacity != 1) {
                if (active.size() > 16 || (long) width * height > 4000000)
                    throw new IllegalArgumentException("SVG layer too large");
                BufferedImage layer = surface();
                Graphics2D buffer = layer.createGraphics();
                try {
                    buffer.setTransform(g.getTransform());
                    paint(e, buffer, s);
                } finally {
                    buffer.dispose();
                }
                double scale = Math.sqrt(Math.abs(g.getTransform().getDeterminant()));
                g.setTransform(new AffineTransform());
                g.setComposite(AlphaComposite.SrcOver.derive(opacity));
                if (!filter.equals("none")) shadow(g, layer, ref(filter), scale);
                g.drawImage(layer, 0, 0, null);
            } else paint(e, g, s);
        } finally {
            g.dispose();
            active.remove(e);
        }
    }

    private void paint(Element e, Graphics2D g, Map<String, String> s) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double x = attr(e, "x", 0),
                y = attr(e, "y", 0),
                w = attr(e, "width", 0),
                h = attr(e, "height", 0);
        double rx = attr(e, "rx", attr(e, "r", 0)), ry = attr(e, "ry", rx);
        Shape shape;
        switch (e.getLocalName()) {
            case "svg":
            case "g":
            case "symbol":
            case "a":
                for (Element child : children(e)) draw(child, g, s, false);
                return;
            case "use":
                g.translate(x, y);
                draw(
                        ref(
                                e.hasAttribute("href")
                                        ? e.getAttribute("href")
                                        : e.getAttribute("xlink:href")),
                        g,
                        s,
                        true);
                return;
            case "rect":
                shape = new RoundRectangle2D.Double(x, y, w, h, 2 * rx, 2 * ry);
                break;
            case "circle":
            case "ellipse":
                shape =
                        new Ellipse2D.Double(
                                attr(e, "cx", 0) - rx, attr(e, "cy", 0) - ry, rx * 2, ry * 2);
                break;
            case "line":
                shape =
                        new Line2D.Double(
                                attr(e, "x1", 0),
                                attr(e, "y1", 0),
                                attr(e, "x2", 0),
                                attr(e, "y2", 0));
                break;
            case "polygon":
            case "polyline":
                shape =
                        new SvgPath(
                                        "M"
                                                + e.getAttribute("points")
                                                + (e.getLocalName().equals("polygon") ? "Z" : ""))
                                .read();
                break;
            case "path":
                shape = new SvgPath(e.getAttribute("d")).read();
                break;
            case "text":
                Font font =
                        new Font(
                                        s.getOrDefault("font-family", "SansSerif"),
                                        "bold".equals(s.get("font-weight")) ? Font.BOLD : 0,
                                        1)
                                .deriveFont((float) num(s.get("font-size"), 16));
                String value = e.getTextContent();
                double len = font.getStringBounds(value, g.getFontRenderContext()).getWidth();
                x -=
                        "middle".equals(s.get("text-anchor"))
                                ? len / 2
                                : "end".equals(s.get("text-anchor")) ? len : 0;
                shape =
                        font.createGlyphVector(g.getFontRenderContext(), value)
                                .getOutline((float) x, (float) y);
                break;
            default:
                throw new IllegalArgumentException("Unsupported SVG element: " + e.getLocalName());
        }
        if ("evenodd".equals(s.get("fill-rule")) && shape instanceof Path2D)
            ((Path2D) shape).setWindingRule(Path2D.WIND_EVEN_ODD);
        String fill = s.getOrDefault("fill", "black"), stroke = s.getOrDefault("stroke", "none");
        if (!fill.equals("none")) {
            g.setComposite(AlphaComposite.SrcOver.derive((float) num(s.get("fill-opacity"), 1)));
            g.setPaint(paintValue(fill, shape));
            g.fill(shape);
        }
        if (!stroke.equals("none")) {
            g.setComposite(AlphaComposite.SrcOver.derive((float) num(s.get("stroke-opacity"), 1)));
            String cap = s.get("stroke-linecap"), join = s.get("stroke-linejoin");
            g.setStroke(
                    new BasicStroke(
                            (float) num(s.get("stroke-width"), 1),
                            "round".equals(cap) ? 1 : "square".equals(cap) ? 2 : 0,
                            "round".equals(join) ? 1 : "bevel".equals(join) ? 2 : 0));
            g.setPaint(paintValue(stroke, shape));
            g.draw(shape);
        }
    }

    private static Color rgba(String v, double alpha) {
        Color c;
        if (v.startsWith("rgb(")) {
            double[] a = numbers(v);
            c = new Color((int) a[0], (int) a[1], (int) a[2]);
        } else c = Styles.color(v);
        return c == null
                ? new Color(0, true)
                : new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(alpha * 255));
    }

    private Paint paintValue(String v, Shape shape) {
        if (!v.startsWith("url(")) return rgba(v, 1);
        Element grad = ref(v);
        TreeMap<Float, Color> stops = new TreeMap<>();
        for (Element stop : children(grad)) {
            Map<String, String> s = style(stop, Collections.emptyMap());
            stops.put(
                    (float) attr(stop, "offset", 0),
                    rgba(s.getOrDefault("stop-color", "black"), num(s.get("stop-opacity"), 1)));
        }
        if (stops.size() < 2) throw new IllegalArgumentException("Two gradient stops required");
        float[] fractions = new float[stops.size()];
        int i = 0;
        for (Float k : stops.keySet()) fractions[i++] = k;
        Color[] colors = stops.values().toArray(new Color[0]);
        Rectangle2D b = shape.getBounds2D();
        AffineTransform t = new AffineTransform();
        if (!"userSpaceOnUse".equals(grad.getAttribute("gradientUnits"))) {
            t.translate(b.getX(), b.getY());
            t.scale(Math.max(b.getWidth(), 1e-6), Math.max(b.getHeight(), 1e-6));
        }
        MultipleGradientPaint.CycleMethod cycle = MultipleGradientPaint.CycleMethod.NO_CYCLE;
        MultipleGradientPaint.ColorSpaceType space = MultipleGradientPaint.ColorSpaceType.SRGB;
        if ("radialGradient".equals(grad.getLocalName())) {
            Point2D p = new Point2D.Double(attr(grad, "cx", .5), attr(grad, "cy", .5));
            return new RadialGradientPaint(
                    p, (float) attr(grad, "r", .5), p, fractions, colors, cycle, space, t);
        }
        return new LinearGradientPaint(
                new Point2D.Double(attr(grad, "x1", 0), attr(grad, "y1", 0)),
                new Point2D.Double(attr(grad, "x2", 1), attr(grad, "y2", 0)),
                fractions,
                colors,
                cycle,
                space,
                t);
    }

    private void shadow(Graphics2D g, BufferedImage layer, Element filter, double scale) {
        double sigma = 0, dx = 0, dy = 0;
        Color color = Color.BLACK;
        for (Element op : children(filter)) {
            String name = op.getLocalName();
            if (name.equals("feDropShadow") || name.equals("feGaussianBlur"))
                sigma = attr(op, "stdDeviation", 2);
            if (name.equals("feDropShadow") || name.equals("feOffset")) {
                dx = attr(op, "dx", 2);
                dy = attr(op, "dy", 2);
            }
            if (name.equals("feDropShadow") || name.equals("feFlood")) {
                Map<String, String> s = style(op, Collections.emptyMap());
                color =
                        rgba(
                                s.getOrDefault("flood-color", "black"),
                                num(s.get("flood-opacity"), 1));
            }
        }
        BufferedImage mask = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D m = mask.createGraphics();
        try {
            m.drawImage(layer, 0, 0, null);
            m.setComposite(AlphaComposite.SrcIn);
            m.setColor(color);
            m.fillRect(0, 0, width, height);
        } finally {
            m.dispose();
        }
        sigma = Math.min(32, sigma * scale);
        if (sigma > 0) {
            int r = (int) Math.ceil(3 * sigma);
            float[] k = new float[2 * r + 1];
            double sum = 0;
            for (int i = -r; i <= r; i++)
                sum += k[i + r] = (float) Math.exp(-i * i / (2 * sigma * sigma));
            for (int i = 0; i < k.length; i++) k[i] /= sum;
            mask =
                    new ConvolveOp(new Kernel(k.length, 1, k), ConvolveOp.EDGE_NO_OP, null)
                            .filter(mask, null);
            mask =
                    new ConvolveOp(new Kernel(1, k.length, k), ConvolveOp.EDGE_NO_OP, null)
                            .filter(mask, null);
        }
        g.drawImage(mask, (int) Math.round(dx * scale), (int) Math.round(dy * scale), null);
    }
}
