package io.github.docweavekit.pdf;

import java.util.List;
import io.github.docweavekit.pdf.TextLayout.Letter;
import io.github.docweavekit.pdf.Styles.Style;

final class TextPainter {
    private static void justify(List<Letter> row,double[] extra,double space,double limit) {
        boolean started=false;
        int count=0;
        boolean[] gaps=new boolean[row.size()];
        for (int i=0;i+1<row.size();i++) {
            int a=row.get(i).cp(), b=row.get(i+1).cp();
            if (a!=' ') started=true;
            if ((started && a==' ' && b!=' ') || (LineBreaker.cjk(a) && LineBreaker.cjk(b))) {
                gaps[i]=true;
                count++;
            }
        }
        if (count==0) return;
        double delta=Math.min(limit,space/count);
        for (int i=0;i<gaps.length;i++) if (gaps[i]) extra[i]+=delta;
    }

    static Box line(List<Letter> row,Style s,double area,boolean expand) {
        boolean justify=expand && s.align.equals("justify");
        if (justify) while (!row.isEmpty() && row.get(row.size()-1).cp()==' ') row.remove(row.size()-1);
        double[] extra=new double[row.size()];
        double width=0,h=s.size*s.leading,size=s.size;
        for (int i=0;i<row.size();i++) {
            Letter l=row.get(i);
            double spacing=i+1<row.size() ? l.style.letter : 0;
            extra[i]=spacing+(l.cp()==' ' ? l.style.word : 0);
            width+=l.advance+spacing;
            h=Math.max(h,l.style.size*l.style.leading);
            size=Math.max(size,l.style.size);
        }
        if (justify && area>width) justify(row,extra,area-width,s.stretch);
        double dx=s.align.equals("center") ? (area-width)/2 : s.align.equals("right") ? area-width : 0;
        double baseline=h/2+size*.34, height=h;
        return new Box(h,baseline,(c,x,y)->paint(c,x+dx,y,height,baseline,row,extra));
    }

    private static void paint(Canvas c,double x,double y,double height,double baseline,
                              List<Letter> row,double[] extra) {
        DecorationLine under=null,through=null;
        for (int i=0;i<row.size();) {
            Letter first=row.get(i);
            int font=first.glyph.id;
            Style s=first.style;
            StringBuilder codes=new StringBuilder();
            double w=0;
            boolean spaced=false;
            while (i<row.size()) {
                Letter next=row.get(i);
                if (next.style!=s || next.glyph.id!=font || next.action!=first.action) break;
                w+=next.glyph.width*s.size/1000+extra[i];
                codes.append(next.glyph.encoded);
                if (extra[i]!=0) {
                    spaced=true;
                    codes.append("> ").append(PdfOutput.n(-1000*extra[i]/s.size)).append(" <");
                }
                i++;
            }
            double left=x+s.dx,top=y+s.dy,base=top+baseline;
            c.fill(s.bg,left,top,w,height);
            c.text(font,codes.toString(),left,base,s,spaced);
            if (first.action!=null) c.link(first.action,left,top,w,height);
            if (s.underline || first.action!=null && !s.underlineSet) {
                if (under==null) under=new DecorationLine();
                under.add(c,s.under,false,s,first.glyph.metrics,left,w,base);
            } else if (under!=null) under.finish(c);
            if (s.strike) {
                if (through==null) through=new DecorationLine();
                through.add(c,s.through,true,s,first.glyph.metrics,left,w,base);
            } else if (through!=null) through.finish(c);
            if (c.pdf.trace!=null || c.pdf.marks.contains(PdfWeave.Debug.FONT)
                    || c.pdf.marks.contains(PdfWeave.Debug.WEIGHT) || c.pdf.marks.contains(PdfWeave.Debug.FONT_SIZE)) {
                c.enter(s,left,top,w,height,height,null);
                c.leave(s,left,top,w,height,height,baseline,null);
            }
            x+=w;
        }
        if (under!=null) under.finish(c);
        if (through!=null) through.finish(c);
    }
}
