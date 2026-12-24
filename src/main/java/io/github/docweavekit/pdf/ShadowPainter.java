package io.github.docweavekit.pdf;

import java.awt.geom.*;
import java.util.*;
import static io.github.docweavekit.pdf.PdfOutput.*;

/** Forms are generated at paint time only. Coordinates inside masks are Y-down. */
final class ShadowPainter {
    private final PdfOutput out;
    private final Shadow s;
    private final double w,h,pad,width,height;
    private final double[] corners;
    private final String bbox;
    private ShadowPainter(PdfOutput out,Shadow s,double w,double h,double[] corners) {
        this.out=out;
        this.s=s;
        this.w=w;
        this.h=h;
        this.corners=corners;
        pad=s.mode==ShadowMode.HARD || s.blur==0 ? 0 : Math.ceil(s.blur*1.5)+1;
        width=w+2*pad;
        height=h+2*pad;
        bbox="[0 0 "+n(width)+" "+n(height)+"]";
    }
    static void paint(Canvas c,Shadow s,double x,double y,double w,double h,double[] radii,Path2D outline) {
        if (s.alpha==0 || w<=0 || h<=0) return;
        double sw=w+2*s.spread,sh=h+2*s.spread;
        if (sw<.001 || sh<.001) return;
        double[] r=radii.clone();
        for (int i=0;i<4;i++) r[i]=Math.max(0,r[i]+s.spread);
        Panel.normalize(r,sw,sh);
        ShadowPainter painter=new ShadowPainter(c.pdf.out,s,sw,sh,r);
        String key=s.mode+" "+s.color.getRGB()+" "+s.alpha+" "+s.dpi+" "+s.blur+" "+sw+" "+sh+Arrays.toString(r);
        Map<String,Integer> cache=c.pdf.shadows;
        Integer id=cache.get(key);
        if (id==null) {
            id=painter.form();
            if (cache.size()>=128) cache.remove(cache.keySet().iterator().next());
            cache.put(key,id);
        }
        c.images.add(id);
        double left=x-s.spread+s.dx-painter.pad, bottom=c.height-y+s.spread-s.dy+painter.pad-painter.height;
        c.ops.append("q "+n(left)+" "+n(bottom)+" "+n(painter.width)+" "+n(painter.height)+" re ");
        SvgPdf.path(c.ops,new AffineTransform(1,0,0,-1,0,c.height).createTransformedShape(outline));
        c.ops.append(" W* n 1 0 0 1 "+n(left)+" "+n(bottom)+" cm /I"+id+" Do Q\n");
    }

    private int form() {
        String state="<< /Type /ExtGState /ca "+n(s.alpha);
        StringBuilder paint=new StringBuilder("/A gs "+Canvas.rgb(s.color)+" rg ");
        if (pad==0) {
            paint.append("1 0 0 -1 0 "+n(height)+" cm ");
            SvgPdf.path(paint,Panel.path(0,0,w,h,corners,-1));
            paint.append(" f");
        } else {
            int mask=s.mode==ShadowMode.VECTOR ? vector() : gaussian();
            state+=" /SMask << /S /Luminosity /G "+ref(mask)+" >>";
            paint.append("0 0 "+n(width)+" "+n(height)+" re f");
        }
        return out.stream("/Type /XObject /Subtype /Form /BBox "+bbox+
                " /Resources << /ExtGState << /A "+state+" >> >> >>",bytes(paint.toString()),false);
    }
    private int mask(String resources,String commands) {
        return out.stream("/Type /XObject /Subtype /Form /BBox "+bbox+
                " /Group << /S /Transparency /I true /CS /DeviceGray >> /Resources << "+
                resources+" >>",bytes(commands),true);
    }
    private int vector() {
        // Begin the fade slightly inside the silhouette. Clamp on thin panels.
        double inset=Math.min(s.blur*.32,Math.min(w,h)*.45);
        double a=w-2*inset,b=h-2*inset,fade=s.blur+inset;
        double[] r=corners.clone();
        for (int i=0;i<4;i++) r[i]=Math.max(0,r[i]-inset);
        Panel.normalize(r,a,b);
        StringBuilder ops=new StringBuilder("1 0 0 -1 "+n(pad+inset)+" "+n(height-pad-inset)+" cm 1 g ");
        SvgPdf.path(ops,Panel.path(0,0,a,b,r,-1));
        ops.append(" f\n");
        String fn="/ColorSpace /DeviceGray /Extend [true false] /Function << /FunctionType 3 /Domain [0 1] "+
                "/Functions [<< /FunctionType 2 /Domain [0 1] /C0 [1] /C1 [0.5] /N 1.5 >> "+
                "<< /FunctionType 2 /Domain [0 1] /C0 [0] /C1 [0.5] /N 1.5 >>] /Bounds [0.5] /Encode [0 1 1 0] >>";
        StringBuilder res=new StringBuilder("/Shading << /E << /ShadingType 2 /Coords [0 0 0 "+n(-fade)+"] "+fn+" >>");
        // Rotate a top edge and its top-left quadrant into each side's coordinates.
        String[] transforms={"1 0 0 1 0 0","0 1 -1 0 "+n(a)+" 0","-1 0 0 -1 "+n(a)+" "+n(b),"0 -1 1 0 0 "+n(b)};
        for (int i=0;i<4;i++) {
            double len=(i%2==0 ? a : b)-r[i]-r[(i+1)%4];
            double radius=r[i],outer=radius+fade;
            ops.append("q "+transforms[i]+" cm ");
            if (len>.0005)
                ops.append("q "+n(radius)+" "+n(Math.min(1,Math.min(a,b)/2))+" "+n(len)+" "+n(-fade-Math.min(1,Math.min(a,b)/2))+" re W n /E sh Q ");
            res.append(" /C"+i+" << /ShadingType 3 /Coords [0 0 "+n(radius)+" 0 0 "+n(outer)+"] "+fn+" >>");
            ops.append("1 0 0 1 "+n(radius)+" "+n(radius)+" cm 0 0 "+n(-outer)+" "+n(-outer)+" re W n /C"+i+" sh Q\n");
        }
        return mask(res+" >>",ops.toString());
    }
    private int gaussian() {
        double scale=s.dpi/72d;
        int nx=(int)Math.ceil(width*scale),ny=(int)Math.ceil(height*scale);
        double sigma=s.blur*scale/2;
        int radius=(int)Math.ceil(3*sigma);
        long pixels=(long)nx*ny;
        if (pixels>4_000_000 || pixels*(2*radius+1)*2>240_000_000L)
            throw new IllegalArgumentException("Gaussian mask exceeds limits; reduce DPI, area or blur");
        java.awt.image.BufferedImage img=new java.awt.image.BufferedImage(nx,ny,java.awt.image.BufferedImage.TYPE_BYTE_GRAY);
        java.awt.Graphics2D g=img.createGraphics();
        try {
            g.scale(nx/width,ny/height);
            g.setColor(java.awt.Color.WHITE);
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.fill(Panel.path(pad,pad,w,h,corners,-1));
        } finally { g.dispose(); }
        byte[] data=((java.awt.image.DataBufferByte)img.getRaster().getDataBuffer()).getData();
        byte[] temp=new byte[data.length];
        double[] kernel=new double[2*radius+1];
        double total=0;
        for (int i=-radius;i<=radius;i++) total+=kernel[i+radius]=i==0 ? 1 : Math.exp(-.5*i*i/(sigma*sigma));
        for (int i=0;i<kernel.length;i++) kernel[i]/=total;
        convolve(data,temp,nx,ny,kernel);
        convolve(temp,data,ny,nx,kernel);
        int image=out.stream("/Type /XObject /Subtype /Image /ColorSpace /DeviceGray /BitsPerComponent 8 /Interpolate true /Width "+
                nx+" /Height "+ny,data,true);
        return mask("/XObject << /M "+ref(image)+" >>",n(width)+" 0 0 "+n(height)+" 0 0 cm /M Do");
    }
    private void convolve(byte[] input,byte[] output,int nx,int ny,double[] kernel) {
        int r=kernel.length/2;
        for (int y=0;y<ny;y++) {
            out.checkpoint();
            for (int x=0;x<nx;x++) {
                double value=0;
                for (int i=Math.max(-r,-x);i<=Math.min(r,nx-x-1);i++)
                    value+=kernel[i+r]*(input[y*nx+x+i]&255);
                output[x*ny+y]=(byte)Math.round(value);
            }
        }
    }
}
