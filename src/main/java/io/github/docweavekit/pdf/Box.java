package io.github.docweavekit.pdf;

import io.github.docweavekit.pdf.Styles.Style;

import java.util.*;

final class Box {
    interface Paint {
        void draw(Canvas c, double x, double y);
    }

    final double h;
    final Paint paint;

    Box(double h, Paint p) {
        this.h = h;
        paint = p;
    }

    void draw(Canvas c, double x, double y) {
        paint.draw(c, x, y);
    }

    Box wrap(Style s, double w) {
        double height = s.height(h);
        return new Box(
                height,
                (c, x, y) -> {
                    c.fill(s.bg, x, y, w, height);
                    draw(c, x + s.pad[3], y + s.offset(height, h));
                    c.edges(s, x, y, w, height);
                });
    }

    static Box stack(List<Box> children, double gap) {
        double h = 0;
        for (Box item : children) h += item.h;
        return new Box(
                h + Math.max(0, children.size() - 1) * gap,
                (c, x, y) -> {
                    for (Box item : children) {
                        item.draw(c, x, y);
                        y += item.h + gap;
                    }
                });
    }
}
