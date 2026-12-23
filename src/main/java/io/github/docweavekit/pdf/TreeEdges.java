package io.github.docweavekit.pdf;

import io.github.docweavekit.pdf.Connector.*;
import io.github.docweavekit.pdf.TreeLayout.Item;

import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.*;
import java.util.*;

/** Paths are drawn before nodes in a coordinate system whose positive y points to children. */
final class TreeEdges {
    private final Canvas canvas;
    private final AffineTransform axis;

    private TreeEdges(Canvas c, AffineTransform axis) {
        canvas = c;
        this.axis = axis;
    }

    static void paint(Canvas c, AffineTransform axis, Item parent, double join) {
        TreeEdges painter = new TreeEdges(c, axis);
        List<Item> branches = new ArrayList<>();
        for (Item child : parent.children) {
            switch (child.line.route) {
                case ORTHOGONAL:
                    branches.add(child);
                    break;
                case CURVE:
                case STRAIGHT:
                    painter.direct(parent, child);
                    break;
                default:
                    break;
            }
        }
        if (!branches.isEmpty()) painter.fork(parent, branches, join);
    }

    private void stroke(Shape path, Connector style) {
        canvas.shape(axis.createTransformedShape(path), null, style.color, style.width, style.dash);
    }

    private void direct(Item parent, Item child) {
        Connector style = child.line;
        double x = parent.center, y = parent.back, u = child.center, v = child.front;
        boolean curve = style.route == Route.CURVE;
        double angle = curve ? Math.PI / 2 : Math.atan2(v - y, u - x);
        Point2D a = arrow(style, style.start, x, y, angle + Math.PI);
        Point2D b = arrow(style, style.end, u, v, angle);
        if (curve) {
            double mid = (a.getY() + b.getY()) / 2;
            stroke(
                    new CubicCurve2D.Double(
                            a.getX(), a.getY(), a.getX(), mid, b.getX(), mid, b.getX(), b.getY()),
                    style);
        } else stroke(new Line2D.Double(a, b), style);
    }

    private void fork(Item parent, List<Item> children, double y) {
        double x = parent.center;
        Connector stem = children.size() == 1 ? children.get(0).line : parent.stem;
        Point2D from = arrow(stem, stem.start, x, parent.back, -Math.PI / 2);
        double first = children.get(0).center, last = children.get(children.size() - 1).center;
        // A single shared bus uses the outgoing style. Local styles take over on the drops.
        double left = Math.min(x, first), right = Math.max(x, last);
        double bend = 0;
        if (x < first || x > last)
            bend =
                    Math.min(
                            stem.radius,
                            Math.min(
                                    y - from.getY(),
                                    Math.min(Math.abs(first - x), Math.abs(last - x)) / 2));
        Path2D trunk = new Path2D.Double();
        trunk.moveTo(x, from.getY());
        trunk.lineTo(x, y - bend);
        if (bend > 0) trunk.quadTo(x, y, x + (x < first ? bend : -bend), y);
        stroke(trunk, stem);
        if (x < first) left += bend;
        if (x > last) right -= bend;
        for (Item child : children) {
            Connector style = child.line;
            double u = child.center;
            Point2D to = arrow(style, style.end, u, child.front, Math.PI / 2);
            boolean outer = u == first && first < x || u == last && last > x;
            double r =
                    outer
                            ? Math.min(style.radius, Math.min(to.getY() - y, Math.abs(u - x) / 2))
                            : 0;
            if (children.size() > 1 && r > 0) {
                int neighbor = u == first ? 1 : children.size() - 2;
                r = Math.min(r, Math.abs(children.get(neighbor).center - u) / 2);
            }
            Path2D leg = new Path2D.Double();
            if (r > 0) {
                double start = u + (u < x ? r : -r);
                if (u < x) left = start;
                else right = start;
                leg.moveTo(start, y);
                leg.quadTo(u, y, u, y + r);
            } else leg.moveTo(u, y);
            leg.lineTo(u, to.getY());
            stroke(leg, style);
        }
        if (right > left) stroke(new Line2D.Double(left, y, right, y), stem);
    }

    private Point2D arrow(Connector line, Tip tip, double x, double y, double angle) {
        if (tip.type == Arrow.NONE) return new Point2D.Double(x, y);
        double length = tip.extent(line.width), half = tip.breadth(line.width) / 2;
        AffineTransform t = AffineTransform.getTranslateInstance(x, y);
        t.rotate(angle);
        t.translate(-tip.clearance(), 0);
        Color ink = tip.color == null ? line.color : tip.color;
        double pen = Math.min(line.width, Math.min(half, length / 2));
        Path2D p = new Path2D.Double();
        Shape shape = p;
        Color fill = ink, outline = null;
        double shorten = length;
        switch (tip.type) {
            case CIRCLE:
                shape = new Ellipse2D.Double(-length, -half, length, 2 * half);
                break;
            case BAR:
                shape = new Rectangle2D.Double(-pen, -half, pen, 2 * half);
                shorten = pen;
                break;
            case DIAMOND:
            case HOLLOW_DIAMOND:
                p.moveTo(0, 0);
                p.lineTo(-length / 2, -half);
                p.lineTo(-length, 0);
                p.lineTo(-length / 2, half);
                p.closePath();
                if (tip.type == Arrow.HOLLOW_DIAMOND) {
                    outline = ink;
                    fill = null;
                }
                break;
            default:
                p.moveTo(-length, -half);
                p.lineTo(0, 0);
                p.lineTo(-length, half);
                if (tip.type == Arrow.OPEN) {
                    outline = ink;
                    fill = null;
                    shorten = 0;
                } else {
                    p.closePath();
                    if (tip.type == Arrow.HOLLOW_TRIANGLE) {
                        outline = ink;
                        fill = null;
                    }
                }
        }
        canvas.shape(
                axis.createTransformedShape(t.createTransformedShape(shape)),
                fill,
                outline,
                pen,
                null);
        return t.transform(new Point2D.Double(-shorten, 0), null);
    }
}
