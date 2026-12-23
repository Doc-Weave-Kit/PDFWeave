package io.github.docweavekit.pdf;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;

/** Explicit raster mode. Only isolated opacity, filter and mask groups allocate extra surfaces. */
final class SvgRaster {
    private final int width, height;
    private final double sx, sy;
    private int depth;

    SvgRaster(Svg svg, double scale) {
        width = (int) Math.ceil(svg.width * scale);
        height = (int) Math.ceil(svg.height * scale);
        if (width < 1 || height < 1 || (long) width * height > 16000000L)
            throw new IllegalArgumentException("SVG outside 1..16M pixels");
        sx = width / svg.width;
        sy = height / svg.height;
    }

    private BufferedImage surface() {
        return new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
    }

    private Graphics2D context(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.scale(sx, sy);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return g;
    }

    BufferedImage render(SvgLayer root) {
        BufferedImage img = surface();
        Graphics2D g = context(img);
        try {
            draw(g, root);
        } finally {
            g.dispose();
        }
        return img;
    }

    private void draw(Graphics2D parent, SvgLayer layer) {
        if (layer.opacity <= 0) return;
        Graphics2D g = (Graphics2D) parent.create();
        try {
            if (layer.clip != null) g.clip(layer.clip);
            g.setComposite(AlphaComposite.SrcOver.derive(layer.opacity));
            if (layer.effect == null
                    && layer.mask == null
                    && (layer.opacity == 1 || layer.children.isEmpty())) {
                body(g, layer);
                return;
            }
            if (++depth > 16 || (long) depth * width * height > 8000000)
                throw new IllegalArgumentException("SVG layers too large");
            BufferedImage img = surface();
            Graphics2D buffer = context(img);
            try {
                body(buffer, layer);
            } finally {
                buffer.dispose();
            }
            if (layer.effect != null) img = effect(img, layer.effect);
            if (layer.mask != null) {
                BufferedImage mask = render(layer.mask);
                for (int y = 0; y < height; y++)
                    for (int x = 0; x < width; x++) {
                        int m = mask.getRGB(x, y), pixel = img.getRGB(x, y);
                        double alpha = (m >>> 24) / 255d;
                        if (!layer.alphaMask)
                            alpha *=
                                    (((m >> 16) & 255) * .2126
                                                    + ((m >> 8) & 255) * .7152
                                                    + (m & 255) * .0722)
                                            / 255d;
                        img.setRGB(
                                x,
                                y,
                                (pixel & 0xffffff)
                                        | ((int) Math.round((pixel >>> 24) * alpha) << 24));
                    }
            }
            depth--;
            g.setTransform(new AffineTransform());
            g.drawImage(img, 0, 0, null);
        } finally {
            g.dispose();
        }
    }

    private void body(Graphics2D g, SvgLayer layer) {
        if (layer.image != null) g.drawImage(layer.image, layer.placement, null);
        else if (layer.paint != null) {
            g.setPaint(layer.paint);
            g.fill(layer.shape);
        }
        for (SvgLayer child : layer.children) draw(g, child);
    }

    private BufferedImage effect(BufferedImage source, SvgLayer.Effect fx) {
        BufferedImage mask = source;
        if (fx.shadow) {
            mask = surface();
            Graphics2D m = mask.createGraphics();
            try {
                m.drawImage(source, 0, 0, null);
                m.setComposite(AlphaComposite.SrcIn);
                m.setColor(fx.color);
                m.fillRect(0, 0, width, height);
            } finally {
                m.dispose();
            }
        }
        double sigma = Math.min(32, fx.sigma * Math.sqrt(sx * sy));
        if (sigma > 0) {
            int r = (int) Math.ceil(3 * sigma);
            float[] k = new float[2 * r + 1];
            double sum = 0;
            for (int i = -r; i <= r; i++)
                sum += k[i + r] = (float) Math.exp(-i * i / (2 * sigma * sigma));
            for (int i = 0; i < k.length; i++) k[i] /= sum;
            mask =
                    new ConvolveOp(new Kernel(k.length, 1, k), ConvolveOp.EDGE_NO_OP, null)
                            .filter(mask, null);
            mask =
                    new ConvolveOp(new Kernel(1, k.length, k), ConvolveOp.EDGE_NO_OP, null)
                            .filter(mask, null);
        }
        BufferedImage dest = surface();
        Graphics2D g = dest.createGraphics();
        try {
            g.drawImage(mask, (int) Math.round(fx.dx * sx), (int) Math.round(fx.dy * sy), null);
            if (fx.shadow) g.drawImage(source, 0, 0, null);
        } finally {
            g.dispose();
        }
        return dest;
    }
}
