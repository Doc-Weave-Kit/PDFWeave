package io.github.docweavekit.pdf;

import java.util.*;
import static io.github.docweavekit.pdf.Blocks.*;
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
        double[] positions = new double[page.overlays.size()];
        int index=0;
        for (Page.Overlay layer : page.overlays) {
            Block<?> block=layer.component.render();
            double w=layer.width;
            if (layer.layer!=null) {
                double area=layer.area==Area.BODY ? frame.bodyWidth : layer.area==Area.MARGIN ? frame.width : page.width;
                w=layer.layer.width>0 ? layer.layer.width : Grid.preferred(block,pdf,root,area);
                if (w>area+.001) throw new IllegalArgumentException("Anchored layer exceeds its reference width");
            }
            Box b=block.measure(pdf,root,w);
            positions[index++]=w;
            if (page.height==0 && b!=Box.HIDDEN) {
                if (layer.layer==null) h=Math.max(h,layer.y+b.h+bottom);
                else {
                    double reserved=layer.area==Area.BODY ? top+bottom :
                            layer.area==Area.MARGIN ? margin[0]+margin[2] : 0;
                    h=Math.max(h,reserved+b.h+Math.abs(layer.layer.dy)*2);
                }
            }
            layers.add(b);
        }
        for (int i=0;i<layers.size();i++) {
            Page.Overlay layer=page.overlays.get(i);
            Box b=layers.get(i);
            if (b==Box.HIDDEN) continue;
            double x=layer.x,y=layer.y,w=positions[i];
            if (layer.layer!=null) {
                Layer spec=layer.layer;
                double left=0,start=0,width=page.width,height=h;
                if (layer.area==Area.MARGIN) {
                    left=margin[3]; start=margin[0]; width=frame.width; height=h-start-margin[2];
                } else if (layer.area==Area.BODY) {
                    left=frame.left; start=top; width=frame.bodyWidth; height=h-top-bottom;
                }
                x=left+spec.position.x(width-w)+spec.dx;
                y=start+spec.position.y(height-b.h)+spec.dy;
            }
            if (x<-.001 || x+w>page.width+.001) throw new IllegalArgumentException("Overlay width exceeds page");
            if (y<-.001 || y+b.h>h+.001) throw new IllegalArgumentException("Overlay height exceeds page");
            layers.set(i,(layer.layer==null ? b : layer.layer.paint(b,w)).shift(x,y));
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
        for (Box layer:layers) layer.draw(c,0,0);
        if (pdf.marks.contains(PdfWeave.Debug.BREAKS))
            c.label("page "+(pdf.pageCount()+1)+" "+reason,1,h-6,page.width);
        if (pdf.trace!=null) pdf.trace.endPage();
        pdf.paintNanos += System.nanoTime()-start;
        pdf.emit(c, page.width, first ? page.anchor : null);
    }
}
