package io.github.docweavekit.pdf;

import java.util.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Checks.*;
import static io.github.docweavekit.pdf.PaginationChecks.pages;

final class ControlChecks {
    static Page page() { return Page.fixed(300,100).margin(0).gap(0); }
    static void run() throws Exception {
        SymbolReport.main(new String[0]);
        LayoutGuideReport.main(new String[0]);
        check(load("layout-guide.pdf").contains("/Count 4 "), "layout guide");
        String symbols=load("symbols.pdf");
        for (int i=1;i<=3;i++) check(symbols.contains("/BaseFont /PdfWeaveSymbols"+i),"symbol family "+i);
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        try (PdfWeave pdf=PdfWeave.open(bytes)) {
            pdf.page(page().add(Wingdings.rightArrow(),when(false,()->Wingdings.symbol(2,80))));
            Wingdings.symbol(3,91).measure(pdf,new Styles.Style(),200);
        }
        symbols=validate(bytes.toByteArray());
        check(symbols.contains("/PdfWeaveSymbols1") && !symbols.contains("/PdfWeaveSymbols2")
                && !symbols.contains("/PdfWeaveSymbols3"),"embed only painted fonts");
        reject(()->Wingdings.symbol(4,33));
        reject(()->Wingdings.symbol(1,0));
        try (PdfWeave pdf=PdfWeave.open(new java.io.ByteArrayOutputStream())) {
            Styles.Style root=new Styles.Style();
            reject(()->space(50).maxHeight(20).measure(pdf,root,100));
            reject(()->space(50).maxHeight(20).shrinkToFit(.8).measure(pdf,root,100));
            reject(()->space(50).overflow(Overflow.ELLIPSIS));
            pdf.page(page().add(space(50).maxHeight(20).shrinkToFit(.4)));
        }
        String dots=pages(page().add(text("one\ntwo\nthree").maxHeight(21)
                .overflow(Overflow.ELLIPSIS))).get(0);
        check(dots.contains(encoded("one")+"85") && !dots.contains(encoded("two")),"height ellipsis");
        List<Double> metrics=new ArrayList<>();
        check(pages(page().add(canvas(35,d->metrics.add(d.width)).marginTop(80).marginX(15),
                canvas(35,d->metrics.add(d.width)).margin("10pt","5pt"))).size()==1 &&
                metrics.equals(Arrays.asList(270d,290d)),"margin and top trim "+metrics);
        String anchored=pages(page().add(space(10),spacer(),space(20)
                .style(PdfStyle.style().background("red")))).get(0);
        check(anchored.contains("0 0 300 20 re"),"bottom spacer "+anchored);
        metrics.clear();
        pages(page().add(row(text("A").width(60),spacer(),canvas(10,d->metrics.add(d.width)).flex(1))));
        check(metrics.equals(Collections.singletonList(120d)),"elastic row slot");
        check(pages(page().add(flow(0,space(65),space(55),space(25))
                .padding(10).pageDecoration(PageDecoration.CONTINUOUS)
                .style(PdfStyle.style().set("border","1 solid red")))).size()==2,"continued padding");
        List<Double> tracks=new ArrayList<>();
        Component card=()->canvas(36,d->tracks.add(d.width));
        pages(page().add(grid(3,canvas(36,d->tracks.add(d.width)).colSpan(2),card,
                when(false,()->space(20)),card,card,card,card).columnGap(6).rowGap(8)));
        check(tracks.equals(Arrays.asList(198d,96d,96d,96d,96d,96d)),"grid spans "+tracks);
        check(pages(page().add(wrap(canvas(130,42,d->{}),canvas(130,42,d->{}),
                canvas(130,42,d->{}),canvas(130,42,d->{}),canvas(130,42,d->{})).gap(5)))
                .size()==2,"wrap row pagination");
        check(pages(page().add(wrap(text("one"),text("two"),text("three")).gap(10)))
                .size()==1,"natural wrap");
        reject(()->grid(0,card));
        reject(()->text("x").colSpan(0));
        List<String> lead=pages(page().add(space(65),table(1).cellPadding(0)
                .minRowsOnFirstPage(3).row("A").row("B").row("C").row("D")));
        check(lead.size()==2 && !lead.get(0).contains(encoded("A")),"move short first part");
        List<String> tail=pages(page().add(table(1).cellPadding(0).minRowsOnLastPage(3)
                .row("A").row("B").row("C").row("D").row("E").row("F").row("G")));
        check(tail.size()==2 && tail.get(1).contains(encoded("E")),"rebalance final rows");
        List<String> totals=pages(page().add(table(1).cellPadding(0).keepFooterWithRows(2)
                .row("A").row("B").row("C").row("D").row("E").row("F").footer("TOTAL")));
        check(totals.size()==2 && totals.get(1).contains(encoded("E"))
                && totals.get(1).contains(encoded("TOTAL")),"footer with data");
        reject(()->table(1).minRowsOnFirstPage(-1));
        String anchor=pages(page().bodyPadding(10).at(Area.BODY,Position.BOTTOM_RIGHT,
                space(12).basis(fixed(50)).style(PdfStyle.style().background("red"))).offset(-3,-4)).get(0);
        check(anchor.contains("237 14 50 12 re"),"anchored overlay "+anchor);
        String layered=pages(page().add(overlay(space(80),
                center(space(20).style(PdfStyle.style().background("red"))).width(40),
                bottomRight(space(10).style(PdfStyle.style().background("blue"))).width(20)))).get(0);
        check(layered.contains("130 50 40 20 re") && layered.contains("280 20 20 10 re"),"local layers");
        List<String> variants=pages(page().evenPages(p->p.margin(0,60)).add(space(90),
                responsive(c->c.width()>200 ? text("wide") : text("narrow"))));
        check(variants.size()==2 && variants.get(1).contains(encoded("narrow")),"responsive move");
        List<Double> widths=new ArrayList<>();
        pages(page().add(row(canvas(10,d->widths.add(d.width)).minWidth(180).flex(1),
                canvas(10,d->widths.add(d.width)).flex(1)),
                columns(0,canvas(10,d->widths.add(d.width)).maxWidth(80),
                canvas(10,d->widths.add(d.width)))));
        check(widths.equals(Arrays.asList(180d,120d,80d,220d)),"bounded flex "+widths);
        List<String> calls = new ArrayList<>();
        pages(page().header(n->{calls.add("h"+n);return space(4);})
                .footer(n->canvas(10,d->calls.add("normal")))
                .lastPage(s->s.footer(n->canvas(10,d->calls.add("last"))))
                .add(text("A"),pageBreak(),when(false,()->text("hidden"))));
        check(calls.equals(Arrays.asList("h1","last")),"conditional break "+calls);
        check(pages(page().add(space(80),ensureSpace("30pt"),space(5))).size()==2,"space before section");
        check(pages(page().add(row(text("a"),text("b").style(PdfStyle.style().size(22)))
                .alignItems(AlignItems.BASELINE),row(space(10),space(25)).alignItems(AlignItems.STRETCH)))
                .size()==1,"alignment");
    }
}
