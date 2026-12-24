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
    private PageDecoration decoration=PageDecoration.CLONE;
    private boolean continued;
    boolean preferWhole;
    private int fragmentNumber=1;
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
    Flow(Flow parent, Style style, double gap, boolean keep, PageDecoration decoration) {
        this.parent = parent;
        this.decoration=decoration;
        this.page = parent.page;
        this.pdf = parent.pdf;
        this.localGap = gap;
        variable = parent.variable;
        movable = parent.movable || keep;
        sectionStart = parent.sectionStart;
        this.root = style;
        refresh();
    }

    private Bands bands;
    void bands(Bands templates) {
        if (templates!=null) {
            bands=templates.copy();
            refresh();
        }
    }
    PageFrame physical() { return parent==null ? frame : parent.physical(); }
    int fragment() { return parent==null ? physical().context.sectionPageNumber() : fragmentNumber; }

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
        if (bands!=null) {
            Flow saved=pdf.measuring;
            pdf.measuring=this;
            try { bands.measure(pdf,root,baseWidth,fragmentNumber); }
            finally { pdf.measuring=saved; }
        }
        if (parent==null && current!=null && current.margin!=null) current.margin[0]=0;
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
            Flow previousFlow=pdf.measuring;
            pdf.measuring=this;
            Style previousStyle = current;
            double available = width;
            int heldBefore = keepFrom;
            int before = boxes.size(), number = pdf.pageCount();
            try {
                Style rule = current = block.style(pdf,root);
                if (parent==null && boxes.isEmpty() && rule.margin!=null) rule.margin[0]=0;
                width = rule.constrain(available);
                if (block.fill) {
                    if (page.height==0 || rule.fixedHeight>0 || rule.maxHeight>0)
                        throw new IllegalArgumentException("fillRemaining needs a finite body without fixed/max height");
                    atomic(block);
                } else if (block.together || rule.fixedHeight>0 || rule.maxHeight>0)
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
                throw new LayoutFailure(path() + " (fragment "+fragment()+", width "+PdfOutput.n(width)+" pt)" + ", page " + (pdf.pageCount()+1) + ": " + e.getMessage(), e);
            } finally {
                label = previous;
                pdf.measuring=previousFlow;
                current = previousStyle;
                width = current == null ? baseWidth : current.constrain(baseWidth);
            }
        }
    }

    private static final class LayoutFailure extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        LayoutFailure(String message,Throwable cause) { super(message,cause); }
    }

    private String path() {
        return parent==null ? label : parent.path()+" / "+label;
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
            room = outer-root.verticalInsets()-(bands==null ? 0 : bands.height());
        }
        return room - used - (boxes.isEmpty() ? 0 : gap);
    }

    void spacer(double weight) {
        if (parent!=null || page.height==0)
            throw new IllegalArgumentException("Vertical spacer requires a fixed page body");
        Box space=new Box(0,(c,x,y)->{});
        space.weight=weight;
        add(space);
    }

    void atomic(Block<?> block) {
        place(w -> block.measure(pdf,root,w),block.fill,block instanceof Responsive);
    }

    boolean place(DoubleFunction<Box> layout) { return place(layout,false,false); }

    private boolean place(DoubleFunction<Box> layout,boolean fill,boolean dynamic) {
        Remeasure inputs = variable ? new Remeasure() : null;
        Style style = current;
        DoubleFunction<Box> measure = inputs == null ? layout :
                w -> inputs.measure(pdf,() -> layout.apply(style.constrain(w)));
        double initial = width, spacing = gap;
        Box b = measure.apply(width);
        if (b == Box.HIDDEN) return false;
        if (parent==null && boxes.isEmpty()) b=b.atTop();
        if (b.h > remaining() + .001) {
            next(b.h,"");
            if (dynamic || initial != width || spacing != gap) b = measure.apply(width);
            if (parent==null && boxes.isEmpty()) b=b.atTop();
        }
        if (fill) b=b.stretch(Math.max(0,remaining()));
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
                + (keepFrom >= 0 ? " (keepWithNext)" : "")+"; reduce insets or size, or allow splitting");
    }

    private Box fragment(List<Box> children,boolean more) {
        Style part=root;
        if (decoration==PageDecoration.CONTINUOUS) {
            part=root.fragment(!continued,!more);
            if (continued) part.edge[0]=null;
            if (more) {
                part.pad[2]=0;
                part.edge[2]=null;
                if (part.margin!=null) part.margin[2]=0;
            }
        }
        Box content=Box.stack(children,gap);
        if (bands!=null) content=bands.surround(content);
        Box result = content.wrap(part,outerWidth);
        if (variable && movable) result.resize = available -> {
            double w = root.constrain(available);
            double spacing = localGap < 0 ? parent.gap : localGap;
            root.containerGap = spacing;
            List<Box> resized = new ArrayList<>();
            for (Box b : children) resized.add(b.resize == null ? b : b.resize.apply(root.inner(w)));
            Box body=Box.stack(resized,spacing);
            if (bands!=null) {
                Bands copy=bands.copy();
                copy.measure(pdf,root,root.inner(w),fragmentNumber);
                body=copy.surround(body);
            }
            return body.wrap(root,w);
        };
        return result;
    }

    private void flush() { flush(true); }

    private void flush(boolean more) {
        if (boxes.isEmpty()) return;
        if (parent == null) {
            emit();
            boxes.clear();
            used = 0;
        } else {
            parent.add(fragment(new ArrayList<>(boxes),more));
            if (more) fragmentNumber++;
            if (more && decoration==PageDecoration.CONTINUOUS) {
                continued=true;
                root.pad[0]=0;
                if (root.margin!=null) root.margin[0]=0;
            }
            boxes.clear();
            used = 0;
        }
    }

    boolean canAdvance() {
        if (page.height==0) return false;
        return (!boxes.isEmpty() && keepFrom!=0) || (parent!=null && parent.canAdvance());
    }

    void next(double required, String detail) {
        // Move at most one bounded prefix. No provider replay on a uniform page.
        if (preferWhole && parent!=null && parent.canAdvance() && !variable && fragmentNumber==1) {
            preferWhole=false;
            parent.next(required, " / "+label+detail);
            refresh();
            if (required<=remaining()+.001) return;
        }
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
                append(parent==null && boxes.isEmpty() ? b.atTop() : b);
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
        if (parent != null) flush(false);
        else if (first || !boxes.isEmpty()) emit();
    }

    private String reason = "end";
    private void emit() {
        PageRenderer.emit(pdf,page,root,boxes,frame,used,first,reason);
        reason = "end";
        first = false;
    }
}
