package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import io.github.docweavekit.pdf.Styles.Style;

import java.util.*;

final class Flow {
    final PdfWeave pdf;
    final Page page;
    double width;
    final Style root;
    Style current;
    private final Flow parent;
    final double gap;
    // Retain a legal split of the last text fragment until its next sibling fits.
    private Box[] split;
    void allowSplit(Box left, Box right) { split = new Box[]{left,right}; }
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
        root.containerGap = gap;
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
        root.containerGap = gap;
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
            Style previousStyle = current;
            double available = width;
            int heldBefore = keepFrom;
            int before = boxes.size(), number = pdf.pageCount();
            try {
                Style rule = current = block.style(pdf,root);
                width = rule.constrain(available);
                if (block.together || rule.fixedHeight>0 || rule.maxHeight>0)
                    add(block.measure(pdf, root, width));
                else block.flow(this);
                if (block.keep && !boxes.isEmpty()
                        && (number != pdf.pageCount() || boxes.size() > before)) {
                    int tail = boxes.size()-1;
                    keepFrom = number == pdf.pageCount() && tail == before && heldBefore >= 0
                            ? heldBefore : tail;
                }
            } catch (IllegalArgumentException e) {
                if (pdf.out.cancelled || e instanceof LayoutFailure) throw e;
                throw new LayoutFailure(label + ", page " + (pdf.pageCount()+1) + ": " + e.getMessage(), e);
            } finally { label = previous; width = available; current = previousStyle; }
        }
    }

    private static final class LayoutFailure extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        LayoutFailure(String message,Throwable cause) { super(message,cause); }
    }

    private void start() {
        pendingStart = false;
        int number = pdf.pages.size() + 1;
        double pageWidth = page.width - 2*page.margin;
        header =
                page.header == null
                        ? null
                        : page.header.apply(number).render().measure(pdf, root, pageWidth);
        footer =
                page.footer == null
                        ? null
                        : page.footer.apply(number).render().measure(pdf, root, pageWidth);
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
        if (b == Box.HIDDEN) return;
        if (b.h > remaining() + .001) next(b.h, "");
        if (b.h > remaining() + .001) throw exceeds(b.h, "");
        append(b);
        split = null;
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
        if (page.height != 0 && split != null && keepFrom == boxes.size()-1 && keepFrom >= 0) {
            boxes.set(keepFrom,split[0]);
            boxes.add(split[1]);
            keepFrom++;
            split = null;
        }
        if (page.height == 0 || (parent == null && (boxes.isEmpty() || keepFrom == 0)))
            throw exceeds(required, detail);
        List<Box> held = Collections.emptyList();
        if (keepFrom >= 0) {
            held = new ArrayList<>(boxes.subList(keepFrom, boxes.size()));
            boxes.subList(keepFrom, boxes.size()).clear();
            keepFrom = -1;
        }
        if (parent==null) reason = "overflow " + label + detail;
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
        split = null;
        if (page.height == 0) throw new IllegalArgumentException("pageBreak requires a fixed page");
        keepFrom = -1;
        if (parent==null && !boxes.isEmpty()) reason = "explicit";
        flush();
        if (parent != null) parent.pageBreak();
    }

    void finish() {
        if (parent != null) flush();
        else if (first || !boxes.isEmpty()) emit();
    }

    private String reason = "end";
    private void emit() {
        PageRenderer.emit(pdf,page,root,boxes,header,footer,top,bottom,used,first,reason);
        reason = "end";
        first = false;
    }
}
