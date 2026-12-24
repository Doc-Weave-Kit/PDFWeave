package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PageStyle.pageStyle;
import static io.github.docweavekit.pdf.PdfStyle.style;

import java.nio.file.*;
import java.util.*;

/** Standalone, illustrative figures. Run from the project root. */
public final class LayoutGuideReport {
    private static final PdfStyle INK=style().color("#123448");
    private static final PdfStyle TITLE=INK.bold().size(22);
    private static final PdfStyle LABEL=INK.size(10).bold();
    private static final PdfStyle MUTED=style().color("#496272").size(10);
    private static final PdfStyle TEAL=style().color("#007665").bold();
    private static final String ART="<svg width='160' height='80' xmlns='http://www.w3.org/2000/svg'>"
            +"<rect width='160' height='80' fill='#9AD7DA'/>"
            +"<circle cx='118' cy='28' r='18' fill='#F7A83D'/>"
            +"<path fill='#12817F' d='M0 72 L46 22 L100 69 L144 43 L160 54 V80 H0 Z'/>"
            +"<path fill='#123448' d='M0 56 L52 72 L103 46 L160 62 V80 H0 Z'/></svg>";

    private static Component card(String label,String value) {
        return stack(4,text(label).style(LABEL),text(value).style(TEAL.size(20)))
                .padding(11).style(style().background("#E7F5F1"));
    }

    private static Component chip(String name) {
        return text(name).style(LABEL.background("#F1F4F5")).padding(5,9);
    }

    private static Page overview() {
        return Page.fixed(420,496)
                .at(Area.BODY,Position.BOTTOM_RIGHT,text("01   /   FIELD REPORT").style(MUTED))
                .add(text("Service review").style(TITLE),
                     grid(3,card("Requests","1,500"),card("Closed","1,320"),card("Open","180"))
                             .gap(8).alignItems(AlignItems.STRETCH),
                     overlay(svg(ART).size(372,102).cover().position(.5,.3),
                             bottomRight(text("WESTERN REGION").style(LABEL.color("white").background("#123448")).padding(3,5)).offset(-10,-9)),
                     wrap(chip("Intake"),chip("Quality review"),chip("Operations"),
                             chip("Customer support"),chip("Fulfilment"),chip("Follow-up")).gap(6),
                     responsive(ctx -> ctx.width()>330
                             ? row(text("Closure rate").style(LABEL),spacer(),text("88%").style(TEAL.size(16)))
                                 .alignItems(AlignItems.BASELINE)
                             : stack(4,text("Closure rate"),text("88%"))),
                     spacer(),text("Illustrative data").style(MUTED));
    }

    private static Component photo(PdfWeave pdf,String label,Fit fit,double anchor) throws Exception {
        Picture picture=pdf.picture("landscape",()->svg(ART));
        return stack(4,picture.size(180,136).fit(fit).position(anchor,.5)
                .style(style().background("#EBEFF1")),text(label).style(LABEL));
    }

    private static Page pictures(PdfWeave pdf) throws Exception {
        return Page.fixed(420,822).add(text("One source, eight frames").style(TITLE),
                grid(2,photo(pdf,"Contain",Fit.CONTAIN,.5),photo(pdf,"Cover",Fit.COVER,.5),
                        photo(pdf,"Fit width",Fit.FIT_WIDTH,.5),photo(pdf,"Fit height",Fit.FIT_HEIGHT,.5),
                        photo(pdf,"Original size",Fit.NONE,.5),photo(pdf,"Shrink only",Fit.SCALE_DOWN,.5),
                        photo(pdf,"Stretch",Fit.FILL,.5),photo(pdf,"Keep the right edge",Fit.COVER,1))
                        .columnGap(12).rowGap(10),
                text("Pale gray marks the unused area inside each frame.").style(MUTED));
    }

    private static Page details() {
        List<Integer> records=new ArrayList<>();
        for (int i=1;i<=15;i++) records.add(i);
        Table t=table(column("Team",(Integer i)->"Service team "+i).auto(),
                    column("Closed",(Integer i)->80+i).width("22%").right().format("#,##0"),
                    column("Open",(Integer i)->20-i).width(65).right()
                            .styleIf(v->v>=15,style().color("#B8481F").bold()),
                    column("Rate",(Integer i)->(80+i)/100d).width(63).right().format("0%"))
                .rows(records).headerStyle(LABEL.background("#123448").color("white"))
                .alternateBackground("#EBF4F5").cellPadding(6,8).columnStyle(style().right(),1,2,3)
                .footer("Total","1,320","180","88%").empty(text("No records").center())
                .minRowsOnFirstPage(3).minRowsOnLastPage(3).keepFooterWithRows(2).id("teams");
        return Page.fixed(420,388).evenPages(p->p.bodyPadding(0,10))
                .add(ensureSpace(120),text("Requests by team").style(TITLE).keepWithNext(),t);
    }

    public static void main(String[] args) throws Exception {
        Path path=Paths.get("target/examples/layout-guide.pdf");
        Files.createDirectories(path.getParent());
        try (PdfWeave pdf=PdfWeave.open(path)) {
            pdf.pageStyle(pageStyle().margin(24).gap(12).headerGap(14).footerGap(12)
                    .header(n->text("OPERATIONS    /    QUARTERLY REVIEW").style(TEAL.size(9)))
                    .footer(n->text("Service review     /     "+n).right().style(MUTED)));
            pdf.page(overview()).page(pictures(pdf)).page(details());
        }
    }
}
