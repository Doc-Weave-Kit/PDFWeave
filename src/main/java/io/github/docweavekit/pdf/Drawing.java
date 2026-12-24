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
    public void fill(Shape path, Color color) { check(); canvas.shape(path,color,null,0,null); }
    public void stroke(Shape path, Color color, double points) {
        check(); canvas.shape(path,null,color,Blocks.positive(points),null);
    }
    public void image(BufferedImage image, double x, double y, double w, double h) {
        check(); canvas.image(image,x,y,Blocks.positive(w),Blocks.positive(h));
    }
    public void text(String value, double x, double y, double w, PdfStyle options) {
        check();
        Blocks.text(value).style(options).measure(canvas.pdf,style,Blocks.positive(w)).draw(canvas,x,y);
    }
    public void transform(AffineTransform matrix, Consumer<Drawing> body) {
        check();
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
