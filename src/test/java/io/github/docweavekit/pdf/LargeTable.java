package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import java.nio.file.*;
import java.util.*;

/** Small-heap smoke test. From the repository root, run with -Xmx64m after test-compile. */
public final class LargeTable {
    public static void main(String[] args) throws Exception {
        int count = args.length == 0 ? 100000 : Integer.parseInt(args[0]);
        try (PdfWeave pdf = PdfWeave.open(Paths.get("target/large.pdf"))) {
            pdf.scss(Paths.get("examples/report.scss"));
            Table t =
                    table(1, 1, 1)
                            .header("Row", "Region", "Amount")
                            .rows(
                                    () ->
                                            new Iterator<Cell[]>() {
                                                int n;

                                                public boolean hasNext() {
                                                    return n < count;
                                                }

                                                public Cell[] next() {
                                                    if (!hasNext())
                                                        throw new NoSuchElementException();
                                                    return cells("" + (++n), "West", "125.03");
                                                }
                                            });
            pdf.page(Page.a4().add(t));
            System.out.println(count + " rows, " + pdf.pageCount() + " pages");
        }
    }
}
