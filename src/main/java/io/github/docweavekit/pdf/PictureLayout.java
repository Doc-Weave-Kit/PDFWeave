package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import io.github.docweavekit.pdf.Styles.Style;

/** A layout frame and an independently sized, clipped image inside it. */
final class PictureLayout {
    static Box measure(Picture p, Style s, double width) {
        boolean sized = p.width > 0 && p.height > 0;
        boolean fixed = !sized && s.fixedHeight > 0 && (p.fit != null || p.scaled);
        double w, h;
        if (sized) {
            w = Math.min(width,p.width);
            h = w * (p.height / p.width);
        } else if (fixed) {
            w = p.width == 0 ? width : Math.min(width,p.width);
            h = positive(s.fixedHeight - s.pad[0] - s.pad[2]);
        } else {
            w = Math.min(width,p.naturalWidth(width));
            h = positive(w * p.ratio());
        }
        double dx = s.align.equals("center") ? (width-w)/2 : s.align.equals("right") ? width-w : 0;
        if (p.fit == null && (!p.scaled || !sized && !fixed))
            return new Box(h,(c,x,y) -> p.paint(c,x+dx,y,w,h));
        Fit fit = p.fit == null ? Fit.CONTAIN : p.fit;
        double zoom = sized || fixed ? p.zoom : 1;
        return new Box(h,(c,x,y) -> draw(c,p,fit,x+dx,y,w,h,zoom));
    }

    static void draw(Canvas c, Picture p, Fit fit, double x, double y, double w, double h, double zoom) {
        double byHeight = h / p.ratio();
        double width;
        switch (fit) {
            case NONE: width = p.sourceWidth; break;
            case SCALE_DOWN: width = Math.min(p.sourceWidth,Math.min(w,byHeight)); break;
            case COVER: width = Math.max(w,byHeight); break;
            case CONTAIN: width = Math.min(w,byHeight); break;
            case FIT_HEIGHT: width = byHeight; break;
            default: width = w;
        }
        double iw = positive(width * zoom);
        double ih = positive(fit == Fit.FILL ? h * zoom : iw * p.ratio());
        double left = x + (w-iw) * p.anchorX, top = y + (h-ih) * p.anchorY;
        c.clipped(x,y,w,h,() -> p.paint(c,left,top,iw,ih));
    }
}
