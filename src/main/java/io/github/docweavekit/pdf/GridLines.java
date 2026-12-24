package io.github.docweavekit.pdf;

import io.github.docweavekit.pdf.Styles.*;
import java.util.*;

/** Collapse coincident edges even when spans subdivide the other side. */
final class GridLines {
    private static final class Segment {
        final long start,end;
        final Stroke stroke;
        Segment(double a,double b,Stroke s) {
            start=Math.round(a*1000);
            end=Math.round(b*1000);
            stroke=s;
        }
    }
    private final Map<Long,List<Segment>> lines=new LinkedHashMap<>();
    private final double[] outside;
    private GridLines(Style panel,double x,double y,double w,double h) {
        outside=new double[]{y,x+w,y+h,x};
        for (int i=0;i<4;i++) {
            Stroke edge=panel.edge[i];
            if (panel.pad[i]>0 || edge==null || !edge.visible || edge.color==null || edge.width<=0)
                outside[i]=Double.NaN;
        }
    }
    private void add(boolean vertical,double pos,double a,double b,Stroke s) {
        if (s==null || !s.visible || s.color==null || s.width<=0) return;
        int side=vertical ? 1 : 0;
        if (Math.abs(pos-outside[side])<.0005 || Math.abs(pos-outside[side+2])<.0005) return;
        long key=(Math.round(pos*1000)<<1)+(vertical ? 1 : 0);
        lines.computeIfAbsent(key,k->new ArrayList<>()).add(new Segment(a,b,s));
    }
    void cell(Style style,double x,double y,double w,double h) {
        add(false,y,x,x+w,style.edge[0]);
        add(true,x+w,y,y+h,style.edge[1]);
        add(false,y+h,x,x+w,style.edge[2]);
        add(true,x,y,y+h,style.edge[3]);
    }
    void paint(Canvas c) {
        lines.forEach((key,segments)->{
            boolean vertical=(key&1)!=0;
            double pos=(key>>1)/1000d;
            segments.sort(Comparator.comparingLong(a->a.start));
            TreeSet<Long> cuts=new TreeSet<>();
            for (Segment s:segments) { cuts.add(s.start); cuts.add(s.end); }
            List<Segment> active=new ArrayList<>();
            int i=0;
            long prev=cuts.first();
            for (long end:cuts) {
                if (prev==end) continue;
                while (i<segments.size() && segments.get(i).start<=prev) active.add(segments.get(i++));
                Stroke best=null;
                for (Iterator<Segment> it=active.iterator();it.hasNext();) {
                    Segment s=it.next();
                    if (s.end<end) it.remove();
                    else if (best==null || best.width<=s.stroke.width) best=s.stroke;
                }
                if (best!=null) {
                    double a=prev/1000d,b=end/1000d;
                    if (vertical) c.line(best.color,best.width,pos,a,pos,b);
                    else c.line(best.color,best.width,a,pos,b,pos);
                }
                prev=end;
            }
        });
    }
    static Box wrap(Box body,Style panel,double width) {
        return new Box(body.h,body.baseline,(c,x,y)->{
            GridLines previous=c.grid;
            c.grid=new GridLines(panel,x,y,width,body.h);
            try { body.draw(c,x,y); c.grid.paint(c); }
            finally { c.grid=previous; }
        });
    }
}
