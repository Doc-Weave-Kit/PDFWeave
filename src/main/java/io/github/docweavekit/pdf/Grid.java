package io.github.docweavekit.pdf;

import java.util.*;
import static io.github.docweavekit.pdf.Blocks.*;
import io.github.docweavekit.pdf.Styles.Style;

/** Zero tracks means natural-width wrapping. Fixed tracks accept column spans.
 * Each physical row is indivisible. Only unplaced items need replay on a width change.
 */
public final class Grid extends Block<Grid> {
    private final int tracks;
    private final Iterable<? extends Component> children;
    private double horizontal,vertical;
    private AlignItems alignment=AlignItems.START;

    Grid(int tracks,Iterable<? extends Component> children) {
        super(tracks==0 ? "wrap" : "grid");
        this.tracks=tracks;
        this.children=Objects.requireNonNull(children);
    }

    public Grid gap(double value) { return rowGap(value).columnGap(value); }
    public Grid rowGap(double value) { vertical=nonnegative(value); return this; }
    public Grid columnGap(double value) { horizontal=nonnegative(value); return this; }
    public Grid alignItems(AlignItems value) { alignment=Objects.requireNonNull(value); return this; }

    static double preferred(Block<?> b,PdfWeave pdf,Style parent,double available) {
        Style s=b.style(pdf,parent);
        double w=available;
        if (b.basis!=null && b.basis.unit!=Column.Unit.AUTO)
            w=b.basis.unit==Column.Unit.PERCENT ? available*b.basis.value/100 : b.basis.value;
        else if (b instanceof Text) w=((Text)b).intrinsic(pdf,s)[1]+s.horizontal();
        else if (b instanceof Picture) w=((Picture)b).naturalWidth(available)+s.horizontal();
        else if (b instanceof CanvasBlock && ((CanvasBlock)b).requestedWidth>0)
            w=((CanvasBlock)b).requestedWidth+s.horizontal();
        else if (b instanceof Table) w=((Table)b).preferred(s,available);
        return s.constrain(Math.min(available,Math.max(w,Math.max(s.minWidth,s.horizontal()+.001))));
    }

    private final class Entry {
        final Block<?> block;
        final Remeasure inputs;
        Entry(Block<?> b,boolean variable) {
            block=b;
            inputs=variable ? new Remeasure() : null;
        }
        Box measure(PdfWeave pdf,Style style,double width) {
            if (inputs==null) return block.measure(pdf,style,width);
            return inputs.measure(pdf,()->block.measure(pdf,style,width));
        }
    }

    private final class Rows {
        final PdfWeave pdf;
        final Style style;
        final Iterator<? extends Component> input;
        final boolean variable;
        final List<Entry> pending=new ArrayList<>();
        int count;

        Rows(PdfWeave pdf,Style style,boolean variable) {
            this.pdf=pdf;
            this.style=style;
            this.variable=variable;
            input=pdf.items(children).iterator();
        }

        boolean available(int i) {
            while (pending.size()<=i && input.hasNext()) {
                pdf.out.checkpoint();
                Block<?> block=pdf.render(input.next());
                if (block instanceof Sequence) block=((Sequence)block).horizontal(pdf);
                if (block==null) continue;
                if (block.span>Math.max(1,tracks)) throw new IllegalArgumentException("Span exceeds grid");
                pending.add(new Entry(block,variable));
            }
            return i<pending.size();
        }

        Box line(double width) {
            double unit=tracks==0 ? 0 : positive((width-horizontal*(tracks-1))/tracks);
            double x=0;
            int taken=0;
            count=0;
            List<Box> cells=new ArrayList<>();
            List<Double> offsets=new ArrayList<>();
            while (available(count)) {
                Entry entry=pending.get(count);
                int span=entry.block.span;
                if (tracks>0 && span>tracks-taken) break;
                double w=tracks==0 ? preferred(entry.block,pdf,style,width)
                        : unit*span+horizontal*(span-1);
                if (count>0 && x+w>width+.001) break;
                Box b=entry.measure(pdf,style,w);
                count++;
                if (b==Box.HIDDEN) continue;
                cells.add(b);
                offsets.add(x);
                x+=w+horizontal;
                taken+=span;
                if (tracks>0 && taken==tracks) break;
            }
            if (cells.isEmpty()) return Box.HIDDEN;
            double[] left=new double[cells.size()];
            for (int i=0;i<left.length;i++) left[i]=offsets.get(i);
            return ContainerLayout.align(cells.toArray(new Box[0]),left,alignment);
        }

        void advance() { pending.subList(0,count).clear(); }
    }

    @Override Box content(PdfWeave pdf,Style s,double width) {
        List<Box> result=new ArrayList<>();
        Rows rows=new Rows(pdf,s,false);
        double h=0;
        while (rows.available(0)) {
            Box b=rows.line(width);
            rows.advance();
            if (b==Box.HIDDEN) continue;
            h+=b.h+(result.isEmpty() ? 0 : vertical);
            checkHeight(pdf,h);
            result.add(b);
        }
        return result.isEmpty() ? Box.HIDDEN : Box.stack(result,vertical);
    }

    @Override void flow(Flow f) {
        Flow child=new Flow(f,f.current,vertical,keep,PageDecoration.CLONE);
        Rows rows=new Rows(f.pdf,f.current,f.variable);
        while (rows.available(0)) {
            double width=child.width;
            Box b=rows.line(width);
            if (b!=Box.HIDDEN && b.h>child.remaining()+.001) {
                child.next(b.h,", "+element+" row");
                if (child.width!=width) b=rows.line(child.width);
                if (b.h>child.remaining()+.001) throw child.exceeds(b.h,", "+element+" row");
            }
            child.add(b);
            rows.advance();
        }
        child.finish();
    }
}
