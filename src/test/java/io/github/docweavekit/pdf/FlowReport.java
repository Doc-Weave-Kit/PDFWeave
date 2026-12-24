package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PdfStyle.style;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;

/** Run from the repository root. The second page repeats the table header. */
public final class FlowReport {
    private static final PdfStyle TITLE = style().bold().fontSize(18).color("#173953");
    private static final PdfStyle HEADER = style().bold().background("#173953").color("white");

    private static final class Region {
        final String name;
        final double sales;
        Region(String name, double sales) { this.name = name; this.sales = sales; }
        String name() { return name; }
        double sales() { return sales; }
    }

    public static void main(String[] args) throws Exception {
        Path file = Paths.get("target/examples/flow.pdf");
        Files.createDirectories(file.getParent());
        PdfWeave.write(file, pdf -> {
            pdf.attach("notes.txt", out -> out.write(
                    "Sales are in euros. Figures are illustrative.".getBytes(StandardCharsets.UTF_8)));
            Table sales = table(column("Region", Region::name).auto(),
                    column("Sales (EUR)", Region::sales).width(110).right().format("#,##0.00"))
                    .rows(Arrays.asList(new Region("London",18540), new Region("Paris",16210),
                            new Region("Madrid",11680), new Region("Berlin",18460),
                            new Region("Milan",12120), new Region("Lisbon",10240),
                            new Region("Dublin",11640), new Region("Warsaw",14000)))
                    .id("sales").headerStyle(HEADER).bodyStyle(style().size(10))
                    .alternateBackground("#EFF5F8");

            pdf.page(Page.fixed(360,320).margin(24).gap(6)
                    .footer(n -> text("Sales review   /   " + n).right().style(style().size(9)))
                    .add(flow(10,
                            text("Quarterly review").style(TITLE).keepWithNext(),
                            rich().paragraph(style().justify()).add("London and Berlin led sales this quarter. ")
                                    .bold("Both regions").add(" recorded more than 18,000 euros in sales. ")
                                    .attachment("See the reporting notes.", "notes.txt")
                                    .paragraph("Finance team",style().right().italic())
                                    .gap(3).orphans(2).widows(2),
                            sales).padding(4)));
        });
    }
}
