package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import io.github.docweavekit.pdf.Styles.Style;
import java.util.*;

public final class TableOfContents extends Block<TableOfContents> {
    private final Heading[] plan;
    private int depth=32;
    TableOfContents(Heading[] plan) {
        super("toc");
        this.plan=plan.clone();
    }
    public TableOfContents depth(int level) { positive(level); depth=level; return this; }
    private Sequence entries(PdfWeave pdf) {
        List<Heading> source=plan.length==0 ? pdf.navigation.entries : Arrays.asList(plan);
        return each(source,h->when(h.level<=depth,()->row(8,
                rich().jump(h.title,h.key).flex(1).paddingLeft(12*(h.level-1)),
                pageRef(h.key).basis(fixed(54)))));
    }
    @Override void flow(Flow f) {
        Flow child=new Flow(f,f.current,4,keep,PageDecoration.CLONE);
        child.render(entries(f.pdf).items);
        child.finish();
    }
    @Override Box content(PdfWeave pdf,Style style,double width) {
        return entries(pdf).content(pdf,style,width);
    }
}
