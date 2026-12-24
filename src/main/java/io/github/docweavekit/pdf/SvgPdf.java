package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.PdfOutput.*;

import java.awt.*;
import java.awt.geom.*;
import java.math.BigDecimal;
import java.util.*;

/** PDF Form XObjects, in top-left SVG viewport coordinates. No raster fallback. */
final class SvgPdf {
    private final Canvas canvas;
    private final PdfOutput out;
    private final String box;
    private final Map<String, Integer> states = new HashMap<>();
    private final Map<String, Integer> shades = new HashMap<>();

    SvgPdf(Canvas canvas, Svg svg) {
        this.canvas = canvas;
        out = canvas.pdf.out;
        box = "[0 0 " + number(svg.width) + " " + number(svg.height) + "]";
    }

    int write(Svg svg) {
        Form form = new Form();
        draw(form, svg.root);
        return form.write();
    }

    // Gradient stops, normalized viewports and repeated transforms need more than three decimals.
    static String number(double v) {
        if (!Double.isFinite(v) || Math.abs(v) > 1e12)
            throw new IllegalArgumentException("Invalid SVG coordinate " + v);
        if (v == (long) v) return Long.toString((long) v);
        return BigDecimal.valueOf(v)
                .setScale(9, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    private final class Form {
        final StringBuilder ops = new StringBuilder();
        final Set<Integer> forms = new LinkedHashSet<>(),
                gs = new LinkedHashSet<>(),
                sh = new LinkedHashSet<>();

        String resources(Set<Integer> ids, String prefix) {
            StringBuilder b = new StringBuilder("<< ");
            for (int id : ids)
                b.append('/').append(prefix).append(id).append(' ').append(ref(id)).append(' ');
            return b.append(">>").toString();
        }

        int write() {
            String dict =
                    "/Type /XObject /Subtype /Form /BBox "
                            + box
                            + " /Group << /S /Transparency /I true /CS /DeviceRGB >> /Resources <<"
                            + " /XObject "
                            + resources(forms, "F")
                            + " /ExtGState "
                            + resources(gs, "G")
                            + " /Shading "
                            + resources(sh, "S")
                            + " >>";
            return out.stream(dict, bytes(ops.toString()), true);
        }

        void invoke(int id) {
            forms.add(id);
            ops.append("/F").append(id).append(" Do\n");
        }

        void state(double alpha, int mask, boolean useAlpha) {
            if (alpha == 1 && mask == 0) return;
            String v =
                    "<< /Type /ExtGState /ca "
                            + number(alpha)
                            + (mask == 0
                                    ? ""
                                    : " /SMask << /S "
                                            + (useAlpha ? "/Alpha" : "/Luminosity")
                                            + " /G "
                                            + ref(mask)
                                            + " >>")
                            + " >>";
            int id = states.computeIfAbsent(v, out::object);
            gs.add(id);
            ops.append("/G").append(id).append(" gs\n");
        }

        void shade(MultipleGradientPaint gradient, boolean alpha) {
            String body = shading(gradient, alpha);
            int id = shades.computeIfAbsent(body, out::object);
            sh.add(id);
            ops.append(matrix(gradient.getTransform())).append("/S").append(id).append(" sh\n");
        }
    }

    private static String matrix(AffineTransform t) {
        double[] m = new double[6];
        t.getMatrix(m);
        StringBuilder b = new StringBuilder();
        for (double v : m) b.append(number(v)).append(' ');
        return b.append("cm\n").toString();
    }

    private static String rgb(Color c) {
        return n(c.getRed() / 255d) + " " + n(c.getGreen() / 255d) + " " + n(c.getBlue() / 255d);
    }

    private static String value(Color c, boolean alpha) {
        return alpha ? number(c.getAlpha() / 255d) : rgb(c);
    }

    private static String point(Point2D p) {
        return number(p.getX()) + " " + number(p.getY());
    }

    private static String shading(MultipleGradientPaint gradient, boolean alpha) {
        String coords;
        if (gradient instanceof LinearGradientPaint) {
            LinearGradientPaint g = (LinearGradientPaint) gradient;
            coords = "2 /Coords [" + point(g.getStartPoint()) + " " + point(g.getEndPoint()) + "]";
        } else {
            RadialGradientPaint g = (RadialGradientPaint) gradient;
            coords =
                    "3 /Coords ["
                            + point(g.getFocusPoint())
                            + " 0 "
                            + point(g.getCenterPoint())
                            + " "
                            + number(g.getRadius())
                            + "]";
        }
        float[] fractions = gradient.getFractions();
        Color[] colors = gradient.getColors();
        StringBuilder functions = new StringBuilder(),
                bounds = new StringBuilder(),
                encode = new StringBuilder();
        for (int i = 1; i < colors.length; i++) {
            if (i > 1) bounds.append(number(fractions[i - 1])).append(' ');
            functions
                    .append("<< /FunctionType 2 /Domain [0 1] /C0 [")
                    .append(value(colors[i - 1], alpha))
                    .append("] /C1 [")
                    .append(value(colors[i], alpha))
                    .append("] /N 1 >> ");
            encode.append("0 1 ");
        }
        String fn =
                colors.length == 2
                        ? functions.toString()
                        : "<< /FunctionType 3 /Domain [0 1] /Functions ["
                                + functions
                                + "] /Bounds ["
                                + bounds
                                + "] /Encode ["
                                + encode
                                + "] >>";
        return "<< /ShadingType "
                + coords
                + " /ColorSpace "
                + (alpha ? "/DeviceGray" : "/DeviceRGB")
                + " /Extend [true true] /Function "
                + fn
                + " >>";
    }

    private void draw(Form form, SvgLayer layer) {
        out.checkpoint();
        if (layer.opacity <= 0) return;
        StringBuilder ops = form.ops;
        ops.append("q\n");
        if (layer.clip != null) clip(ops, layer.clip);
        if (layer.mask != null
                || layer.opacity < 1 && !layer.children.isEmpty()
                || layer.effect != null) {
            int mask = 0;
            if (layer.mask != null) {
                Form alpha = new Form();
                draw(alpha, layer.mask);
                mask = alpha.write();
            }
            form.state(layer.opacity, mask, layer.alphaMask);
            Form isolated = new Form();
            if (layer.effect != null) {
                SvgLayer.Effect fx = layer.effect;
                if (!fx.shadow && fx.sigma == 0) {
                    isolated.ops.append(matrix(AffineTransform.getTranslateInstance(fx.dx, fx.dy)));
                    body(isolated, layer, 1);
                } else effect(isolated, layer);
            }
            if (layer.effect == null || layer.effect.shadow) body(isolated, layer, 1);
            form.invoke(isolated.write());
        } else body(form, layer, layer.opacity);
        ops.append("Q\n");
    }

    private void body(Form form, SvgLayer layer, double opacity) {
        StringBuilder ops = form.ops;
        if (layer.image != null) {
            int id = canvas.pdf.images.computeIfAbsent(layer.image, canvas::embed);
            AffineTransform t = new AffineTransform(layer.placement);
            t.translate(0, layer.image.getHeight());
            t.scale(layer.image.getWidth(), -layer.image.getHeight());
            form.state(opacity, 0, false);
            ops.append(matrix(t));
            form.invoke(id);
        } else if (layer.paint instanceof Color) {
            Color c = (Color) layer.paint;
            form.state(opacity * c.getAlpha() / 255d, 0, false);
            ops.append(rgb(c)).append(" rg\n");
            fill(ops, layer.shape);
        } else if (layer.paint instanceof MultipleGradientPaint) {
            MultipleGradientPaint gradient = (MultipleGradientPaint) layer.paint;
            clip(ops, layer.shape);
            int mask = 0;
            for (Color c : gradient.getColors())
                if (c.getAlpha() != 255) {
                    Form alpha = new Form();
                    alpha.shade(gradient, true);
                    mask = alpha.write();
                    break;
                }
            form.state(opacity, mask, false);
            form.shade(gradient, false);
        }
        for (SvgLayer child : layer.children) draw(form, child);
    }

    // Contours approximate a Gaussian edge without rasterizing a filtered group.
    // Each nested contour contributes only the additional alpha needed over the last one.
    private void effect(Form form, SvgLayer layer) {
        SvgLayer.Effect fx = layer.effect;
        Area outline = layer.silhouette();
        if (outline.isEmpty()) return;
        Paint paint = fx.shadow ? fx.color : firstPaint(layer);
        if (paint == null) return;
        form.ops.append("q\n1 0 0 1 " + number(fx.dx) + " " + number(fx.dy) + " cm\n");
        if (fx.sigma == 0) draw(form, new SvgLayer(outline, paint));
        else {
            int steps = 36;
            double sum = 0;
            for (int i = 0; i <= steps; i++) {
                double x = 3 - 6d * i / steps;
                sum += Math.exp(-x * x / 2);
            }
            double prev = 0, target = 0;
            for (int i = 0; i <= steps; i++) {
                double x = 3 - 6d * i / steps, r = x * fx.sigma;
                Area contour = new Area(outline);
                if (r != 0) {
                    Area edge =
                            new Area(
                                    new BasicStroke(
                                                    (float) Math.abs(2 * r),
                                                    BasicStroke.CAP_ROUND,
                                                    BasicStroke.JOIN_ROUND)
                                            .createStrokedShape(outline));
                    if (r > 0) contour.add(edge);
                    else contour.subtract(edge);
                }
                if (contour.isEmpty()) break;
                target += Math.exp(-x * x / 2) / sum;
                Paint ink = paint;
                double a = target;
                if (paint instanceof Color) {
                    Color c = (Color) paint;
                    a *= c.getAlpha() / 255d;
                    ink = new Color(c.getRGB());
                }
                SvgLayer ring = new SvgLayer(contour, ink);
                ring.opacity = (float) SvgStyle.clamp((a - prev) / (1 - prev));
                draw(form, ring);
                prev = a;
                if (prev >= 1) break;
            }
        }
        form.ops.append("Q\n");
    }

    private Paint firstPaint(SvgLayer layer) {
        if (layer.paint != null) return layer.paint;
        for (SvgLayer child : layer.children) {
            Paint p = firstPaint(child);
            if (p != null) return p;
        }
        return null;
    }

    private static void clip(StringBuilder b, Shape shape) {
        b.append(path(b, shape) ? "W* n\n" : "W n\n");
    }

    private static void fill(StringBuilder b, Shape shape) {
        b.append(path(b, shape) ? "f*\n" : "f\n");
    }

    private static void xy(StringBuilder b, double x, double y) {
        b.append(number(x)).append(' ').append(number(y)).append(' ');
    }

    static boolean path(StringBuilder b, Shape shape) {
        PathIterator it = shape.getPathIterator(null);
        double[] v = new double[6];
        double x = 0, y = 0, mx = 0, my = 0;
        if (it.isDone()) b.append("0 0 m\n");
        for (; !it.isDone(); it.next()) {
            switch (it.currentSegment(v)) {
                case PathIterator.SEG_MOVETO:
                    xy(b, x = mx = v[0], y = my = v[1]);
                    b.append("m\n");
                    break;
                case PathIterator.SEG_LINETO:
                    xy(b, x = v[0], y = v[1]);
                    b.append("l\n");
                    break;
                case PathIterator.SEG_QUADTO:
                    xy(b, (x + 2 * v[0]) / 3, (y + 2 * v[1]) / 3);
                    xy(b, (v[2] + 2 * v[0]) / 3, (v[3] + 2 * v[1]) / 3);
                    xy(b, x = v[2], y = v[3]);
                    b.append("c\n");
                    break;
                case PathIterator.SEG_CUBICTO:
                    xy(b, v[0], v[1]);
                    xy(b, v[2], v[3]);
                    xy(b, x = v[4], y = v[5]);
                    b.append("c\n");
                    break;
                case PathIterator.SEG_CLOSE:
                    x = mx;
                    y = my;
                    b.append("h\n");
                    break;
            }
        }
        return it.getWindingRule() == PathIterator.WIND_EVEN_ODD;
    }
}
