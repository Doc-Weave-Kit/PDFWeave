package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PageStyle.pageStyle;
import static io.github.docweavekit.pdf.PdfStyle.style;

import java.nio.file.*;

/** Standalone example. No external artwork or fonts required. */
public final class PageControlReport {
    private static final PdfStyle INK = style().color("#11384B").bold();
    private static final PdfStyle LABEL = INK.derive(style().size(10));
    private static final String LANDSCAPE =
            "<svg width='480' height='240' xmlns='http://www.w3.org/2000/svg'>"
            + "<rect width='480' height='240' fill='#C5E6EB'/>"
            + "<circle cx='336' cy='78' r='41' fill='#F4A65B'/>"
            + "<path fill='#549C9A' d='M0 190 L110 66 L220 180 L272 130 L480 210 V240 H0 Z'/>"
            + "<path fill='#11384B' d='M0 160 L124 205 L280 163 L412 99 L480 130 V240 H0 Z'/></svg>";

    public static void main(String[] args) throws Exception {
        Path file = Paths.get("target/examples/page-control.pdf");
        Files.createDirectories(file.getParent());
        PdfWeave.write(file, pdf -> {
            pdf.pageStyle(pageStyle().margin(24,30).gap(10).headerGap(18).footerGap(12)
                    .header(n -> text("FIELD NOTES    /    2026").style(LABEL).paddingBottom(4))
                    .footer(n -> text("Landscape studies    /    " + n).style(LABEL).right())
                    .onPage(3, p -> p.noHeader().marginTop(34).bodyPadding(0,15)));

            pdf.page(Page.fixed(420,340).fullBleed()
                    .cover(svg(LANDSCAPE).position(.7,.5),Fit.COVER)
                    .at(30,32,280,text("Field notes").style(INK,style().size(30))));
            pdf.page(Page.fixed(420,340)
                    .lastPage(p -> p.footer(n -> text("End of collection").style(LABEL).right()))
                    .add(text("Same image, different frames").style(INK,style().size(18)),
                            columns(12,sample("Fit width",Fit.FIT_WIDTH),sample("Fit height",Fit.FIT_HEIGHT)),
                            pageBreak(),
                            text("Full composition").style(INK,style().size(18)),
                            svg(LANDSCAPE).size(330,190).contain().style(style().background("#EDF4F6"))));
        });
    }

    private static Component sample(String label, Fit fit) {
        return stack(6,svg(LANDSCAPE).size(174,135).fit(fit).style(style().background("#EDF4F6")),
                text(label).style(LABEL));
    }
}
