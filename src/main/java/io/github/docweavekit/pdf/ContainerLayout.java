package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import io.github.docweavekit.pdf.Styles.Style;
import java.util.*;

final class ContainerLayout {
    static Box measure(Group group,PdfWeave pdf,Style style,double width) {
        style.containerGap = group.gap;
        if (group.weights!=null) return columns(group,pdf,style,width);
        List<Box> boxes = new ArrayList<>();
        double h = 0;
        for (Component child : group.children) {
            Box b = pdf.render(child).measure(pdf,style,width);
            if (b==Box.HIDDEN) continue;
            h += b.h + (boxes.isEmpty() ? 0 : group.gap);
            group.checkHeight(pdf,h);
            boxes.add(b);
        }
        return boxes.isEmpty() ? Box.HIDDEN : Box.stack(boxes,group.gap);
    }

    private static Box columns(Group g,PdfWeave pdf,Style s,double width) {
        List<Block<?>> children = new ArrayList<>();
        double[] grow = new double[g.children.length];
        double[] widths = new double[g.children.length];
        double total = 0, preferred=0, minimum=0, reserved=0;
        double[] lower = new double[g.children.length], upper = new double[g.children.length];
        double[] floor = new double[g.children.length];
        boolean row = g.element.equals("row");
        for (int i=0;i<g.children.length;i++) {
            Block<?> block = pdf.render(g.children[i]);
            if (block instanceof Sequence) {
                block=((Sequence)block).horizontal(pdf);
                if (block==null) continue;
            }
            int k = children.size();
            children.add(block);
            boolean natural = row && block.basis==null && block.flex==0;
            if (natural && block instanceof Text) {
                Style local=block.style(pdf,s);
                double[] range=((Text)block).intrinsic(pdf,local);
                double pad=local.horizontal();
                floor[k]=Math.max(local.minWidth,pad+Math.max(.001,range[0]));
                widths[k]=Math.max(floor[k],pad+range[1]);
                if (local.maxWidth>0) {
                    if (local.maxWidth<floor[k]-.001)
                        throw new IllegalArgumentException(block.label()+" cannot fit natural text within maxWidth");
                    widths[k]=Math.min(widths[k],local.maxWidth);
                }
                minimum+=floor[k];
                preferred+=widths[k];
            } else if (natural && block instanceof Picture && ((Picture)block).preferred(0)>0) {
                Picture image = (Picture)block;
                widths[k] = image.naturalWidth(0)+block.style(pdf,s).horizontal();
            } else if (natural && block instanceof CanvasBlock && ((CanvasBlock)block).requestedWidth>0) {
                widths[k]=((CanvasBlock)block).requestedWidth+block.style(pdf,s).horizontal();
            } else if (block.basis==null || block.basis.unit==Column.Unit.AUTO) {
                grow[k] = block.flex>0 ? block.flex : positive(g.weights[i]);
                total += grow[k];
                Style local=block.style(pdf,s);
                double pad=local.horizontal();
                lower[k]=Math.max(local.minWidth,pad+.001);
                if (block instanceof Text)
                    lower[k]=Math.max(lower[k],((Text)block).intrinsic(pdf,local)[0]+pad);
                upper[k]=local.maxWidth>0 ? local.maxWidth : width;
                if (upper[k]<lower[k]-.001) throw new IllegalArgumentException(block.label()+" has conflicting widths");
                reserved+=lower[k];
            }
        }
        int n=children.size();
        if (n==0) return Box.HIDDEN;
        double inner=width-g.gap*(n-1), free=inner;
        for (int i=0;i<n;i++) {
            if (grow[i]>0 || floor[i]>0) continue;
            Column col = children.get(i).basis;
            if (col!=null) widths[i]=col.unit==Column.Unit.PERCENT ? inner*col.value/100 : col.value;
            free-=widths[i];
        }
        if (preferred>0) {
            double budget = Math.min(preferred,free-reserved);
            if (budget<minimum-.001) throw new IllegalArgumentException(g.label()+" cannot fit text minima");
            double fraction = preferred>minimum ? (budget-minimum)/(preferred-minimum) : 0;
            for (int i=0;i<n;i++) if (floor[i]>0)
                widths[i]=floor[i]+(widths[i]-floor[i])*fraction;
            free -= budget;
        }
        if (free<reserved-.001)
            throw new IllegalArgumentException(g.label()+" cannot fit column widths and gaps in "+width+" pt");
        double offset=0, gap=g.gap;
        if (total>0) free=distribute(widths,grow,lower,upper,free,total);
        if (free>0) switch(g.justify) {
            case CENTER: offset=free/2; break;
            case END: offset=free; break;
            case SPACE_BETWEEN: if (n>1) gap+=free/(n-1); break;
            case SPACE_AROUND: gap+=free/n; offset=free/(2*n); break;
            default: break;
        }
        Box[] boxes = new Box[n];
        double[] left = new double[n];
        for (int i=0;i<n;i++) {
            left[i]=offset;
            offset+=widths[i]+gap;
            boxes[i]=children.get(i).measure(pdf,s,widths[i]);
        }
        return align(boxes,left,g.alignment);
    }

    static Box align(Box[] boxes,double[] left,AlignItems alignment) {
        int n=boxes.length;
        double max=0;
        for (Box box:boxes) max=Math.max(max,box.h);
        double ascent=0,descent=0;
        if (alignment==AlignItems.BASELINE) for (Box box: boxes) {
            if (!Double.isFinite(box.baseline)) continue;
            ascent=Math.max(ascent,box.baseline);
            descent=Math.max(descent,box.h-box.baseline);
        }
        double baseline=ascent, height=Math.max(max,ascent+descent);
        if (alignment==AlignItems.STRETCH)
            for (int i=0;i<n;i++) boxes[i]=boxes[i].stretch(height);
        return new Box(height,ascent>0 ? ascent : Double.NaN,(c,x,y)->{
            for (int i=0;i<n;i++) {
                double delta=height-boxes[i].h;
                double top=alignment==AlignItems.CENTER ? delta/2 : alignment==AlignItems.END ? delta : 0;
                if (alignment==AlignItems.BASELINE && Double.isFinite(boxes[i].baseline))
                    top=baseline-boxes[i].baseline;
                boxes[i].draw(c,x+left[i],y+top);
            }
        });
    }

    // Freeze only the violating side that prevents the weighted sum from fitting.
    private static double distribute(double[] widths,double[] weights,double[] min,double[] max,
                                     double room,double total) {
        while (total>0) {
            double used=0, unit=room/total;
            for (int i=0;i<weights.length;i++) if (weights[i]>0) {
                widths[i]=Math.min(max[i],Math.max(min[i],unit*weights[i]));
                used+=widths[i];
            }
            if (Math.abs(used-room)<1e-7) return 0;
            boolean changed=false;
            for (int i=0;i<weights.length;i++) if (weights[i]>0) {
                double target=unit*weights[i];
                if (used>room ? target<min[i] : target>max[i]) {
                    room-=widths[i];
                    total-=weights[i];
                    weights[i]=0;
                    changed=true;
                }
            }
            if (!changed) return Math.max(0,room-used);
        }
        return Math.max(0,room);
    }
}
