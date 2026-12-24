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
        double total = 0, preferred=0, minimum=0, flexibleUnit=0;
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
                double pad=local.pad[1]+local.pad[3];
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
                widths[k] = image.naturalWidth(0);
            } else if (natural && block instanceof CanvasBlock && ((CanvasBlock)block).requestedWidth>0) {
                widths[k]=((CanvasBlock)block).requestedWidth;
            } else if (block.basis==null || block.basis.unit==Column.Unit.AUTO) {
                grow[k] = block.flex>0 ? block.flex : positive(g.weights[i]);
                total += grow[k];
                if (row) {
                    Style local=block.style(pdf,s);
                    double min=Math.max(local.minWidth,local.pad[1]+local.pad[3]+.001);
                    if (block instanceof Text)
                        min=Math.max(min,((Text)block).intrinsic(pdf,local)[0]+local.pad[1]+local.pad[3]);
                    flexibleUnit=Math.max(flexibleUnit,min/grow[k]);
                }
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
            double budget = Math.min(preferred,free-total*flexibleUnit);
            if (budget<minimum-.001) throw new IllegalArgumentException(g.label()+" cannot fit text minima");
            double fraction = preferred>minimum ? (budget-minimum)/(preferred-minimum) : 0;
            for (int i=0;i<n;i++) if (floor[i]>0)
                widths[i]=floor[i]+(widths[i]-floor[i])*fraction;
            free -= budget;
        }
        if (free<-.001 || (total>0 && free<=0))
            throw new IllegalArgumentException(g.label()+" cannot fit column widths and gaps in "+width+" pt");
        double offset=0, gap=g.gap;
        if (total==0) switch(g.justify) {
            case CENTER: offset=free/2; break;
            case END: offset=free; break;
            case SPACE_BETWEEN: if (n>1) gap+=free/(n-1); break;
            case SPACE_AROUND: gap+=free/n; offset=free/(2*n); break;
            default: break;
        }
        Box[] boxes = new Box[n];
        double[] left = new double[n];
        double max=0;
        for (int i=0;i<n;i++) {
            if (grow[i]>0) widths[i]=free*grow[i]/total;
            left[i]=offset;
            offset+=widths[i]+gap;
            boxes[i]=children.get(i).measure(pdf,s,widths[i]);
            max=Math.max(max,boxes[i].h);
        }
        double height=max;
        AlignItems alignment=g.alignment;
        return new Box(height,(c,x,y)->{
            for (int i=0;i<n;i++) {
                double delta=height-boxes[i].h;
                double top=alignment==AlignItems.CENTER ? delta/2 : alignment==AlignItems.END ? delta : 0;
                boxes[i].draw(c,x+left[i],y+top);
            }
        });
    }
}
