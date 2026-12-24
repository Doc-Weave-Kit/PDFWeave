package io.github.docweavekit.pdf;
import java.awt.font.TextLayout;

import static io.github.docweavekit.pdf.SvgStyle.*;

import org.w3c.dom.*;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import java.awt.*;
import java.awt.font.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.io.*;
import java.util.*;
import java.util.List;
import java.util.regex.*;

import javax.imageio.ImageIO;
import javax.xml.XMLConstants;
import javax.xml.parsers.*;

/** Parses a local SVG once into shared vector geometry. */
final class Svg {
    private final Map<String, Element> ids = new HashMap<>();
    private final SvgStyle css = new SvgStyle();
    private final Set<Element> active = new HashSet<>();
    private int visits;
    final double width, height;
    final SvgLayer root;
    private double vw, vh;
    private static final Pattern TRANSFORM = Pattern.compile("(\\w+)\\s*\\(([^)]*)\\)");
    private static final Pattern NUM = Pattern.compile(SvgPath.NUMBER);

    static Svg parse(String xml) {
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
            return new Svg(root);
        } catch (IOException | SAXException | ParserConfigurationException ex) {
            throw new IllegalArgumentException("Invalid SVG", ex);
        }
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
            css.add(e.getTextContent());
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
        for (String unit : new String[] {"px", "pt", "mm", "cm", "in", "pc", "deg"}) {
            if (value.endsWith(unit)) {
                double v = Double.parseDouble(value.substring(0, value.length() - unit.length()));
                switch (unit) {
                    case "pt":
                        return v * 96 / 72;
                    case "in":
                        return v * 96;
                    case "cm":
                        return v * 96 / 2.54;
                    case "mm":
                        return v * 96 / 25.4;
                    case "pc":
                        return v * 16;
                    default:
                        return v;
                }
            }
        }
        if (value.endsWith("em"))
            return Double.parseDouble(value.substring(0, value.length() - 2)) * 16;
        return Double.parseDouble(value);
    }

    static double attr(Element e, String key, double fallback) {
        return num(e.getAttribute(key), fallback);
    }

    private Element ref(String value) {
        if (value.startsWith("url(") && value.endsWith(")"))
            value = value.substring(4, value.length() - 1).trim();
        value = value.replace("\"", "").replace("'", "");
        if (!value.startsWith("#") || !ids.containsKey(value.substring(1)))
            throw new IllegalArgumentException("Unknown or external SVG reference " + value);
        return ids.get(value.substring(1));
    }

    private static void transform(AffineTransform g, String str) {
        Matcher m = TRANSFORM.matcher(str);
        while (m.find()) {
            double[] a = numbers(m.group(2));
            if (a.length == 0 || m.group(1).equals("matrix") && a.length != 6)
                throw new IllegalArgumentException("Invalid transform");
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
                    g.concatenate(new AffineTransform(a));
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

    private Svg(Element e) {
        if (!"svg".equals(e.getLocalName())) throw new IllegalArgumentException("Expected svg");
        index(e, 0);
        double[] v = view(e);
        double w = v.length == 4 ? v[2] : 300, h = v.length == 4 ? v[3] : 150;
        width = Blocks.positive(length(e, "width", w, w));
        height = Blocks.positive(length(e, "height", h, h));
        vw = width;
        vh = height;
        root = draw(e, new AffineTransform(), Collections.emptyMap(), width, height);
        ids.clear();
    }

    private static double[] view(Element e) {
        double[] v = numbers(e.getAttribute("viewBox"));
        if (v.length != 0 && (v.length != 4 || v[2] <= 0 || v[3] <= 0))
            throw new IllegalArgumentException("Bad viewBox");
        return v;
    }

    static double length(Element e, String key, double base, double fallback) {
        String v = e.getAttribute(key).trim();
        return v.endsWith("%") ? num(v, 0) * base : num(v, fallback);
    }

    private static String href(Element e) {
        return e.hasAttribute("href") ? e.getAttribute("href") : e.getAttribute("xlink:href");
    }

    private static void fit(AffineTransform t, double[] v, double w, double h, String how) {
        if (v.length == 0) return;
        double sx = w / v[2], sy = h / v[3];
        if (!how.contains("none")) {
            sx = sy = how.contains("slice") ? Math.max(sx, sy) : Math.min(sx, sy);
            t.translate(
                    (w - sx * v[2]) * (how.contains("xMin") ? 0 : how.contains("xMax") ? 1 : .5),
                    (h - sy * v[3]) * (how.contains("YMin") ? 0 : how.contains("YMax") ? 1 : .5));
        }
        t.scale(sx, sy);
        t.translate(-v[0], -v[1]);
    }

    private static final Set<String> DEFINITIONS =
            new HashSet<>(
                    Arrays.asList(
                            "defs",
                            "style",
                            "title",
                            "desc",
                            "metadata",
                            "linearGradient",
                            "radialGradient",
                            "filter",
                            "clipPath",
                            "mask",
                            "marker",
                            "pattern",
                            "symbol"));

    private SvgLayer draw(
            Element e,
            AffineTransform parent,
            Map<String, String> inherited,
            double useW,
            double useH) {
        if (++visits > 100000 || active.size() >= 80 || !active.add(e))
            throw new IllegalArgumentException("Cyclic or excessive SVG");
        SvgLayer layer = new SvgLayer();
        double oldW = vw, oldH = vh;
        try {
            String tag = e.getLocalName();
            Map<String, String> s = css.resolve(e, inherited);
            if ("none".equals(s.get("display"))) return layer;
            AffineTransform t = new AffineTransform(parent);
            transform(t, s.getOrDefault("transform", ""));
            if (t.getDeterminant() == 0) return layer;
            double x = length(e, "x", vw, 0),
                    y = length(e, "y", vh, 0),
                    w = length(e, "width", vw, 0),
                    h = length(e, "height", vh, 0);
            switch (tag) {
                case "svg":
                case "symbol":
                    if (active.size() > 1) t.translate(x, y);
                    w = useW > 0 ? useW : e.hasAttribute("width") ? w : vw;
                    h = useH > 0 ? useH : e.hasAttribute("height") ? h : vh;
                    if (w <= 0 || h <= 0) return layer;
                    if (active.size() > 1 && !"visible".equals(e.getAttribute("overflow")))
                        layer.clip(t.createTransformedShape(new Rectangle2D.Double(0, 0, w, h)));
                    double[] v = view(e);
                    fit(t, v, w, h, e.getAttribute("preserveAspectRatio"));
                    vw = v.length == 4 ? v[2] : w;
                    vh = v.length == 4 ? v[3] : h;
                    group(layer, e, t, s);
                    break;
                case "g":
                case "a":
                case "clipPath":
                case "mask":
                case "marker":
                case "pattern":
                    group(layer, e, t, s);
                    break;
                case "use":
                    t.translate(x, y);
                    layer.children.add(draw(ref(href(e)), t, s, w, h));
                    break;
                case "image":
                    if (!hidden(s)) bitmap(layer, e, t, x, y, w, h);
                    break;
                case "text":
                    if (!hidden(s)) text(layer, e, t, s, new double[] {x, y});
                    break;
                default:
                    if (!hidden(s)) {
                        Shape shape = geometry(e, x, y, w, h);
                        if (shape != null) paths(layer, shape, t, s);
                    }
            }
            layer.opacity = (float) clamp(num(s.get("opacity"), 1));
            String clip = s.getOrDefault("clip-path", "none");
            if (!"none".equals(clip)) {
                Element target = ref(clip);
                if (!target.getLocalName().equals("clipPath"))
                    throw new IllegalArgumentException("Expected clipPath");
                layer.clip(reference(layer, target, t, "clipPathUnits").silhouette());
            }
            String mask = s.getOrDefault("mask", "none");
            if (!"none".equals(mask)) {
                Element target = ref(mask);
                if (!target.getLocalName().equals("mask"))
                    throw new IllegalArgumentException("Expected mask");
                layer.mask = reference(layer, target, t, "maskContentUnits");
                layer.alphaMask =
                        "alpha"
                                .equals(
                                        css.resolve(target, Collections.emptyMap())
                                                .get("mask-type"));
            }
            String filter = s.getOrDefault("filter", "none");
            if (!filter.equals("none")) layer.effect = effect(filter, t);
            return layer;
        } finally {
            active.remove(e);
            vw = oldW;
            vh = oldH;
        }
    }

    private void group(SvgLayer layer, Element e, AffineTransform t, Map<String, String> s) {
        for (Element child : children(e))
            if ((child.getNamespaceURI() == null
                            || "http://www.w3.org/2000/svg".equals(child.getNamespaceURI()))
                    && !DEFINITIONS.contains(child.getLocalName()))
                layer.children.add(draw(child, t, s, 0, 0));
    }

    private SvgLayer reference(SvgLayer layer, Element e, AffineTransform t, String unit) {
        if (!"objectBoundingBox".equals(e.getAttribute(unit)))
            return draw(e, t, Collections.emptyMap(), 0, 0);
        Rectangle2D b = layer.bounds();
        AffineTransform a = AffineTransform.getTranslateInstance(b.getX(), b.getY());
        a.scale(b.getWidth(), b.getHeight());
        double saveW = vw, saveH = vh;
        try {
            vw = vh = 1;
            return draw(e, a, Collections.emptyMap(), 0, 0);
        } finally {
            vw = saveW;
            vh = saveH;
        }
    }

    private static boolean hidden(Map<String, String> s) {
        return "hidden".equals(s.get("visibility")) || "collapse".equals(s.get("visibility"));
    }

    private void bitmap(
            SvgLayer layer, Element e, AffineTransform t, double x, double y, double w, double h) {
        String url = href(e);
        if (!url.matches("(?s)data:image/(?:png|jpeg|gif|bmp);base64,.*")
                || url.length() > 24000000)
            throw new IllegalArgumentException("Expected a local base64 image");
        byte[] data =
                Base64.getDecoder()
                        .decode(url.substring(url.indexOf(',') + 1).replaceAll("\\s", ""));
        try (javax.imageio.stream.ImageInputStream in =
                ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<javax.imageio.ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IllegalArgumentException("Invalid embedded bitmap");
            javax.imageio.ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                int iw = reader.getWidth(0), ih = reader.getHeight(0);
                if ((long) iw * ih > 16000000L)
                    throw new IllegalArgumentException("Embedded image too large");
                layer.image = reader.read(0);
                if (w <= 0) w = iw;
                if (h <= 0) h = ih;
                t.translate(x, y);
                layer.clip(t.createTransformedShape(new Rectangle2D.Double(0, 0, w, h)));
                fit(t, new double[] {0, 0, iw, ih}, w, h, e.getAttribute("preserveAspectRatio"));
                layer.placement = t;
                layer.shape = t.createTransformedShape(new Rectangle2D.Double(0, 0, iw, ih));
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("Bad SVG image", ex);
        }
    }

    private Shape geometry(Element e, double x, double y, double w, double h) {
        switch (e.getLocalName()) {
            case "rect":
                {
                    if (w <= 0 || h <= 0) return null;
                    double rx = length(e, "rx", vw, length(e, "ry", vh, 0)),
                            ry = length(e, "ry", vh, rx);
                    return new RoundRectangle2D.Double(
                            x, y, w, h, Math.min(w, 2 * rx), Math.min(h, 2 * ry));
                }
            case "circle":
            case "ellipse":
                {
                    double r = length(e, "r", Math.hypot(vw, vh) / Math.sqrt(2), 0);
                    double rx = length(e, "rx", vw, r), ry = length(e, "ry", vh, r);
                    if (rx <= 0 || ry <= 0) return null;
                    return new Ellipse2D.Double(
                            length(e, "cx", vw, 0) - rx,
                            length(e, "cy", vh, 0) - ry,
                            rx * 2,
                            ry * 2);
                }
            case "line":
                return new Line2D.Double(
                        length(e, "x1", vw, 0),
                        length(e, "y1", vh, 0),
                        length(e, "x2", vw, 0),
                        length(e, "y2", vh, 0));
            case "polygon":
            case "polyline":
                if (e.getAttribute("points").trim().isEmpty()) return null;
                return new SvgPath(
                                "M"
                                        + e.getAttribute("points")
                                        + (e.getLocalName().equals("polygon") ? "Z" : ""))
                        .read();
            case "path":
                return new SvgPath(e.getAttribute("d")).read();
            default:
                throw new IllegalArgumentException("Unsupported SVG element " + e.getLocalName());
        }
    }

    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);

    private void text(
            SvgLayer layer, Element e, AffineTransform t, Map<String, String> s, double[] pen) {
        if ("tspan".equals(e.getLocalName())) {
            pen[0] = length(e, "x", vw, pen[0]);
            pen[1] = length(e, "y", vh, pen[1]);
        }
        pen[0] += length(e, "dx", vw, 0);
        pen[1] += length(e, "dy", vh, 0);
        int style = s.getOrDefault("font-weight", "").matches("bold|[6-9]00") ? Font.BOLD : 0;
        if ("italic".equals(s.get("font-style"))) style |= Font.ITALIC;
        String family =
                s.getOrDefault("font-family", "SansSerif")
                        .split(",")[0]
                        .replace("'", "")
                        .replace("\"", "")
                        .trim();
        if (family.equals("sans-serif")) family = "SansSerif";
        if (family.equals("monospace")) family = "Monospaced";
        Font font =
                new Font(family, style, 1)
                        .deriveFont((float) Blocks.positive(num(s.get("font-size"), 16)));
        if (s.containsKey("letter-spacing") && !"normal".equals(s.get("letter-spacing")))
            font =
                    font.deriveFont(
                            Collections.singletonMap(
                                    TextAttribute.TRACKING,
                                    (float) num(s.get("letter-spacing"), 0) / font.getSize2D()));
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element) {
                Element span = (Element) n;
                if ("tspan".equals(span.getLocalName()))
                    text(layer, span, t, css.resolve(span, s), pen);
                continue;
            }
            if (n.getNodeType() != Node.TEXT_NODE && n.getNodeType() != Node.CDATA_SECTION_NODE)
                continue;
            String v = n.getNodeValue().replaceAll("\\s+", " ");
            if (v.trim().isEmpty()) continue;
            TextLayout run = new TextLayout(v, font, FRC);
            double x = pen[0], y = pen[1];
            if ("middle".equals(s.get("text-anchor"))) x -= run.getAdvance() / 2;
            else if ("end".equals(s.get("text-anchor"))) x -= run.getAdvance();
            String base = s.getOrDefault("dominant-baseline", "");
            if (base.equals("middle") || base.equals("central"))
                y += (run.getAscent() - run.getDescent()) / 2;
            if (base.equals("hanging") || base.equals("text-before-edge")) y += run.getAscent();
            paths(layer, run.getOutline(AffineTransform.getTranslateInstance(x, y)), t, s);
            pen[0] = x + run.getAdvance();
        }
    }

    private static BasicStroke stroke(Map<String, String> s) {
        String cap = s.get("stroke-linecap"), join = s.get("stroke-linejoin");
        double[] dash = numbers(s.getOrDefault("stroke-dasharray", ""));
        float[] d = null;
        float offset = 0;
        if (dash.length > 0) {
            double sum = 0;
            d = new float[dash.length * (dash.length % 2 + 1)];
            for (int i = 0; i < d.length; i++)
                sum += d[i] = (float) Blocks.nonnegative(dash[i % dash.length]);
            if (sum == 0) d = null;
            else offset = (float) ((num(s.get("stroke-dashoffset"), 0) % sum + sum) % sum);
        }
        return new BasicStroke(
                (float) num(s.get("stroke-width"), 1),
                "round".equals(cap) ? 1 : "square".equals(cap) ? 2 : 0,
                "round".equals(join) ? 1 : "bevel".equals(join) ? 2 : 0,
                (float) num(s.get("stroke-miterlimit"), 4),
                d,
                offset);
    }

    private void paths(SvgLayer layer, Shape shape, AffineTransform t, Map<String, String> s) {
        if (("evenodd".equals(s.get("fill-rule")) || "evenodd".equals(s.get("clip-rule")))
                && shape instanceof Path2D) ((Path2D) shape).setWindingRule(Path2D.WIND_EVEN_ODD);
        boolean reverse = s.getOrDefault("paint-order", "").startsWith("stroke");
        for (int i = 0; i < 2; i++) {
            boolean line = (i == 1) ^ reverse;
            String key = line ? "stroke" : "fill", v = paint(s, key, line ? "none" : "black");
            if (v.equals("none") || line && num(s.get("stroke-width"), 1) == 0) continue;
            Shape path;
            if (line && "non-scaling-stroke".equals(s.get("vector-effect")))
                path = stroke(s).createStrokedShape(t.createTransformedShape(shape));
            else
                path = t.createTransformedShape(line ? stroke(s).createStrokedShape(shape) : shape);
            if (path.getBounds2D().isEmpty()) continue;
            SvgLayer child;
            if (v.startsWith("url(") && ref(v).getLocalName().equals("pattern"))
                child = pattern(ref(v), shape, path, t);
            else child = new SvgLayer(path, paintValue(v, shape, t));
            child.opacity = (float) clamp(num(s.get(key + "-opacity"), 1));
            layer.children.add(child);
        }
        if (s.containsKey("marker-start")
                || s.containsKey("marker-end")
                || s.containsKey("marker-mid")) markers(layer, shape, t, s);
    }

    private void markers(SvgLayer layer, Shape shape, AffineTransform t, Map<String, String> s) {
        // Keep the incoming and outgoing Bezier tangents at every vertex.
        List<Point2D> points = new ArrayList<>(),
                incoming = new ArrayList<>(),
                outgoing = new ArrayList<>();
        double[] a = new double[6];
        int start = 0;
        for (PathIterator it = shape.getPathIterator(null); !it.isDone(); it.next()) {
            int kind = it.currentSegment(a), index = points.size();
            if (kind == PathIterator.SEG_MOVETO) start = index;
            int k = kind == PathIterator.SEG_CUBICTO ? 4 : kind == PathIterator.SEG_QUADTO ? 2 : 0;
            Point2D end =
                    kind == PathIterator.SEG_CLOSE
                            ? points.get(start)
                            : new Point2D.Double(a[k], a[k + 1]);
            Point2D last = end;
            if (index > 0 && kind != PathIterator.SEG_MOVETO) {
                Point2D previous = points.get(index - 1);
                last = previous;
                Point2D first = end;
                for (int j = 0; j < k; j += 2) {
                    Point2D cp = new Point2D.Double(a[j], a[j + 1]);
                    if (!cp.equals(end)) last = cp;
                    if (!cp.equals(previous) && first == end) first = cp;
                }
                outgoing.set(index - 1, first);
            }
            points.add(end);
            incoming.add(last);
            outgoing.add(end);
        }
        for (int i = 0; i < points.size(); i++) {
            String key =
                    s.get(
                            i == 0
                                    ? "marker-start"
                                    : i == points.size() - 1 ? "marker-end" : "marker-mid");
            if (key == null || key.equals("none")) continue;
            Element marker = ref(key);
            if (!"marker".equals(marker.getLocalName()))
                throw new IllegalArgumentException("Expected marker");
            AffineTransform m = new AffineTransform(t);
            Point2D p = points.get(i);
            m.translate(p.getX(), p.getY());
            String orientation = marker.getAttribute("orient");
            if (orientation.startsWith("auto")) {
                Point2D prev = incoming.get(i), next = outgoing.get(i);
                double before = Math.atan2(p.getY() - prev.getY(), p.getX() - prev.getX());
                double after = Math.atan2(next.getY() - p.getY(), next.getX() - p.getX());
                double delta = after - before;
                m.rotate(
                        prev.equals(p)
                                ? after
                                : next.equals(p)
                                        ? before
                                        : before
                                                + Math.atan2(Math.sin(delta), Math.cos(delta)) / 2);
                if (i == 0 && orientation.equals("auto-start-reverse")) m.rotate(Math.PI);
            } else m.rotate(Math.toRadians(num(orientation, 0)));
            double z =
                    marker.getAttribute("markerUnits").equals("userSpaceOnUse")
                            ? 1
                            : num(s.get("stroke-width"), 1);
            m.scale(z, z);
            double[] v = view(marker);
            if (v.length > 0) {
                double sx = attr(marker, "markerWidth", 3) / v[2],
                        sy = attr(marker, "markerHeight", 3) / v[3];
                if (!"none".equals(marker.getAttribute("preserveAspectRatio")))
                    sx = sy = Math.min(sx, sy);
                m.scale(sx, sy);
            }
            m.translate(-attr(marker, "refX", 0), -attr(marker, "refY", 0));
            layer.children.add(draw(marker, m, Collections.emptyMap(), 0, 0));
        }
    }

    // Tile in pattern space. Restrict expansion to visible cells and clip the final union.
    private SvgLayer pattern(Element def, Shape shape, Shape painted, AffineTransform world) {
        SvgLayer result = new SvgLayer();
        result.clip(painted);
        Rectangle2D bounds = geometryBounds(shape);
        boolean relative = !"userSpaceOnUse".equals(def.getAttribute("patternUnits"));
        double bx = relative ? bounds.getX() : 0, by = relative ? bounds.getY() : 0;
        double dx = relative ? bounds.getWidth() : vw, dy = relative ? bounds.getHeight() : vh;
        double w = patternLength(def, "width", dx, relative),
                h = patternLength(def, "height", dy, relative);
        double x = bx + patternLength(def, "x", dx, relative),
                y = by + patternLength(def, "y", dy, relative);
        if (!(w > 0 && h > 0)) return result;
        AffineTransform frame = new AffineTransform(world);
        transform(frame, def.getAttribute("patternTransform"));
        Rectangle2D region;
        try {
            region = frame.createInverse().createTransformedShape(painted).getBounds2D();
        } catch (NoninvertibleTransformException ex) {
            return result;
        }
        double firstX = x + w * Math.floor((region.getMinX() - x) / w),
                firstY = y + h * Math.floor((region.getMinY() - y) / h);
        double nx = Math.ceil((region.getMaxX() - firstX) / w),
                ny = Math.ceil((region.getMaxY() - firstY) / h);
        if (!(nx >= 0 && ny >= 0 && nx <= 4096 && ny <= 4096 && nx * ny <= 4096))
            throw new IllegalArgumentException("Excessive SVG pattern");
        double[] v = view(def);
        for (int j = 0; j < ny; j++)
            for (int i = 0; i < nx; i++) {
                AffineTransform tile = new AffineTransform(frame);
                tile.translate(firstX + i * w, firstY + j * h);
                Shape clip = tile.createTransformedShape(new Rectangle2D.Double(0, 0, w, h));
                if (v.length > 0) fit(tile, v, w, h, def.getAttribute("preserveAspectRatio"));
                else if (def.getAttribute("patternContentUnits").equals("objectBoundingBox"))
                    tile.scale(bounds.getWidth(), bounds.getHeight());
                SvgLayer cell = draw(def, tile, Collections.emptyMap(), 0, 0);
                cell.clip(clip);
                result.children.add(cell);
            }
        return result;
    }

    private static double patternLength(Element e, String key, double base, boolean relative) {
        String v = e.getAttribute(key);
        return num(v, 0) * (relative || v.endsWith("%") ? base : 1);
    }

    // A Bezier control point can be far outside the visible curve. A path's raw
    // control bounds would shift gradients and change their effective radius.
    private static Rectangle2D geometryBounds(Shape shape) {
        if (!(shape instanceof Path2D)) return shape.getBounds2D();
        Rectangle2D bounds = null;
        double[] v = new double[6];
        for (PathIterator path = shape.getPathIterator(null, .001); !path.isDone(); path.next()) {
            if (path.currentSegment(v) == PathIterator.SEG_CLOSE) continue;
            if (bounds == null) bounds = new Rectangle2D.Double(v[0], v[1], 0, 0);
            else bounds.add(v[0], v[1]);
        }
        return bounds == null ? shape.getBounds2D() : bounds;
    }

    private Paint paintValue(String value, Shape shape, AffineTransform world) {
        if (!value.startsWith("url(")) return color(value, 1);
        Element grad = ref(value);
        boolean radial = "radialGradient".equals(grad.getLocalName());
        if (!radial && !"linearGradient".equals(grad.getLocalName()))
            throw new IllegalArgumentException("Expected gradient");
        Map<String, String> params = new HashMap<>();
        List<Element> stops = new ArrayList<>();
        Set<Element> seen = new HashSet<>();
        for (Element g = grad; g != null; g = href(g).isEmpty() ? null : ref(href(g))) {
            if (!seen.add(g) || seen.size() > 80)
                throw new IllegalArgumentException("Cyclic gradient");
            NamedNodeMap attributes = g.getAttributes();
            for (int i = 0; i < attributes.getLength(); i++) {
                Node a = attributes.item(i);
                params.putIfAbsent(a.getNodeName(), a.getNodeValue());
            }
            if (stops.isEmpty())
                for (Element stop : children(g))
                    if (stop.getLocalName().equals("stop")) stops.add(stop);
        }
        if (stops.isEmpty()) return new Color(0, true);
        if (stops.size() > 2048) throw new IllegalArgumentException("Too many stops");
        float[] fractions = new float[stops.size()];
        Color[] colors = new Color[stops.size()];
        for (int i = 0; i < stops.size(); i++) {
            Element stop = stops.get(i);
            Map<String, String> s = css.resolve(stop, css.resolve(grad, Collections.emptyMap()));
            fractions[i] = (float) clamp(attr(stop, "offset", 0));
            if (i > 0) fractions[i] = Math.max(fractions[i], Math.nextUp(fractions[i - 1]));
            colors[i] = color(paint(s, "stop-color", "black"), num(s.get("stop-opacity"), 1));
        }
        if (colors.length == 1) return colors[0];
        for (int i = fractions.length - 1; i >= 0; i--)
            fractions[i] =
                    Math.min(
                            fractions[i],
                            i == fractions.length - 1 ? 1 : Math.nextDown(fractions[i + 1]));
        boolean user = "userSpaceOnUse".equals(params.get("gradientUnits"));
        AffineTransform t = new AffineTransform(world);
        if (!user) {
            Rectangle2D b = geometryBounds(shape);
            t.translate(b.getX(), b.getY());
            t.scale(Math.max(b.getWidth(), 1e-6), Math.max(b.getHeight(), 1e-6));
        }
        transform(t, params.getOrDefault("gradientTransform", ""));
        double w = user ? vw : 1, h = user ? vh : 1;
        MultipleGradientPaint.CycleMethod cycle = MultipleGradientPaint.CycleMethod.NO_CYCLE;
        MultipleGradientPaint.ColorSpaceType space = MultipleGradientPaint.ColorSpaceType.SRGB;
        if (radial) {
            double x = coord(params, "cx", w, .5 * w), y = coord(params, "cy", h, .5 * h);
            double radius =
                    coord(
                            params,
                            "r",
                            Math.hypot(w, h) / Math.sqrt(2),
                            Math.hypot(w, h) / Math.sqrt(8));
            if (radius <= 0) return colors[colors.length - 1];
            double dx = coord(params, "fx", w, x) - x, dy = coord(params, "fy", h, y) - y;
            double ratio = Math.max(1, Math.hypot(dx, dy) / (.999 * radius));
            return new RadialGradientPaint(
                    new Point2D.Double(x, y),
                    (float) radius,
                    new Point2D.Double(x + dx / ratio, y + dy / ratio),
                    fractions,
                    colors,
                    cycle,
                    space,
                    t);
        }
        Point2D a = new Point2D.Double(coord(params, "x1", w, 0), coord(params, "y1", h, 0));
        Point2D b = new Point2D.Double(coord(params, "x2", w, w), coord(params, "y2", h, 0));
        if (a.equals(b)) return colors[colors.length - 1];
        String spread = params.get("spreadMethod");
        if ("repeat".equals(spread) || "reflect".equals(spread)) {
            AffineTransform units;
            try {
                units = t.createInverse();
            } catch (NoninvertibleTransformException ex) {
                return colors[colors.length - 1];
            }
            units.concatenate(world);
            Rectangle2D range = units.createTransformedShape(shape).getBounds2D();
            double dx = b.getX() - a.getX(), dy = b.getY() - a.getY(), len = dx * dx + dy * dy;
            double min = 0, max = 1;
            for (double x : new double[] {range.getMinX(), range.getMaxX()})
                for (double y : new double[] {range.getMinY(), range.getMaxY()}) {
                    double d = ((x - a.getX()) * dx + (y - a.getY()) * dy) / len;
                    min = Math.min(min, Math.floor(d));
                    max = Math.max(max, Math.ceil(d));
                }
            if ((max - min) * colors.length > 4096)
                throw new IllegalArgumentException("Excessive gradient cycles");
            LinearGradientPaint source = new LinearGradientPaint(a, b, fractions, colors);
            float[] stops0 = source.getFractions();
            Color[] colors0 = source.getColors();
            int cycles = (int) (max - min), count = stops0.length;
            fractions = new float[cycles * count];
            colors = new Color[fractions.length];
            for (int i = 0; i < cycles; i++)
                for (int j = 0; j < count; j++) {
                    boolean backwards = "reflect".equals(spread) && (((int) min + i) & 1) == 1;
                    int idx = backwards ? count - 1 - j : j, k = i * count + j;
                    fractions[k] = (i + (backwards ? 1 - stops0[idx] : stops0[idx])) / cycles;
                    if (k > 0) fractions[k] = Math.max(fractions[k], Math.nextUp(fractions[k - 1]));
                    colors[k] = colors0[idx];
                }
            for (int k = fractions.length - 2; k >= 0; k--)
                fractions[k] = Math.min(fractions[k], Math.nextDown(fractions[k + 1]));
            b = new Point2D.Double(a.getX() + max * dx, a.getY() + max * dy);
            a = new Point2D.Double(a.getX() + min * dx, a.getY() + min * dy);
        }
        return new LinearGradientPaint(a, b, fractions, colors, cycle, space, t);
    }

    private static double coord(
            Map<String, String> params, String name, double scale, double fallback) {
        String v = params.get(name);
        return v == null ? fallback : num(v, 0) * (v.endsWith("%") ? scale : 1);
    }

    private SvgLayer.Effect effect(String filter, AffineTransform t) {
        SvgLayer.Effect fx = new SvgLayer.Effect();
        if (filter.startsWith("drop-shadow(")) {
            String args = filter.substring(12, filter.length() - 1).trim();
            Matcher m =
                    Pattern.compile("#[\\da-fA-F]+|rgba?\\([^)]*\\)|\\b[a-zA-Z]+\\b").matcher(args);
            if (m.find()) {
                fx.color = color(m.group(), 1);
                args = m.replaceFirst("");
            }
            double[] p = numbers(args);
            if (p.length < 2) throw new IllegalArgumentException("Bad drop shadow");
            fx.dx = p[0];
            fx.dy = p[1];
            fx.sigma = p.length > 2 ? p[2] : 0;
            fx.shadow = true;
        } else if (filter.startsWith("blur(")) {
            fx.sigma = num(filter.substring(5, filter.length() - 1), 0);
        } else {
            Element definition = ref(filter);
            if (!definition.getLocalName().equals("filter"))
                throw new IllegalArgumentException("Expected SVG filter");
            for (Element op : children(definition)) {
                String tag = op.getLocalName();
                if (tag.equals("feDropShadow") || tag.equals("feGaussianBlur")) {
                    double[] p = numbers(op.getAttribute("stdDeviation"));
                    fx.sigma = p.length == 0 ? 2 : p[0];
                }
                if (tag.equals("feDropShadow") || tag.equals("feOffset")) {
                    fx.dx = attr(op, "dx", tag.equals("feOffset") ? 0 : 2);
                    fx.dy = attr(op, "dy", tag.equals("feOffset") ? 0 : 2);
                }
                if (tag.equals("feDropShadow") || tag.equals("feFlood")) {
                    Map<String, String> style = css.resolve(op, Collections.emptyMap());
                    fx.color =
                            color(
                                    paint(style, "flood-color", "black"),
                                    num(style.get("flood-opacity"), 1));
                }
                fx.shadow |=
                        tag.equals("feDropShadow")
                                || tag.equals("feMerge")
                                || tag.equals("feBlend");
            }
        }
        Point2D delta = t.deltaTransform(new Point2D.Double(fx.dx, fx.dy), null);
        fx.dx = delta.getX();
        fx.dy = delta.getY();
        fx.sigma = Blocks.nonnegative(fx.sigma) * Math.sqrt(Math.abs(t.getDeterminant()));
        return fx;
    }
}
