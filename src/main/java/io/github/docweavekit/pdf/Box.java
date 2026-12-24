package io.github.docweavekit.pdf;

import io.github.docweavekit.pdf.Styles.Style;

import java.util.*;

final class Box {
    interface Paint {
        void draw(Canvas c, double x, double y);
    }

    final double h, baseline;
    final Paint paint;

    Box(double h, Paint p) {
        this(h, Double.NaN, p);
    }

    Box(double h, double baseline, Paint p) {
        this.baseline = baseline;
        this.h = h;
        paint = p;
    }

    void draw(Canvas c, double x, double y) {
        c.pdf.out.checkpoint();
        paint.draw(c, x, y);
    }

    Box shift(double dx, double dy) {
        if (dx == 0 && dy == 0) return this;
        return new Box(h, baseline, (c, x, y) -> draw(c, x + dx, y + dy));
    }

    Box wrap(Style s, double w) {
        double height = s.height(h);
        return new Box(
                height,
                baseline + s.offset(height, h),
                (c, x, y) -> {
                    if (s.radius > 0) c.panel(s, x, y, w, height);
                    else c.fill(s.bg, x, y, w, height);
                    draw(c, x + s.pad[3], y + s.offset(height, h));
                    if (s.radius == 0) c.edges(s, x, y, w, height);
                    if (c.pdf.debug) c.bounds(s,x,y,w,height,h,baseline);
                });
    }

    static Box stack(List<Box> children, double gap) {
        double h = 0;
        for (Box item : children) h += item.h;
        return new Box(
                h + Math.max(0, children.size() - 1) * gap,
                children.isEmpty() ? Double.NaN : children.get(0).baseline,
                (c, x, y) -> {
                    for (Box item : children) {
                        item.draw(c, x, y);
                        y += item.h + gap;
                    }
                });
    }
}
