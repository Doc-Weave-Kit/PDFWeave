package io.github.docweavekit.pdf;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** All geometry is expressed in the root viewport so both renderers use the same paths. */
final class SvgLayer {
    final List<SvgLayer> children = new ArrayList<>();
    Shape shape, clip;
    Paint paint;
    BufferedImage image;
    AffineTransform placement;
    float opacity = 1;
    SvgLayer mask;
    boolean alphaMask;
    Effect effect;

    static final class Effect {
        double dx, dy, sigma;
        Color color = Color.BLACK;
        boolean shadow;
    }

    SvgLayer() {}

    SvgLayer(Shape path, Paint color) {
        shape = path;
        paint = color;
    }

    Area silhouette() {
        Area result = shape == null ? new Area() : new Area(shape);
        for (SvgLayer child : children) result.add(child.silhouette());
        if (clip != null) result.intersect(new Area(clip));
        return result;
    }

    void clip(Shape boundary) {
        if (clip == null) clip = boundary;
        else {
            Area v = new Area(clip);
            v.intersect(new Area(boundary));
            clip = v;
        }
    }

    Rectangle2D bounds() {
        Rectangle2D b = shape == null ? null : shape.getBounds2D();
        for (SvgLayer child : children) {
            Rectangle2D r = child.bounds();
            if (r.isEmpty()) continue;
            b = b == null ? r : b.createUnion(r);
        }
        return b == null ? new Rectangle2D.Double() : b;
    }
}
