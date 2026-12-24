package io.github.docweavekit.pdf;

import java.util.*;
import io.github.docweavekit.pdf.Styles.Style;

/** Paint a committed page without advancing any body iterator. */
final class PageRenderer {
    static void emit(PdfWeave pdf,Page page,Style root,List<Box> boxes,Box header,Box footer,
                     double top,double bottom,double used,boolean first,String reason) {
        double h = page.height == 0 ? top + used + bottom : page.height;
        List<Box> layers = new ArrayList<>();
        for (Page.Overlay layer : page.overlays) {
            Box b = layer.component.render().measure(pdf, root, layer.width);
            if (layer.x + layer.width > page.width + .001)
                throw new IllegalArgumentException("Overlay width exceeds page");
            if (page.height == 0) h = Math.max(h, layer.y + b.h + bottom);
            else if (layer.y + b.h > h + .001)
                throw new IllegalArgumentException("Overlay height exceeds page");
            layers.add(b);
        }
        if (h <= 0 || h > 14400 || page.width > 14400)
            throw new IllegalArgumentException("Page dimensions must be in (0,14400] pt");
        long start = System.nanoTime();
        Canvas c = new Canvas(pdf, h);
        if (pdf.trace!=null) pdf.trace.page(pdf.pageCount()+1,page.width,h,reason);
        c.fill(root.bg, 0, 0, page.width, h);
        if (page.cover != null) {
            double iw = Math.max(page.width, h / page.cover.ratio()), ih = iw * page.cover.ratio();
            page.cover.paint(c, (page.width - iw) / 2, (h - ih) / 2, iw, ih);
        }
        if (header != null) header.draw(c, page.margin, page.margin);
        Box.stack(boxes, page.gap).draw(c, page.margin, top);
        if (footer != null) footer.draw(c, page.margin, h - page.margin - footer.h);
        for (int i = 0; i < layers.size(); i++) {
            Page.Overlay layer = page.overlays.get(i);
            layers.get(i).draw(c, layer.x, layer.y);
        }
        if (pdf.marks.contains(PdfWeave.Debug.BREAKS))
            c.label("page "+(pdf.pageCount()+1)+" "+reason,1,h-6,page.width);
        if (pdf.trace!=null) pdf.trace.endPage();
        pdf.paintNanos += System.nanoTime()-start;
        pdf.emit(c, page.width, first ? page.anchor : null);
    }
}
