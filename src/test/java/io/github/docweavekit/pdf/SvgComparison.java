package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import java.io.IOException;
import java.nio.file.*;

/** Enlarge both pages to compare the same source at different zoom levels. */
public final class SvgComparison {
    public static void main(String[] args) throws IOException {
        Path file = Paths.get("examples/harbor.svg");
        Path dir = Files.createDirectories(Paths.get("target/examples"));
        try (PdfWeave pdf = PdfWeave.open(dir.resolve("svg-modes.pdf"))) {
            pdf.scss(Paths.get("examples/report.scss"));
            pdf.page(
                    sample(
                            "Vector",
                            "PDF paths, smooth gradients and transparency groups",
                            svg(file),
                            svg(Paths.get("examples/badge.svg"))));
            pdf.page(
                    sample(
                            "Raster",
                            "One pixel per SVG unit, with transparency",
                            svg(file).rasterize(1),
                            svg(Paths.get("examples/badge.svg"), 1)));
        }
    }

    static Page sample(String title, String caption, Picture main, Picture badge) {
        return Page.auto(564)
                .gap(12)
                .add(
                        text("PDFWEAVE     /     SVG RENDERING").css("label"),
                        text(title).css("title"),
                        text(caption),
                        main,
                        columns(
                                new double[] {1, 1},
                                16,
                                badge,
                                stack(
                                        5,
                                        text("Check at 800% zoom").css("label"),
                                        text(
                                                "Compare the dashed line, lettering and the shadow"
                                                        + " under the three check marks."))));
    }
}
