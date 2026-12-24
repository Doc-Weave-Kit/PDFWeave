package io.github.docweavekit.pdf;

import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import static io.github.docweavekit.pdf.PdfOutput.n;

/** Local top-left point coordinates. Valid only for the duration of a canvas callback. */
public final class Drawing {
    public final double width, height;
    private final Canvas canvas;
    private final Styles.Style style;
    private boolean active;

    Drawing(Canvas canvas, Styles.Style style, double width, double height) {
        this.canvas = canvas;
        this.style = style;
        this.width = width;
        this.height = height;
    }

    void paint(double x, double y, Consumer<Drawing> painter) {
        active = true;
        try { canvas.scaled(x,y,1,() -> painter.accept(this)); }
        finally { active = false; }
    }
    private void check() {
        if (!active) throw new IllegalStateException("Expired drawing");
        canvas.pdf.out.checkpoint();
    }
    public void line(double x1, double y1, double x2, double y2, String color, double thickness) {
        stroke(new Line2D.Double(x1,y1,x2,y2), ink(color), thickness);
    }
    public void fillRect(double x, double y, double w, double h, String color) {
        fill(rect(x,y,w,h), ink(color));
    }
    public void strokeRect(double x, double y, double w, double h, String color, double thickness) {
        stroke(rect(x,y,w,h), ink(color), thickness);
    }
    public void fillCircle(double cx, double cy, double radius, String color) {
        fill(circle(cx,cy,radius), ink(color));
    }
    public void strokeCircle(double cx, double cy, double radius, String color, double thickness) {
        stroke(circle(cx,cy,radius), ink(color), thickness);
    }
    public void fillRoundRect(double x, double y, double w, double h, double radius, String color) {
        double diameter = 2 * Blocks.nonnegative(radius);
        fill(new RoundRectangle2D.Double(x,y,Blocks.positive(w),Blocks.positive(h),diameter,diameter),
                ink(color));
    }
    private static Rectangle2D rect(double x, double y, double w, double h) {
        return new Rectangle2D.Double(x,y,Blocks.positive(w),Blocks.positive(h));
    }
    private static Ellipse2D circle(double x, double y, double r) {
        double diameter = 2 * Blocks.positive(r);
        return new Ellipse2D.Double(x-r,y-r,diameter,diameter);
    }
    private static Color ink(String value) {
        Color color = Styles.color(value);
        if (color == null) throw new IllegalArgumentException("Expected a solid color");
        return color;
    }
    public void fill(Shape path, Color color) { check(); canvas.shape(path,color,null,0,null); }
    public void stroke(Shape path, Color color, double points) {
        check(); canvas.shape(path,null,color,Blocks.positive(points),null);
    }
    public void image(BufferedImage image, double x, double y, double w, double h) {
        check(); canvas.image(image,x,y,Blocks.positive(w),Blocks.positive(h));
    }
    public void text(String value, double x, double y, double w) {
        text(value,x,y,w,PdfStyle.style());
    }
    /** Unwrapped advance of the widest line, excluding padding. */
    public double measureText(String value, PdfStyle options) {
        check();
        Blocks.Text text = Blocks.text(value).style(options);
        return text.intrinsic(canvas.pdf,text.style(canvas.pdf,style))[1];
    }
    public void text(String value, double x, double y, double w, PdfStyle options) {
        check();
        Blocks.text(value).style(options).measure(canvas.pdf,style,Blocks.positive(w)).draw(canvas,x,y);
    }
    public void translate(double x, double y, Consumer<Drawing> body) {
        transform(AffineTransform.getTranslateInstance(x,y),body);
    }
    public void rotate(double degrees, double x, double y, Consumer<Drawing> body) {
        transform(AffineTransform.getRotateInstance(Math.toRadians(degrees),x,y),body);
    }
    public void scale(double x, double y, Consumer<Drawing> body) {
        transform(AffineTransform.getScaleInstance(x,y),body);
    }
    public void clip(double x, double y, double w, double h, Consumer<Drawing> body) {
        clip(rect(x,y,w,h),body);
    }
    public void transform(AffineTransform matrix, Consumer<Drawing> body) {
        check();
        if (matrix.getDeterminant() == 0) throw new IllegalArgumentException("Singular transform");
        AffineTransform flip = new AffineTransform(1,0,0,-1,0,canvas.height);
        AffineTransform local = new AffineTransform(flip);
        local.concatenate(matrix);
        local.concatenate(flip);
        double[] values = new double[6];
        local.getMatrix(values);
        StringBuilder command = new StringBuilder();
        for (double d : values) command.append(n(d)).append(' ');
        scoped(command.append("cm").toString(),body);
    }
    public void clip(Shape shape, Consumer<Drawing> body) {
        check();
        Shape local = new AffineTransform(1,0,0,-1,0,canvas.height).createTransformedShape(shape);
        StringBuilder path = new StringBuilder();
        boolean even = SvgPdf.path(path, local);
        scoped(path.append(even ? "W* n" : "W n").toString(),body);
    }
    private void scoped(String op, Consumer<Drawing> body) {
        canvas.ops.append("q ").append(op).append('\n');
        try { body.accept(this); } finally { canvas.ops.append("Q\n"); }
    }
}
