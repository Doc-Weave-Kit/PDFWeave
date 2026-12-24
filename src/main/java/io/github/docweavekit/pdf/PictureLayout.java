package io.github.docweavekit.pdf;

import io.github.docweavekit.pdf.Blocks.Picture;
import io.github.docweavekit.pdf.Styles.Style;

final class PictureLayout {
    static Box measure(Picture p,Style s,double width) {
        double w = p.width == 0 ? width : Math.min(width,p.width);
        double h = w*(p.height == 0 ? p.ratio() : p.height/p.width);
        double dx = s.align.equals("center") ? (width-w)/2 : s.align.equals("right") ? width-w : 0;
        return new Box(h,(c,x,y) -> p.paint(c,x+dx,y,w,h));
    }
}
