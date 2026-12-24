package io.github.docweavekit.pdf;

import java.awt.Color;
import java.awt.font.LineMetrics;
import io.github.docweavekit.pdf.Styles.Style;
import static io.github.docweavekit.pdf.PdfOutput.n;

/** Accumulate contiguous compatible runs, including font subset boundaries. */
final class DecorationLine {
    private TextDecoration spec;
    private Color color;
    private double x,end,y,width,size;

    void add(Canvas c,TextDecoration d,boolean strike,Style s,LineMetrics metrics,double left,double w,double base) {
        double pos=strike ? -.3 : .12, thickness=.05;
        if (metrics!=null) {
            double p=(strike ? metrics.getStrikethroughOffset() : metrics.getUnderlineOffset())/1000d;
            double t=(strike ? metrics.getStrikethroughThickness() : metrics.getUnderlineThickness())/1000d;
            if (Math.abs(p)<1 && (strike ? p<0 : p>0)) pos=p;
            if (t>0 && t<=.25) thickness=t;
        }
        double yy=base+pos*s.size+d.offset,ww=d.width==0 ? thickness*s.size : d.width;
        Color ink=d.color==null ? s.color : d.color;
        if (spec!=null && (Math.abs(left-end)>.001 || Math.abs(yy-y)>.001 || ww!=width ||
                size!=s.size || !color.equals(ink) || !spec.values.equals(d.values))) finish(c);
        if (spec==null) {
            x=left; y=yy; width=ww; color=ink; spec=d; size=s.size;
        }
        end=left+w;
    }

    void finish(Canvas c) {
        TextDecoration d=spec;
        spec=null;
        if (d==null || end<=x) return;
        double dash=d.dash>0 ? d.dash : size*.28;
        double gap=d.gap>0 ? d.gap : size*.15;
        c.ops.append("q ");
        switch (d.pattern) {
            case DOUBLE:
                double distance=d.separation>0 ? d.separation : width*2.3;
                c.line(color,width,x,y+distance,end,y+distance);
                break;
            case DASHED: c.ops.append("["+n(dash)+" "+n(gap)+"] 0 d "); break;
            case DASH_DOT: c.ops.append("["+n(dash)+" "+n(gap)+" "+n(width)+" "+n(gap)+"] 0 d "); break;
            case DOTTED:
                c.ops.append("1 J [0 "+n(d.dots>0 ? d.dots : Math.max(width*2.5,size*.17))+"] 0 d ");
                break;
            case WAVY:
                wave(c,d);
                c.ops.append("Q\n");
                return;
            default: break;
        }
        if (d.pattern==TextDecoration.Pattern.DOTTED) {
            double inset=Math.min(width/2,(end-x)/2);
            c.line(color,Math.min(width,end-x),x+inset,y,end-inset,y);
        } else c.line(color,width,x,y,end,y);
        c.ops.append("Q\n");
    }
    private void wave(Canvas c,TextDecoration d) {
        double amplitude=d.amplitude>0 ? d.amplitude : size*.075;
        double half=(d.wavelength>0 ? d.wavelength : size*.42)/2;
        double base=c.height-y;
        if ((end-x)/half>100000) throw new IllegalArgumentException("Wave pattern too dense");
        double extent=amplitude+width;
        c.ops.append(n(x)+" "+n(base-extent)+" "+n(end-x)+" "+n(2*extent)+" re W n "+
                Canvas.rgb(color)+" RG "+n(width)+" w "+n(x)+" "+n(base)+" m ");
        int count=(int)Math.ceil((end-x)/half);
        for (int i=0;i<count;i++) {
            if ((i&255)==0) c.pdf.out.checkpoint();
            double start=x+i*half,peak=base+(i%2==0 ? 1 : -1)*amplitude*4/3;
            c.ops.append(n(start+half/3)+" "+n(peak)+" "+n(start+2*half/3)+" "+n(peak)+" "+
                    n(start+half)+" "+n(base)+" c ");
        }
        c.ops.append("S ");
    }
}
