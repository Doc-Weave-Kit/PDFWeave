package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import io.github.docweavekit.pdf.Styles.Style;

import java.util.*;

final class Flow {
    final PdfWeave pdf;
    final Page page;
    final double width;
    final Style root;
    private final List<Box> boxes = new ArrayList<>();
    private Box header, footer;
    private double top, used, capacity, bottom;
    private boolean first = true;

    Flow(PdfWeave pdf, Page page) {
        this.pdf = pdf;
        this.page = page;
        root = pdf.styles.resolve(null, "page", page.classes);
        width = positive(page.width - 2 * page.margin);
        start();
    }

    private void start() {
        int number = pdf.pages.size() + 1;
        header =
                page.header == null
                        ? null
                        : page.header.apply(number).render().measure(pdf, root, width);
        footer =
                page.footer == null
                        ? null
                        : page.footer.apply(number).render().measure(pdf, root, width);
        top = page.margin + (header == null ? 0 : header.h + page.gap);
        bottom = page.margin + (footer == null ? 0 : footer.h + page.gap);
        capacity = positive((page.height == 0 ? 14400 : page.height) - top - bottom);
        used = 0;
        boxes.clear();
    }

    double remaining() {
        return capacity - used - (boxes.isEmpty() ? 0 : page.gap);
    }

    void add(Box b) {
        if (b.h > remaining() + .001) next();
        if (b.h > remaining() + .001) throw new IllegalArgumentException("Block exceeds page body");
        used += b.h + (boxes.isEmpty() ? 0 : page.gap);
        boxes.add(b);
    }

    void next() {
        if (page.height == 0) throw new IllegalArgumentException("Auto page exceeds 14400 pt");
        if (boxes.isEmpty())
            throw new IllegalArgumentException("Unbreakable content exceeds page body");
        emit();
        start();
    }

    void emit() {
        double h = page.height == 0 ? top + used + bottom : page.height;
        List<Box> layers = new ArrayList<>();
        for (Page.Overlay layer : page.overlays) {
            Box b = layer.component.render().measure(pdf, root, layer.width);
            if (layer.x + layer.width > page.width + .001)
                throw new IllegalArgumentException("Overlay width exceeds page");
            if (page.height == 0) h = Math.max(h, layer.y + b.h + bottom);
            else if (layer.y + b.h > h + .001)
                throw new IllegalArgumentException("Overlay height exceeds page");
            layers.add(b);
        }
        if (h <= 0 || h > 14400 || page.width > 14400)
            throw new IllegalArgumentException("Page dimensions must be in (0,14400] pt");
        Canvas c = new Canvas(pdf, h);
        c.fill(root.bg, 0, 0, page.width, h);
        if (page.cover != null) {
            java.awt.image.BufferedImage img = page.cover.image;
            double scale = Math.max(page.width / img.getWidth(), h / img.getHeight());
            double iw = img.getWidth() * scale, ih = img.getHeight() * scale;
            c.image(img, (page.width - iw) / 2, (h - ih) / 2, iw, ih);
        }
        if (header != null) header.draw(c, page.margin, page.margin);
        Box.stack(boxes, page.gap).draw(c, page.margin, top);
        if (footer != null) footer.draw(c, page.margin, h - page.margin - footer.h);
        for (int i = 0; i < layers.size(); i++) {
            Page.Overlay layer = page.overlays.get(i);
            layers.get(i).draw(c, layer.x, layer.y);
        }
        pdf.emit(c, page.width, first ? page.anchor : null);
        first = false;
    }
}
