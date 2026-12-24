package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PdfStyle.style;
import java.nio.file.*;

/** Compare computed pagination and wrapping with explicitly laid out equivalents. */
public final class VisualCases {
    public static void main(String[] args) throws Exception {
        for (boolean reference:new boolean[]{false,true}) {
            Path dest=ReportOptions.DIR.resolve(reference ? "expected.pdf" : "computed.pdf");
            PdfWeave.write(dest,pdf->{
                Component skip=when(false,()->text("unused"));
                pdf.page(Page.auto(140).margin(10).add(
                        reference ? stack(10,text("A"),text("B")) : stack(10,text("A"),skip,text("B")),
                        reference ? list(text("A"),text("B")).numbered() : list(text("A"),skip,text("B")).numbered(),
                        reference ? flow(8,text("A"),text("B")).style(style().color("red"))
                                : fragment(text("A"),text("B")).style(style().color("red"))));
                pdf.page(Page.auto(100).margin(10).add(reference
                        ? text("Status \nDepartment") : rich().add("Status Depart").add("ment")));
                String ttc=System.getenv("PDFWEAVE_TTC");
                if (ttc!=null) {
                    pdf.font("Han",Paths.get(ttc),Integer.parseInt(System.getenv().getOrDefault("PDFWEAVE_FACE","0")));
                    pdf.page(Page.auto(65).margin(10).add(text(reference
                            ? "销售增\n长，利润\n上升。" : "销售增长，利润上升。").style(style().font("Han"))));
                }
                Page fixed=Page.fixed(160,70).margin(5).gap(0);
                if (reference) fixed.add(text("a\nb\nc"),pageBreak(),text("d\ne"));
                else fixed.add(text("a\nb\nc\nd").keepWithNext(),text("e"));
                pdf.page(fixed);
            });
        }
    }
}
