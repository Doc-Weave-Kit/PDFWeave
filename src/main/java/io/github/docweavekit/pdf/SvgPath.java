package io.github.docweavekit.pdf;

import java.awt.geom.*;
import java.util.*;
import java.util.regex.*;

/** SVG path commands, including elliptical arcs in endpoint form. */
final class SvgPath {
    static final String NUMBER = "[-+]?(?:\\d*\\.\\d+|\\d+\\.?\\d*)(?:[eE][-+]?\\d+)?";
    private static final Pattern TOKEN = Pattern.compile(NUMBER + "|[a-zA-Z]");
    private final List<String> tokens = new ArrayList<>();
    private int pos;
    private double x, y, cx, cy;
    private final Path2D.Double path = new Path2D.Double();

    SvgPath(String d) {
        Matcher matcher = TOKEN.matcher(d);
        int last = 0;
        while (matcher.find()) {
            if (!d.substring(last, matcher.start()).matches("[,\\s]*"))
                throw new IllegalArgumentException("Bad path");
            tokens.add(matcher.group());
            last = matcher.end();
        }
        if (!d.substring(last).matches("[,\\s]*"))
            throw new IllegalArgumentException("Bad path suffix");
    }

    private double arg() {
        if (pos >= tokens.size()) throw new IllegalArgumentException("Incomplete SVG path");
        return Double.parseDouble(tokens.get(pos++));
    }

    // Arc flags can be adjacent to each other and the following coordinate.
    private boolean flag() {
        if (pos >= tokens.size()) throw new IllegalArgumentException("Missing arc flag");
        String token = tokens.get(pos);
        char c = token.charAt(0);
        if (c != '0' && c != '1') throw new IllegalArgumentException("Invalid arc flag");
        if (token.length() == 1) pos++;
        else tokens.set(pos, token.substring(1));
        return c == '1';
    }

    Path2D read() {
        char op = 0, prev = 0;
        while (pos < tokens.size()) {
            char next = tokens.get(pos).charAt(0);
            if (Character.isLetter(next)) {
                op = next;
                pos++;
            }
            double a = Character.isLowerCase(op) ? x : 0, b = Character.isLowerCase(op) ? y : 0;
            char type = Character.toUpperCase(op);
            switch (type) {
                case 'M':
                    path.moveTo(a + arg(), b + arg());
                    op = op == 'M' ? 'L' : 'l';
                    break;
                case 'H':
                    path.lineTo(a + arg(), y);
                    break;
                case 'V':
                    path.lineTo(x, b + arg());
                    break;
                case 'L':
                    path.lineTo(a + arg(), b + arg());
                    break;
                case 'T':
                case 'Q':
                    if (type == 'Q') {
                        cx = a + arg();
                        cy = b + arg();
                    } else if (prev == 'Q' || prev == 'T') {
                        cx = 2 * x - cx;
                        cy = 2 * y - cy;
                    } else {
                        cx = x;
                        cy = y;
                    }
                    path.quadTo(cx, cy, a + arg(), b + arg());
                    break;
                case 'S':
                case 'C':
                    double u = x, v = y;
                    if (type == 'C') {
                        u = a + arg();
                        v = b + arg();
                    } else if (prev == 'S' || prev == 'C') {
                        u = 2 * x - cx;
                        v = 2 * y - cy;
                    }
                    cx = a + arg();
                    cy = b + arg();
                    path.curveTo(u, v, cx, cy, a + arg(), b + arg());
                    break;
                case 'A':
                    arc(
                            Math.abs(arg()),
                            Math.abs(arg()),
                            Math.toRadians(arg()),
                            flag(),
                            flag(),
                            a + arg(),
                            b + arg());
                    break;
                case 'Z':
                    path.closePath();
                    op = 0;
                    break;
                default:
                    throw new IllegalArgumentException("Unknown path command " + op);
            }
            Point2D p = path.getCurrentPoint();
            x = p.getX();
            y = p.getY();
            prev = type;
        }
        return path;
    }

    private void arc(
            double rx, double ry, double phi, boolean large, boolean sweep, double tx, double ty) {
        if (x == tx && y == ty) return;
        if (rx == 0 || ry == 0) {
            path.lineTo(tx, ty);
            return;
        }
        double c = Math.cos(phi), s = Math.sin(phi);
        double u = (c * (x - tx) + s * (y - ty)) / 2, v = (-s * (x - tx) + c * (y - ty)) / 2;
        double scale = Math.max(1, Math.hypot(u / rx, v / ry));
        rx *= scale;
        ry *= scale;
        double k =
                (large == sweep ? -1 : 1)
                        * Math.sqrt(Math.max(0, 1 / (u * u / (rx * rx) + v * v / (ry * ry)) - 1));
        double dx = k * rx * v / ry, dy = -k * ry * u / rx;
        double a = Math.atan2((v - dy) / ry, (u - dx) / rx);
        double extent = Math.atan2((-v - dy) / ry, (-u - dx) / rx) - a;
        if (sweep && extent < 0) extent += Math.PI * 2;
        if (!sweep && extent > 0) extent -= Math.PI * 2;
        AffineTransform transform =
                AffineTransform.getTranslateInstance(
                        c * dx - s * dy + (x + tx) / 2, s * dx + c * dy + (y + ty) / 2);
        transform.rotate(phi);
        path.append(
                transform.createTransformedShape(
                        new Arc2D.Double(
                                -rx,
                                -ry,
                                2 * rx,
                                2 * ry,
                                -Math.toDegrees(a),
                                -Math.toDegrees(extent),
                                Arc2D.OPEN)),
                true);
    }
}
