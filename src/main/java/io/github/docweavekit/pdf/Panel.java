package io.github.docweavekit.pdf;

import java.awt.geom.*;
import io.github.docweavekit.pdf.Styles.*;
import static io.github.docweavekit.pdf.PdfOutput.*;

/** Clockwise corners starting at top left. Each side owns two half arcs. */
final class Panel {
    static double[] radii(Style s,double w,double h) {
        double[] r=s.corners==null ? new double[]{s.radius,s.radius,s.radius,s.radius} : s.corners.clone();
        normalize(r,w,h);
        return r;
    }
    static void normalize(double[] r,double w,double h) {
        double factor=1;
        for (int i=0;i<4;i++) {
            double sum=r[i]+r[(i+1)%4];
            if (sum>0) factor=Math.min(factor,(i%2==0 ? w : h)/sum);
        }
        for (int i=0;i<4;i++) r[i]*=factor;
    }
    private static void arc(Path2D path,double cx,double cy,double r,int angle) {
        if (r==0) {
            if (path.getCurrentPoint()==null) path.moveTo(cx,cy);
            else path.lineTo(cx,cy);
        } else path.append(new Arc2D.Double(cx-r,cy-r,2*r,2*r,angle,-45,Arc2D.OPEN),true);
    }
    static Path2D path(double x,double y,double w,double h,double[] r,int side) {
        Path2D result=new Path2D.Double();
        for (int i=0;i<4;i++) {
            if (side>=0 && side!=i) continue;
            for (int j=0;j<2;j++) {
                int k=(i+j)%4;
                arc(result,x+(k==0 || k==3 ? r[k] : w-r[k]),y+(k<2 ? r[k] : h-r[k]),r[k],135-90*i-45*j);
            }
        }
        if (side<0) result.closePath();
        return result;
    }
    static void paint(Canvas c,Style s,double x,double y,double w,double h,Runnable body) {
        double[] r=radii(s,w,h);
        Path2D outline=path(x,y,w,h,r,-1);
        if (s.shadow!=null) ShadowPainter.paint(c,s.shadow,x,y,w,h,r,outline);
        if (s.from!=null) {
            String key=Canvas.rgb(s.from)+"|"+Canvas.rgb(s.to);
            if (c.pdf.gradients.size()>=256) c.pdf.gradients.clear();
            int id=c.pdf.gradients.computeIfAbsent(key,k->c.pdf.out.object(
                "<< /ShadingType 2 /ColorSpace /DeviceRGB /Coords [0 1 0 0] /Function << /FunctionType 2 /Domain [0 1] /C0 ["
                +Canvas.rgb(s.from)+"] /C1 ["+Canvas.rgb(s.to)+"] /N 1 >> /Extend [true true] >>"));
            c.shadings.add(id);
            c.clipPath(outline,()->c.ops.append("q "+n(w)+" 0 0 "+n(h)+" "+n(x)+" "+n(c.height-y-h)+" cm /S"+id+" sh Q\n"));
        } else c.shape(outline,s.bg,null,0,null);
        if (s.clip && s.radius>0) c.clipPath(outline,body);
        else body.run();
        for (int i=0;i<4;i++) {
            Stroke stroke=s.edge[i];
            if (stroke!=null && stroke.visible && stroke.color!=null && stroke.width>0)
                c.shape(path(x,y,w,h,r,i),null,stroke.color,stroke.width,stroke.dashes());
        }
    }
}
