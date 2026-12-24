package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import io.github.docweavekit.pdf.Styles.Style;

import java.util.*;

final class Flow {
    final PdfWeave pdf;
    final Page page;
    final double width;
    final Style root;
    private final Flow parent;
    private final double gap;
    private final double outerWidth;
    private String label = "page";
    private int keepFrom = -1;
    private final List<Box> boxes = new ArrayList<>();
    private Box header, footer;
    private double top, used, capacity, bottom;
    private boolean first = true, pendingStart;

    Flow(PdfWeave pdf, Page page) {
        parent = null;
        gap = page.gap;
        outerWidth = page.width;
        this.pdf = pdf;
        this.page = page;
        root = pdf.styles.resolve(null, "page", page.classes);
        width = positive(page.width - 2 * page.margin);
        start();
    }

    // A child owns only its current fragment. A page transition flushes the
    // innermost fragment first and never replays a component or row iterator.
    Flow(Flow parent, Style style, double gap) {
        this.parent = parent;
        this.page = parent.page;
        this.pdf = parent.pdf;
        this.gap = gap;
        this.root = style;
        this.outerWidth = parent.width;
        this.width = style.inner(outerWidth);
    }

    void render(Iterable<? extends Component> items) {
        for (Component item : items) {
            pdf.out.checkpoint();
            pdf.components++;
            Block<?> block = item.render();
            String previous = label;
            label = block.label();
            int heldBefore = keepFrom;
            int before = boxes.size(), number = pdf.pageCount();
            try {
                if (block.together) add(block.measure(pdf, root, width));
                else block.flow(this);
                if (block.keep && !boxes.isEmpty()
                        && (number != pdf.pageCount() || boxes.size() > before)) {
                    int tail = boxes.size()-1;
                    keepFrom = number == pdf.pageCount() && tail == before && heldBefore >= 0
                            ? heldBefore : tail;
                }
            } finally { label = previous; }
        }
    }

    private void start() {
        pendingStart = false;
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
        if (pendingStart) start();
        double room = capacity;
        if (parent != null) {
            double outer = parent.remaining();
            if (root.min > outer + .001) return -1;
            room = outer - root.pad[0] - root.pad[2];
        }
        return room - used - (boxes.isEmpty() ? 0 : gap);
    }

    void add(Box b) {
        if (b.h > remaining() + .001) next(b.h, "");
        if (b.h > remaining() + .001) throw exceeds(b.h, "");
        append(b);
        keepFrom = -1;
    }

    private void append(Box b) {
        used += b.h + (boxes.isEmpty() ? 0 : gap);
        boxes.add(b);
    }

    IllegalArgumentException exceeds(double required, String detail) {
        return new IllegalArgumentException("Component " + label + ", page " + (pdf.pageCount()+1)
                + detail + ": required " + PdfOutput.n(required) + " pt, available "
                + PdfOutput.n(Math.max(0, remaining())) + " pt"
                + (keepFrom >= 0 ? " (keepWithNext)" : ""));
    }

    private void flush() {
        if (boxes.isEmpty()) return;
        if (parent == null) {
            emit();
            boxes.clear();
            used = 0;
            pendingStart = true;
        } else {
            parent.add(Box.stack(new ArrayList<>(boxes), gap).wrap(root, outerWidth));
            boxes.clear();
            used = 0;
        }
    }

    void next(double required, String detail) {
        if (page.height == 0 || (parent == null && (boxes.isEmpty() || keepFrom == 0)))
            throw exceeds(required, detail);
        List<Box> held = Collections.emptyList();
        if (keepFrom >= 0) {
            held = new ArrayList<>(boxes.subList(keepFrom, boxes.size()));
            boxes.subList(keepFrom, boxes.size()).clear();
            keepFrom = -1;
        }
        flush();
        if (parent != null) {
            used = 0;
            parent.next(required + root.pad[0] + root.pad[2], " / " + label + detail);
        }
        if (!held.isEmpty()) {
            if (pendingStart) start();
            keepFrom = 0;
            for (Box b : held) append(b);
        }
    }

    void pageBreak() {
        if (page.height == 0) throw new IllegalArgumentException("pageBreak requires a fixed page");
        keepFrom = -1;
        flush();
        if (parent != null) parent.pageBreak();
    }

    void finish() {
        if (parent != null) flush();
        else if (first || !boxes.isEmpty()) emit();
    }

    private void emit() {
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
        long start = System.nanoTime();
        Canvas c = new Canvas(pdf, h);
        c.fill(root.bg, 0, 0, page.width, h);
        if (page.cover != null) {
            double iw = Math.max(page.width, h / page.cover.ratio()), ih = iw * page.cover.ratio();
            page.cover.paint(c, (page.width - iw) / 2, (h - ih) / 2, iw, ih);
        }
        if (header != null) header.draw(c, page.margin, page.margin);
        Box.stack(boxes, page.gap).draw(c, page.margin, top);
        if (footer != null) footer.draw(c, page.margin, h - page.margin - footer.h);
        for (int i = 0; i < layers.size(); i++) {
            Page.Overlay layer = page.overlays.get(i);
            layers.get(i).draw(c, layer.x, layer.y);
        }
        pdf.paintNanos += System.nanoTime()-start;
        pdf.emit(c, page.width, first ? page.anchor : null);
        first = false;
    }
}
