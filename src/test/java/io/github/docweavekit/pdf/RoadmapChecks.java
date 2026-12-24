package io.github.docweavekit.pdf;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Checks.*;
import static io.github.docweavekit.pdf.PaginationChecks.pages;

final class RoadmapChecks {
    static Page page(int h,Component... nodes) { return Page.fixed(220,h).margin(0).gap(0).add(nodes); }
    static void run() throws Exception {
        List<String> result=pages(page(45,space(23),flow(text("alpha"),text("beta")).avoidBreak()));
        check(result.size()==2 && result.get(1).contains(encoded("alpha")),"move flow prefix");
        check(pages(page(30,text("A\nB\nC").avoidBreak())).size()==2,"soft split");
        check(pages(page(30,space(30).keepTogether())).size()==1,"exact fit");
        try { pages(page(30,flow(space(31).id("oversize")).id("outer"))); throw new AssertionError(); }
        catch (IllegalArgumentException e) { check(e.getMessage().contains("outer") &&
                e.getMessage().contains("oversize"),"ancestor and child"); }
        Path trace=Paths.get("target/short.json");
        try (PdfWeave pdf=PdfWeave.open(new ByteArrayOutputStream())) {
            pdf.debugLayout(trace,2).page(page(30,text("A"),text("B"),text("C")));
        }
        check(new String(Files.readAllBytes(trace),"UTF-8").endsWith("\"truncated\":true}"),"bounded trace");
        // next
    }
}
