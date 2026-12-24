package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import io.github.docweavekit.pdf.Styles.Style;

import java.util.*;
import java.util.function.DoubleFunction;

final class Flow {
    final PdfWeave pdf;
    final Page page;
    double width;
    final Style root;
    Style current;
    private final Flow parent;
    double gap;
    final boolean variable;
    final boolean movable;
    private final int sectionStart;
    private final double localGap;
    // Retain a legal split of the last text fragment until its next sibling fits.
    private Box[] split;
    void allowSplit(Box left, Box right) { split = new Box[]{left,right}; }
    private double outerWidth, baseWidth;
    private String label = "page";
    private int keepFrom = -1;
    private final List<Box> boxes = new ArrayList<>();
    private PageFrame frame;
    private double used;
    private boolean first = true, pendingBreak;

    Flow(PdfWeave pdf, Page page) {
        parent = null;
        sectionStart = pdf.pageCount();
        localGap = -1;
        variable = page.variable(pdf.defaults);
        movable = false;
        outerWidth = page.width;
        this.pdf = pdf;
        this.page = page;
        root = pdf.styles.resolve(null, "page", page.classes);
        start();
    }

    // A child owns only its current fragment. A page transition flushes the
    // innermost fragment first and never replays a component or row iterator.
    Flow(Flow parent, Style style, double gap, boolean keep) {
        this.parent = parent;
        this.page = parent.page;
        this.pdf = parent.pdf;
        this.localGap = gap;
        variable = parent.variable;
        movable = parent.movable || keep;
        sectionStart = parent.sectionStart;
        this.root = style;
        refresh();
    }

    private void refresh() {
        if (parent == null) {
            baseWidth = frame.bodyWidth;
            gap = frame.options.gap;
        } else {
            gap = localGap < 0 ? parent.gap : localGap;
            outerWidth = parent.width;
            baseWidth = root.inner(outerWidth);
        }
        root.containerGap = gap;
        width = current == null ? baseWidth : current.constrain(baseWidth);
    }

    private boolean prepare() {
        if (parent != null) {
            if (!parent.prepare()) return false;
            refresh();
        } else {
            if (!pendingBreak) return false;
            reason = "explicit";
            flush();
            start();
        }
        return true;
    }

    void render(Iterable<? extends Component> items) {
        for (Component item : items) {
            pdf.out.checkpoint();
            pdf.components++;
            Block<?> block = item.render();
            if (block instanceof Sequence) {
                block=((Sequence)block).horizontal(pdf);
                if (block==null) continue;
            }
            if (!(block instanceof Break || block instanceof Reserve)) prepare();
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
                    atomic(block);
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
            } finally {
                label = previous;
                current = previousStyle;
                width = current == null ? baseWidth : current.constrain(baseWidth);
            }
        }
    }

    private static final class LayoutFailure extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        LayoutFailure(String message,Throwable cause) { super(message,cause); }
    }

    private void start() {
        pendingBreak = false;
        frame = new PageFrame(pdf,page,root,sectionStart);
        refresh();
        used = 0;
        boxes.clear();
    }

    double remaining() {
        double room = parent == null ? frame.capacity : 0;
        if (parent != null) {
            double outer = parent.remaining();
            if (root.min > outer + .001) return -1;
            room = outer - root.pad[0] - root.pad[2];
        }
        return room - used - (boxes.isEmpty() ? 0 : gap);
    }

    void atomic(Block<?> block) {
        place(w -> block.measure(pdf,root,w));
    }

    boolean place(DoubleFunction<Box> layout) {
        Remeasure inputs = variable ? new Remeasure() : null;
        Style style = current;
        DoubleFunction<Box> measure = inputs == null ? layout :
                w -> inputs.measure(pdf,() -> layout.apply(style.constrain(w)));
        double initial = width, spacing = gap;
        Box b = measure.apply(width);
        if (b == Box.HIDDEN) return false;
        if (b.h > remaining() + .001) {
            next(b.h,"");
            if (initial != width || spacing != gap) b = measure.apply(width);
        }
        if (variable) b.resize = measure;
        accept(b);
        return true;
    }

    void add(Box b) {
        if (b == Box.HIDDEN) return;
        if (b.h > remaining() + .001) {
            double oldWidth = baseWidth, oldGap = gap;
            next(b.h,"");
            if ((oldWidth != baseWidth || oldGap != gap) && b.resize != null) b = b.resize.apply(baseWidth);
        }
        accept(b);
    }

    private void accept(Box b) {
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

    private Box fragment(List<Box> children) {
        Box result = Box.stack(children,gap).wrap(root,outerWidth);
        if (variable && movable) result.resize = available -> {
            double w = root.constrain(available);
            double spacing = localGap < 0 ? parent.gap : localGap;
            root.containerGap = spacing;
            List<Box> resized = new ArrayList<>();
            for (Box b : children) resized.add(b.resize == null ? b : b.resize.apply(root.inner(w)));
            return Box.stack(resized,spacing).wrap(root,w);
        };
        return result;
    }

    private void flush() {
        if (boxes.isEmpty()) return;
        if (parent == null) {
            emit();
            boxes.clear();
            used = 0;
        } else {
            parent.add(fragment(new ArrayList<>(boxes)));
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
        double oldWidth = baseWidth, oldGap = gap;
        if (parent==null) reason = "overflow " + label + detail;
        flush();
        if (parent != null) {
            used = 0;
            parent.next(required + root.pad[0] + root.pad[2], " / " + label + detail);
            refresh();
        } else start();
        if (!held.isEmpty()) {
            keepFrom = 0;
            for (Box b : held) {
                if ((oldWidth != baseWidth || oldGap != gap) && b.resize != null) b = b.resize.apply(baseWidth);
                append(b);
            }
        }
    }

    void pageBreak() {
        split = null;
        if (page.height == 0) throw new IllegalArgumentException("pageBreak requires a fixed page");
        keepFrom = -1;
        if (parent == null) pendingBreak = !boxes.isEmpty();
        else {
            flush();
            parent.pageBreak();
        }
    }

    void finish() {
        if (parent != null) flush();
        else if (first || !boxes.isEmpty()) emit();
    }

    private String reason = "end";
    private void emit() {
        PageRenderer.emit(pdf,page,root,boxes,frame,used,first,reason);
        reason = "end";
        first = false;
    }
}
