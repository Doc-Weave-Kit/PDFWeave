package io.github.docweavekit.pdf;

import java.util.*;
import io.github.docweavekit.pdf.Styles.Style;

/** Paint a committed page without advancing any body iterator. */
final class PageRenderer {
    static void emit(PdfWeave pdf,Page page,Style root,List<Box> boxes,PageFrame frame,
                     double used,boolean first,String reason) {
        if (page.last != null && reason.equals("end")) frame.finish(pdf,root,page.last);
        double[] margin = frame.options.margin;
        double top = frame.top, bottom = frame.bottom;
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
            Blocks.Fit fit = page.coverFit == null ? page.cover.fit : page.coverFit;
            PictureLayout.draw(c,page.cover,fit == null ? Blocks.Fit.COVER : fit,0,0,page.width,h,page.cover.zoom);
        }
        if (frame.header != null) frame.header.draw(c,margin[3],margin[0]);
        Box.body(boxes,frame.options.gap,frame.capacity-used).draw(c,frame.left,top);
        if (frame.footer != null) frame.footer.draw(c,margin[3],h-margin[2]-frame.footer.h);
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
