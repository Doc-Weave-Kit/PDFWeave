package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PdfStyle.style;
import java.nio.file.*;
import java.util.*;

/** Run from the repository root. All monetary values are illustrative. */
public final class ReportOptions {
    static final Path DIR=Paths.get("target/examples");

    static Page report() {
        Table ledger=table(
                column("Region", (String name)->name).auto().render(v->text(v).underline()),
                column("Change", (String name)->name.equals("Paris") ? -42 : 150)
                    .width(90).right().format("#,##0").styleIf(v->v<0,style().color("#B42318")))
                .rows(Arrays.asList("Paris","London"))
                .headerStyle(style().background("#172D45").color("white"))
                .columnStyle(style().right(),1)
                .alternateBackground("#EDF3F7")
                .footer(cell("Total").style(style().bold()),cell("108").style(style().bold()))
                .empty(text("No records").center()).id("ledger");
        return Page.fixed(360,340).margin(24).gap(12).add(
                row(text("Regional sales").style(style().size(18).bold()).flex(1),
                        text("Q4").right().width("25%")).gap(10).alignItems(AlignItems.CENTER),
                rich().paragraph(style().justify()).add("Net growth reached 108 units. ")
                        .link("Read the regional notes","https://example.org/notes")
                        .add(" for details.").paragraph("Figures are preliminary.",style().italic())
                        .paragraphGap(4).firstLineIndent(6).lineHeight(1.35).justifyLimit(3),
                ledger,
                text("Amounts reflect regional sales adjustments, with returns and other changes recorded separately.")
                        .maxLines(1).ellipsis().style(style().size(10).color("#526176")));
    }

    public static void main(String[] args) throws Exception {
        Files.createDirectories(DIR);
        PdfWeave.write(DIR.resolve("options.pdf"),pdf->pdf.debugLayout(DIR.resolve("layout.json")).page(report()));
        PdfWeave.write(DIR.resolve("options-debug.pdf"),pdf->pdf.debug(PdfWeave.Debug.BOUNDS,
                PdfWeave.Debug.CELLS,PdfWeave.Debug.BASELINE,PdfWeave.Debug.IDS).page(report()));
    }
}
