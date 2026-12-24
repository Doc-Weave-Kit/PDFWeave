package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.PdfOutput.*;
import io.github.docweavekit.pdf.PdfWeave.Debug;

import io.github.docweavekit.pdf.Styles.*;

import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Canvas {
    GridLines grid;
    final PdfWeave pdf;
    final double height;
    final StringBuilder ops = new StringBuilder(), annots = new StringBuilder();
    final Set<Integer> fonts = new LinkedHashSet<>(), images = new LinkedHashSet<>();

    Canvas(PdfWeave pdf, double height) {
        this.pdf = pdf;
        this.height = height;
    }

    final Set<Integer> shadings=new LinkedHashSet<>();
    final Set<Integer> states=new LinkedHashSet<>();
    private AffineTransform rotation;
    private Area outlineClip;

    void layer(double x,double y,double degrees,double alpha,Runnable body) {
        if (alpha==0) return;
        AffineTransform prior=rotation;
        ops.append("q ");
        if (alpha<1) {
            int id=pdf.opacities.computeIfAbsent(alpha,v->pdf.out.object(
                    "<< /Type /ExtGState /ca "+n(v)+" /CA "+n(v)+" >>"));
            states.add(id);
            ops.append("/G"+id+" gs ");
        }
        if (degrees!=0) {
            double angle=Math.toRadians(degrees);
            rotation=prior==null ? new AffineTransform() : new AffineTransform(prior);
            rotation.rotate(angle,translateX+scale*x,translateY+scale*y);
            double[] m=new double[6];
            AffineTransform.getRotateInstance(-angle,x,height-y).getMatrix(m);
            for (double v:m) ops.append(SvgPdf.number(v)).append(' ');
            ops.append("cm ");
        }
        try { body.run(); }
        finally { rotation=prior; ops.append("Q\n"); }
    }
    void clipPath(Shape outline,Runnable body) {
        Area prior=outlineClip;
        AffineTransform device=new AffineTransform(scale,0,0,scale,translateX,translateY);
        if (rotation!=null) device.preConcatenate(rotation);
        outlineClip=new Area(device.createTransformedShape(outline));
        if (prior!=null) outlineClip.intersect(prior);
        ops.append("q ");
        SvgPdf.path(ops,new AffineTransform(1,0,0,-1,0,height).createTransformedShape(outline));
        ops.append(" W n\n");
        try { body.run(); }
        finally { ops.append("Q\n"); outlineClip=prior; }
    }
    static String rgb(Color color) {
        return n(color.getRed() / 255d)
                + " "
                + n(color.getGreen() / 255d)
                + " "
                + n(color.getBlue() / 255d);
    }

    private String point(double x, double y) {
        return n(x) + " " + n(height - y);
    }

    private double translateX, translateY, scale = 1;

    private Rectangle2D clip;

    void clipped(double x,double y,double w,double h,Runnable paint) {
        if (rotation!=null) {
            clipPath(new Rectangle2D.Double(x,y,w,h),paint);
            return;
        }
        Rectangle2D saved=clip;
        clip=new Rectangle2D.Double(translateX+x*scale,translateY+y*scale,w*scale,h*scale);
        if (saved!=null) clip=clip.createIntersection(saved);
        ops.append("q "+point(x,y+h)+" "+n(w)+" "+n(h)+" re W n\n");
        try { paint.run(); }
        finally { ops.append("Q\n"); clip=saved; }
    }

    void scaled(double x, double y, double factor, Runnable drawing) {
        double ox = translateX, oy = translateY, oldScale = scale;
        translateX += x * scale;
        translateY += y * scale;
        scale *= factor;
        String z = SvgPdf.number(factor);
        ops.append(
                "q " + z + " 0 0 " + z + " " + n(x) + " " + n(height * (1 - factor) - y) + " cm\n");
        try {
            drawing.run();
        } finally {
            ops.append("Q\n");
            translateX = ox;
            translateY = oy;
            scale = oldScale;
        }
    }

    void shape(Shape shape, Color fill, Color outline, double width, double[] dash) {
        if (fill == null && outline == null) return;
        ops.append("q 1 0 0 -1 0 " + n(height) + " cm\n");
        if (fill != null) ops.append(rgb(fill) + " rg\n");
        if (outline != null) {
            ops.append(rgb(outline) + " RG " + n(width) + " w 1 j\n");
            if (dash != null && dash.length == 2)
                ops.append("[" + n(dash[0]) + " " + n(dash[1]) + "] 0 d\n");
        }
        boolean evenOdd = SvgPdf.path(ops, shape);
        String paint = fill == null ? "S" : outline == null ? "f" : "B";
        if (fill != null && evenOdd) paint += "*";
        ops.append(paint).append(" Q\n");
    }

    void label(String value,double x,double y,double w) {
        Style label=new Style();
        label.size=5;
        label.color=Color.MAGENTA;
        Fonts.Face face=pdf.fonts.get(label.family,false,false);
        for (int i=0;i<value.length() && 3*i+4<=w;i++) {
            char ch=value.charAt(i);
            Fonts.Glyph glyph=face.glyph(ch>=32 && ch<127 ? ch : '?',pdf.out);
            text(glyph.id,glyph.encoded,x+3*i,y+5,label);
        }
    }

    void enter(Style s,double x,double y,double w,double h,double content,String cell) {
        if (pdf.trace!=null)
            pdf.trace.start(s,translateX+x*scale,translateY+y*scale,w*scale,h*scale,
                    content+s.pad[0]+s.pad[2]>h+.001,cell);
    }

    void leave(Style s,double x,double y,double w,double h,double content,double baseline,String cell) {
        if (pdf.trace!=null) pdf.trace.end();
        EnumSet<Debug> flags=pdf.marks;
        if (flags.isEmpty()) return;
        double top=y+s.offset(h,content);
        boolean overflow=content+s.pad[0]+s.pad[2]>h+.001;
        boolean showCell=cell!=null && flags.contains(Debug.CELLS);
        if (flags.contains(Debug.BOUNDS) || showCell || (overflow && flags.contains(Debug.OVERFLOW)))
            shape(new Rectangle2D.Double(x,y,w,h),null,
                    overflow && flags.contains(Debug.OVERFLOW) ? Color.RED : Color.MAGENTA,.3,null);
        if (flags.contains(Debug.PADDING))
            shape(new Rectangle2D.Double(x+s.pad[3],top,Math.max(0,w-s.pad[1]-s.pad[3]),content),null,Color.ORANGE,.3,null);
        if (flags.contains(Debug.BASELINE) && Double.isFinite(baseline))
            line(Color.BLUE,.25,x,top+baseline,x+w,top+baseline);
        StringJoiner parts=new StringJoiner(" ");
        if (showCell) parts.add(cell);
        if (flags.contains(Debug.IDS)) parts.add(s.label==null ? s.element : s.label);
        if (flags.contains(Debug.FONT)) parts.add(s.family);
        if (flags.contains(Debug.FONT_SIZE)) parts.add(n(s.size)+"pt");
        if (flags.contains(Debug.WEIGHT)) parts.add(s.bold ? "bold" : "normal");
        if (flags.contains(Debug.DIMENSIONS)) parts.add(n(w)+"x"+n(h));
        if (flags.contains(Debug.COORDINATES)) parts.add(n(x)+","+n(y));
        if (overflow && flags.contains(Debug.OVERFLOW)) parts.add("overflow");
        if (parts.length()>0 && h>=6) label(parts.toString(),x,y,w);
    }

    void panel(Style s, double x, double y, double w, double h) {
        if (s.radius == 0) {
            fill(s.bg, x, y, w, h);
            edges(s, x, y, w, h);
            return;
        }
        double r = Math.min(Math.min(w, h) / 2, s.radius);
        shape(new RoundRectangle2D.Double(x, y, w, h, 2 * r, 2 * r), s.bg, null, 0, null);
        for (int i = 0; i < 4; i++) {
            Stroke stroke = s.edge[i];
            if (stroke == null || !stroke.visible || stroke.width == 0 || stroke.color == null)
                continue;
            double cx = x + w / 2, cy = y + h / 2;
            double a = i % 2 == 0 ? w : h, b = i % 2 == 0 ? h : w;
            double half = a / 2;
            Path2D path = new Path2D.Double();
            path.append(new Arc2D.Double(-half, -b / 2, 2 * r, 2 * r, 135, -45, Arc2D.OPEN), false);
            path.lineTo(half - r, -b / 2);
            path.append(
                    new Arc2D.Double(half - 2 * r, -b / 2, 2 * r, 2 * r, 90, -45, Arc2D.OPEN),
                    true);
            AffineTransform t = AffineTransform.getTranslateInstance(cx, cy);
            t.quadrantRotate(i);
            shape(t.createTransformedShape(path), null, stroke.color, stroke.width, null);
        }
    }

    void fill(Color bg, double x, double y, double w, double h) {
        if (bg != null)
            ops.append(rgb(bg) + " rg " + point(x, y + h) + " " + n(w) + " " + n(h) + " re f\n");
    }

    void edges(Style s, double x, double y, double w, double h) {
        double[] xp = {x, x + w, x + w, x, x}, yp = {y, y, y + h, y + h, y};
        for (int i = 0; i < 4; i++) {
            Stroke stroke = s.edge[i];
            if (stroke != null && stroke.visible && stroke.color != null && stroke.width > 0)
                line(stroke.color, stroke.width, xp[i], yp[i], xp[i + 1], yp[i + 1]);
        }
    }

    void line(Color color, double width, double x, double y, double xx, double yy) {
        ops.append(
                rgb(color)
                        + " RG "
                        + n(width)
                        + " w "
                        + point(x, y)
                        + " m "
                        + point(xx, yy)
                        + " l S\n");
    }

    void text(int font, String codes, double x, double y, Style s) {
        text(font,codes,x,y,s,false);
    }

    void text(int font, String codes, double x, double y, Style s, boolean spaced) {
        fonts.add(font);
        ops.append(
                "BT /F"
                        + font
                        + " "
                        + n(s.size)
                        + " Tf "
                        + rgb(s.color)
                        + " rg "
                        + point(x, y)
                        + (spaced ? " Td [<" : " Td <")
                        + codes
                        + (spaced ? ">] TJ ET\n" : "> Tj ET\n"));
    }

    double destinationY(double x,double y) {
        Point2D p=new Point2D.Double(translateX+scale*x,translateY+scale*y);
        if (rotation!=null) p=rotation.transform(p,null);
        return Math.max(0,Math.min(height,height-p.getY()));
    }
    void link(String action, double x, double y, double w, double h) {
        x = translateX + x * scale;
        y = translateY + y * scale;
        w *= scale;
        h *= scale;
        if (rotation!=null) {
            Rectangle2D box=rotation.createTransformedShape(new Rectangle2D.Double(x,y,w,h)).getBounds2D();
            x=box.getX(); y=box.getY(); w=box.getWidth(); h=box.getHeight();
        }
        if (clip!=null) {
            Rectangle2D visible=clip.createIntersection(new Rectangle2D.Double(x,y,w,h));
            if (visible.isEmpty()) return;
            x=visible.getX();
            y=visible.getY();
            w=visible.getWidth();
            h=visible.getHeight();
        }
        if (outlineClip!=null && !outlineClip.contains(x,y,w,h)) {
            Area a=new Area(new Rectangle2D.Double(x,y,w,h));
            a.intersect(outlineClip);
            if (a.isEmpty()) return;
            Rectangle2D visible=a.getBounds2D();
            x=visible.getX(); y=visible.getY(); w=visible.getWidth(); h=visible.getHeight();
        }
        String key = action.substring(action.indexOf(':') + 1);
        String body = "/Subtype /Link /Border [0 0 0] ";
        if (action.startsWith("url:"))
            body += "/A << /S /URI /URI <" + hex(key.getBytes(StandardCharsets.US_ASCII)) + "> >>";
        else if (action.startsWith("file:")) {
            Integer file = pdf.files.get(key);
            if (file == null) throw new IllegalArgumentException("Attach before linking: " + key);
            if (key.toLowerCase(Locale.ROOT).endsWith(".pdf"))
                body +=
                        "/A << /S /GoToE /D [0 /Fit] /NewWindow true /T << /R /C /N "
                                + str(key)
                                + " >> >>";
            else {
                int appearance =
                        pdf.out.stream(
                                "/Type /XObject /Subtype /Form /BBox [0 0 "
                                        + n(w)
                                        + " "
                                        + n(h)
                                        + "] /Resources << >>",
                                new byte[0],
                                false);
                body =
                        "/Subtype /FileAttachment /FS "
                                + ref(file)
                                + " /Contents "
                                + str(key)
                                + " /Name /Paperclip /AP << /N "
                                + ref(appearance)
                                + " >>";
            }
        } else {
            if (action.startsWith("page:")) key = "@" + key;
            else if (key.startsWith("@"))
                throw new IllegalArgumentException("Reserved anchor prefix");
            pdf.jumps.add(key);
            body += "/A << /S /GoTo /D " + str(key) + " >>";
        }
        int id =
                pdf.out.object(
                        "<< /Type /Annot /Rect ["
                                + point(x, y + h)
                                + " "
                                + point(x + w, y)
                                + "] "
                                + body
                                + " >>");
        annots.append(ref(id)).append(' ');
    }

    void image(BufferedImage image, double x, double y, double w, double h) {
        int id = pdf.images.computeIfAbsent(image, this::embed);
        images.add(id);
        ops.append(
                "q " + n(w) + " 0 0 " + n(h) + " " + point(x, y + h) + " cm /I" + id + " Do Q\n");
    }

    void vector(Svg svg, double x, double y, double w, double h) {
        int id = pdf.vectors.computeIfAbsent(svg, asset -> new SvgPdf(this, asset).write(asset));
        images.add(id);
        ops.append(
                "q "
                        + SvgPdf.number(w / svg.width)
                        + " 0 0 "
                        + SvgPdf.number(-h / svg.height)
                        + " "
                        + point(x, y)
                        + " cm /I"
                        + id
                        + " Do Q\n");
    }

    int embed(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight(), len = Math.multiplyExact(w, h);
        byte[] rgb = new byte[Math.multiplyExact(len, 3)],
                alpha = img.getColorModel().hasAlpha() ? new byte[len] : null;
        int[] row = new int[w];
        boolean transparent = false;
        for (int y = 0; y < h; y++) {
            pdf.out.checkpoint();
            img.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = row[x];
                if (alpha != null) {
                    alpha[i] = (byte) (c >>> 24);
                    transparent |= alpha[i] != -1;
                }
                rgb[i * 3] = (byte) (c >> 16);
                rgb[i * 3 + 1] = (byte) (c >> 8);
                rgb[i * 3 + 2] = (byte) c;
            }
        }
        String dict =
                "/Type /XObject /Subtype /Image /Width "
                        + w
                        + " /Height "
                        + h
                        + " /BitsPerComponent 8 ";
        String mask =
                transparent
                        ? " /SMask "
                                + ref(pdf.out.stream(dict + "/ColorSpace /DeviceGray", alpha, true))
                        : "";
        return pdf.out.stream(dict + "/ColorSpace /DeviceRGB" + mask, rgb, true);
    }
}
