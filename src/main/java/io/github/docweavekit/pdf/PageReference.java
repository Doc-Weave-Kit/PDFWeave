package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PdfOutput.*;
import io.github.docweavekit.pdf.Styles.Style;

/** Fixed geometry, right-aligned Courier numerals in a late-bound Form. */
public final class PageReference extends Block<PageReference> {
    private final String key;
    private int digits=6;
    PageReference(String key) {
        super("page-reference");
        if (key!=null && (key.isEmpty() || key.startsWith("@"))) throw new IllegalArgumentException("Invalid anchor");
        this.key=key;
    }
    public PageReference digits(int count) {
        if (count<1 || count>10) throw new IllegalArgumentException("Expected 1..10 digits");
        digits=count;
        return this;
    }
    @Override Box content(PdfWeave pdf,Style s,double width) {
        int slots=digits;
        double advance=s.size*.6*slots,height=s.size*s.leading;
        if (width+.001<advance) throw new IllegalArgumentException("Page reference needs "+advance+" pt");
        double base=height/2+s.size*.34;
        return new Box(height,base,(c,x,y)->{
            int id=pdf.navigation.reference(key,slots);
            c.images.add(id);
            double left=x+width-advance;
            if (key!=null) c.link("goto:"+key,left,y,advance,height);
            c.ops.append("q "+Canvas.rgb(s.color)+" rg "+n(s.size)+" 0 0 "+n(s.size)+" "+
                    n(left)+" "+n(c.height-y-base)+" cm /I"+id+" Do Q\n");
        });
    }
}
