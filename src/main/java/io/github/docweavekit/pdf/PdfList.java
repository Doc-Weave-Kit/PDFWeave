package io.github.docweavekit.pdf;

import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.*;
import java.util.*;
import java.util.function.IntFunction;
import static io.github.docweavekit.pdf.Blocks.*;

/** Item content controls line height. Markers occupy a fixed gutter. */
public final class PdfList extends Block<PdfList> {
    public enum Bullet { DOT, TRIANGLE, STAR }
    private final Iterable<? extends Component> items;
    private IntFunction<String> numbers;
    private Bullet bullet = Bullet.DOT;
    private double size = 4, gutter = 18, dx, dy, gap = 4;
    private Color color;

    PdfList(Iterable<? extends Component> items) { super("list"); this.items = items; }
    public PdfList numbered() { return numbered(i -> i+"."); }
    public PdfList numbered(IntFunction<String> format) { numbers = Objects.requireNonNull(format); return this; }
    public PdfList bullet(Bullet value) { bullet = Objects.requireNonNull(value); numbers = null; return this; }
    public PdfList size(double value) { size = positive(value); return this; }
    public PdfList gutter(double value) { gutter = positive(value); return this; }
    public PdfList gap(double value) { gap = nonnegative(value); return this; }
    public PdfList color(Color value) { color = value; return this; }
    public PdfList offset(double x,double y) { dx = x; dy = y; return this; }

    private Shape marker(double x,double y) {
        double radius = size/2;
        if (bullet == Bullet.DOT) return new Ellipse2D.Double(x-radius,y-radius,size,size);
        Path2D path = new Path2D.Double();
        int count = bullet == Bullet.STAR ? 10 : 3;
        for (int i=0; i<count; i++) {
            double a = 2*Math.PI*i/count - (count==10 ? Math.PI/2 : 0);
            double r = count==10 && i%2==1 ? radius*.42 : radius;
            double px = x+Math.cos(a)*r, py = y+Math.sin(a)*r;
            if (i == 0) path.moveTo(px,py); else path.lineTo(px,py);
        }
        path.closePath();
        return path;
    }

    private Box item(PdfWeave pdf, Styles.Style s, double width, Component value, int index) {
        pdf.out.checkpoint();
        Box body = pdf.render(value).measure(pdf,s,positive(width-gutter));
        if (body == Box.HIDDEN) return body;
        Box label = numbers == null ? null : text(pdf.active == null ? numbers.apply(index) : pdf.active.once(() -> numbers.apply(index))).measure(pdf,s,positive(gutter-gap));
        double baseline = Double.isNaN(body.baseline) ? s.size : body.baseline;
        return new Box(body.h,baseline,(c,x,y) -> {
            body.draw(c,x+gutter,y);
            if (label != null) label.draw(c,x+dx,y+baseline-label.baseline+dy);
            else c.shape(marker(x+gutter-gap-size/2+dx,y+baseline-s.size*.32+dy),
                    color == null ? s.color : color,null,0,null);
        });
    }
    Box content(PdfWeave pdf, Styles.Style s, double w) {
        List<Box> result = new ArrayList<>();
        double height = 0;
        for (Component value : pdf.items(items)) {
            Box box = item(pdf,s,w,value,result.size()+1);
            if (box == Box.HIDDEN) continue;
            height += box.h;
            checkHeight(pdf,height);
            result.add(box);
        }
        return result.isEmpty() ? Box.HIDDEN : Box.stack(result,0);
    }
    @Override void flow(Flow f) {
        Styles.Style s = f.current;
        int index = 0;
        for (Component value : items) {
            int number = index+1;
            if (f.place(w -> item(f.pdf,s,s.inner(w),value,number).wrap(s,w))) index++;
        }
    }
}
