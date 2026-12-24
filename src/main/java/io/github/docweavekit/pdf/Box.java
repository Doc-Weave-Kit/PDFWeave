package io.github.docweavekit.pdf;

import io.github.docweavekit.pdf.Styles.Style;

import java.util.*;

final class Box {
    static final Box HIDDEN = new Box(0,(c,x,y) -> {});
    interface Paint {
        void draw(Canvas c, double x, double y);
    }

    final double h, baseline;
    final Paint paint;
    double weight;
    Box withoutTop;
    Box atTop() { return withoutTop==null ? this : withoutTop; }
    java.util.function.DoubleFunction<Box> resize;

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
        if (this == HIDDEN) return this;
        if (dx == 0 && dy == 0) return this;
        return new Box(h, baseline, (c, x, y) -> draw(c, x + dx, y + dy));
    }

    private java.util.function.DoubleFunction<Box> extend;
    Box stretch(double height) {
        return extend == null || height<=h ? this : extend.apply(height);
    }

    Box wrap(Style s, double w) {
        if (this==HIDDEN) return this;
        if (s.margin!=null) {
            Style body=s.snapshot();
            body.margin=null;
            Box inner=wrap(body,w-s.margin[1]-s.margin[3]);
            return inner.inset(s.margin[0],s.margin[3],s.margin[2]);
        }
        double limit=s.contentLimit();
        if (h>limit+.001 && s.overflow!=Blocks.Overflow.CLIP) {
            double factor=limit/h;
            if (s.overflow!=Blocks.Overflow.SHRINK || factor<s.minScale)
                throw new IllegalArgumentException(s.label+" content requires "+PdfOutput.n(h)
                        +" pt, available "+PdfOutput.n(limit)+" pt ("+s.overflow+")");
            double free=s.inner(w)*(1-factor);
            double dx=s.align.equals("center") ? free/2 : s.align.equals("right") ? free : 0;
            Box scaled=new Box(limit,baseline*factor,(c,x,y)->
                    c.scaled(x+dx,y,factor,()->draw(c,0,0)));
            return scaled.wrap(s,w,0);
        }
        return wrap(s,w,0);
    }

    private Box inset(double top,double left,double bottom) {
        Box outer=new Box(h+top+bottom,baseline+top,(c,x,y)->draw(c,x+left,y+top));
        if (top>0) outer.withoutTop=inset(0,left,bottom);
        if (extend!=null) outer.extend=height->stretch(height-top-bottom).inset(top,left,bottom);
        return outer;
    }

    private Box wrap(Style s, double w, double minimum) {
        if (this == HIDDEN) return this;
        double height = Math.max(minimum,s.height(h));
        Box result = new Box(
                height,
                baseline + s.offset(height, h),
                (c, x, y) -> {
                    c.enter(s,x,y,w,height,h,null);
                    if (s.radius>0 || s.from!=null || s.shadow!=null)
                        Panel.paint(c,s,x,y,w,height,()->paintBody(c,s,x,y,w,height));
                    else {
                        c.fill(s.bg,x,y,w,height);
                        paintBody(c,s,x,y,w,height);
                        c.edges(s,x,y,w,height);
                    }
                    c.leave(s,x,y,w,height,h,baseline,null);
                });
        if (s.fixedHeight==0)
            result.extend = target -> wrap(s,w,s.maxHeight>0 ? Math.min(target,s.maxHeight) : target);
        return result;
    }

    private void paintBody(Canvas c,Style s,double x,double y,double w,double height) {
                    double left=x+s.pad[3], top=y+s.offset(height,h);
                    if (s.fixedHeight>0 || s.maxHeight>0)
                        c.clipped(left,y+s.pad[0],s.inner(w),height-s.pad[0]-s.pad[2],()->draw(c,left,top));
                    else draw(c,left,top);

    }

    static Box body(List<Box> children,double gap,double room) {
        double total=0;
        for (Box b:children) total+=b.weight;
        if (total<=0 || room<=0) return stack(children,gap);
        List<Box> slots=new ArrayList<>(children.size());
        for (Box b:children) slots.add(b.weight>0 ? new Box(room*b.weight/total,b.paint) : b);
        return stack(slots,gap);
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
