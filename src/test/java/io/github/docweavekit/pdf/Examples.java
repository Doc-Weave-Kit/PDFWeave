package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Blocks.Side.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class Examples {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createDirectories(Paths.get("target/examples"));
        AnnualReport.main(args);
        SvgComparison.main(args);
        LayoutExamples.main(args);
        try (OutputStream stream = Files.newOutputStream(dir.resolve("ledger.pdf"))) {
            ledger(stream, 68);
        }
        tree(dir.resolve("branches.pdf"));
        attachments(dir);
    }

    // Pass response.getOutputStream() directly. The container owns the stream.
    public static void ledger(OutputStream stream, int count) throws IOException {
        try (PdfWeave pdf = PdfWeave.open(stream)) {
            pdf.scss(Paths.get("examples/report.scss"));
            Table rows =
                    table(1, 3, 2, 1)
                            .header(
                                    cell("Ref").rowspan(2),
                                    cell("Shipment").colspan(2),
                                    cell("Qty").rowspan(2))
                            .header("Destination", "Status")
                            .repeatHeader(true);
            rows.rows(
                    () ->
                            new Iterator<Cell[]>() {
                                int n;

                                public boolean hasNext() {
                                    return n < count;
                                }

                                public Cell[] next() {
                                    if (!hasNext()) throw new NoSuchElementException();
                                    n++;
                                    return new Cell[] {
                                        cell("T-" + (1000 + n)),
                                        cell(n % 2 == 0 ? "Oslo" : "Krakow"),
                                        cell(n % 5 == 0 ? "Review" : "Released")
                                                .background(n % 5 == 0 ? "#ffead7" : "#eaf6f2"),
                                        cell("" + (10 + n)).css("num")
                                    };
                                }
                            });
            pdf.page(
                    Page.a4()
                            .header(n -> text("DISPATCH     /     WEEK 12").css("top"))
                            .footer(n -> text("Dispatch ledger     /     " + n).css("foot"))
                            .add(rows));
        }
    }

    static void tree(Path file) throws Exception {
        try (PdfWeave pdf = PdfWeave.open(file)) {
            pdf.scss(Paths.get("examples/report.scss"));
            Cell empty = cell(""), stem = cell("").border(false).border(true, RIGHT);
            Table tree =
                    table(1, 1, 1, 1, 1, 1, 1, 1)
                            .css("tree")
                            .row(
                                    cell("").colspan(3),
                                    cell("Release").css("node").colspan(2),
                                    cell("").colspan(3))
                            .row(empty, empty, empty, stem, empty, empty, empty, empty)
                            .row(
                                    empty,
                                    cell("").border(true, TOP, LEFT),
                                    cell("").border(true, TOP),
                                    cell("").border(true, TOP),
                                    cell("").border(true, TOP),
                                    cell("").border(true, TOP),
                                    cell("").border(true, TOP, RIGHT),
                                    empty)
                            .row(
                                    cell("Canary").css("node").colspan(2),
                                    cell("").colspan(4),
                                    cell("Stable").css("node").colspan(2));
            pdf.page(
                    Page.auto(530)
                            .gap(16)
                            .add(
                                    text("Release paths").css("title"),
                                    tree,
                                    columns(
                                            16,
                                            text(
                                                    "The first cohort receives the update and"
                                                            + " reports delivery metrics."),
                                            text(
                                                    "The remaining users receive the update after"
                                                            + " the checks pass.")),
                                    svg(Paths.get("examples/badge.svg")).width(180).css("center")));
        }
    }

    static void attachments(Path dir) throws Exception {
        ByteArrayOutputStream zip = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(zip)) {
            ZipEntry entry = new ZipEntry("data.csv");
            entry.setTime(0);
            z.putNextEntry(entry);
            z.write("cohort,requests\nA,25\nB,75\n".getBytes("UTF-8"));
            z.closeEntry();
        }
        try (PdfWeave pdf = PdfWeave.open(dir.resolve("attachments.pdf"))) {
            pdf.scss(Paths.get("examples/report.scss"))
                    .attach(dir.resolve("branches.pdf"))
                    .attach("data.zip", zip.toByteArray())
                    .attach("cohorts.xlsx", WorkbookFixture.bytes());
            pdf.page(
                    Page.auto(490)
                            .gap(16)
                            .add(
                                    text("Release package").css("title"),
                                    rich().bold("Read   ")
                                            .attachment("Release paths (PDF)", "branches.pdf"),
                                    rich().bold("Table   ")
                                            .attachment(
                                                    "Requests by cohort (Excel)", "cohorts.xlsx"),
                                    rich().bold("Data   ")
                                            .attachment("Cohort data (ZIP)", "data.zip"),
                                    rich().add(
                                                    "If your viewer does not support these actions,"
                                                        + " open the attachments panel in a desktop"
                                                        + " PDF reader. See the ")
                                            .link(
                                                    "project repository",
                                                    "https://github.com/Doc-Weave-Kit/PDFWeave")
                                            .add(".")));
        }
    }
}
