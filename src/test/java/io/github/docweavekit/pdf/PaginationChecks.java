package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Checks.*;
import static io.github.docweavekit.pdf.PdfStyle.style;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.regex.*;
import java.util.zip.InflaterInputStream;

final class PaginationChecks {
    private static List<String> pages(Page page) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (PdfWeave pdf = PdfWeave.open(bytes)) { pdf.page(page); }
        String doc = validate(bytes.toByteArray());
        Matcher m = Pattern.compile("/Kids \\[([^\\]]+)\\]").matcher(doc);
        check(m.find(), "pages");
        List<String> result = new ArrayList<>();
        for (String id : m.group(1).trim().split(" 0 R ?")) result.add(content(doc,id));
        return result;
    }

    private static Page fixedPage(double h) { return Page.fixed(200,h).margin(0).gap(0); }

    static void run() throws Exception {
        PdfStyle base = style().fontSize(18).set("border","1 solid red");
        PdfStyle overlay = style().bold().set("border-left-width","3");
        Component group = fragment(text("Same")).padding(12).style(base,overlay).style(style().color("blue"));
        String direct = pages(Page.auto(200).add(group)).get(0);
        check(direct.equals(pages(Page.auto(200).add(stack(0,group))).get(0))
                && direct.contains("18 Tf"), "styled fragment at root and in stack");
        Styles.Style a = new Styles.Style(), b = new Styles.Style();
        base.derive(overlay).apply(a);
        base.apply(b);
        check(a.edge[3].width == 3 && b.edge[3].width == 1 && !b.bold, "compiled stroke ownership");
        check(pages(fixedPage(50).add(pageBreak(),text("A"),pageBreak(),pageBreak(),
                text("B"),pageBreak())).size()==2, "breaks coalesce");
        List<String> kept = pages(fixedPage(50).add(space(28),text("Title").keepWithNext(),
                text("Next").keepWithNext(),text("Body")));
        check(kept.size()==2 && !kept.get(0).contains(encoded("Title"))
                && kept.get(1).contains(encoded("Title")), "move title chain");
        kept = pages(fixedPage(50).add(space(28),flow(text("A"),text("B")).keepTogether()));
        check(kept.size()==2 && kept.get(1).contains(encoded("A")), "keep an entire flow");
        List<String> lines = pages(fixedPage(46).add(text("A\nB\nC\nD").widows(2).orphans(2)));
        check(lines.size()==2 && lines.get(1).contains("<43>") && !lines.get(0).contains("<43>"),
                "widow moved from previous page");
        lines = pages(fixedPage(46).add(space(30),text("Alpha\nBeta").orphans(2)));
        check(lines.size()==2 && lines.get(1).contains(encoded("Alpha")),"orphan moved");
        reject(() -> text("bad").widows(0));

        AtomicInteger count = new AtomicInteger();
        Table t = table(column("Item", (String v) -> v.toUpperCase(Locale.ROOT)).auto(),
                column("Amount", (String v) -> { count.incrementAndGet(); return 1234.5; })
                        .width(70).right().format("#,##0.00"))
                .rows(Collections.nCopies(10,"test")).headerStyle(style().background("#334155"))
                .bodyStyle(style().size(10)).alternateBackground("#eeeeee").id("ledger");
        List<String> parts = pages(fixedPage(95).add(flow(3,flow(2,
                text("Heading").keepWithNext(),t).padding(2)).padding(2)));
        check(parts.size()>2 && count.get()==10, "nested flow consumes each record once");
        for (String part : parts)
            check(part.contains(encoded("Item")) && part.contains(encoded("1,234.50")),
                    "no stranded header and numeric mapping");
        AtomicInteger calls = new AtomicInteger();
        try {
            pages(fixedPage(80).add(stack(0,table(1).id("nested").rows(Collections.nCopies(1000,"v"),
                    v -> { calls.incrementAndGet(); return cells(v); }))));
            throw new AssertionError("oversized atomic table");
        } catch (IllegalArgumentException ex) {
            check(calls.get()<10 && ex.getMessage().contains("nested"),"fail before reading all records");
        }
        try {
            pages(fixedPage(50).add(table(1).id("totals").header("Title").row(cell(space(60)))));
            throw new AssertionError("oversized row");
        } catch (IllegalArgumentException ex) {
            for (String key : new String[]{"totals","row 1","page 1","required","available","header"})
                check(ex.getMessage().contains(key), key);
        }
        String rich = pages(Page.auto(100).margin(0).add(rich()
                .paragraph(style().justify()).bold("one ").link("two three four five six","https://example.org")
                .paragraph("End",style().right()))).get(0);
        check(rich.contains("] TJ") && rich.contains("<456e64> Tj"), "localized justification");
        check(!pages(fixedPage(100).add(text("First line\nLast line").justify())).get(0)
                .contains("] TJ"), "hard breaks and last lines stay natural");
        check(!pages(Page.auto(50).margin(0).add(text("abcdefghijklmnopqrstuvwxyz").justify()))
                .get(0).contains("] TJ"), "do not stretch words");
        AtomicInteger headers = new AtomicInteger();
        pages(fixedPage(100).header(n -> { headers.incrementAndGet(); return text("head"); })
                .add(text("Body"),pageBreak()));
        check(headers.get()==1,"trailing break does not evaluate a phantom header");
        lines = pages(fixedPage(46).add(rich().paragraph("a\nb\nc",style().left())
                .paragraph("d",style().right()).widows(2).orphans(2)));
        check(lines.get(0).contains("<63>"),"a new paragraph is independent of previous widows");
        FlowReport.main(new String[0]);
        String report = load("flow.pdf");
        check(report.contains("/Count 2 ") && report.contains("/FileAttachment"), "flow report");
        attachments();
        progress();
    }

    private static void progress() throws Exception {
        AtomicLong sample = new AtomicLong();
        try (PdfWeave pdf = PdfWeave.open(new ByteArrayOutputStream())) {
            pdf.progress(s -> { if (s.phase.equals("rendering")) sample.set(s.layoutMillis); });
            pdf.page(fixedPage(50).add(() -> {
                long start = System.nanoTime();
                while (System.nanoTime()-start < 3000000L) Thread.yield();
                return text("work");
            }));
        }
        check(sample.get() >= 2,"layout time visible before section returns");
    }

    private static void attachments() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] data = new byte[150000];
        new Random(42).nextBytes(data);
        OutputStream[] saved = new OutputStream[1];
        try (PdfWeave pdf = PdfWeave.open(bytes)) {
            pdf.attach("data.bin", out -> { saved[0] = out; out.write(data); out.close(); });
            pdf.attach("empty.bin",new ByteArrayInputStream(new byte[0]) {
                public void close() { throw new AssertionError("caller owns input"); }
            });
            pdf.page(Page.a4().add(rich().attachment("File","data.bin")));
        }
        try { saved[0].write(1); throw new AssertionError("escaped stream"); }
        catch (IOException expected) { check(true,"attachment scope"); }
        String doc = validate(bytes.toByteArray());
        int offset = doc.indexOf("stream\n",doc.indexOf("/EmbeddedFile"))+7;
        try (InputStream input = new InflaterInputStream(
                new ByteArrayInputStream(bytes.toByteArray(),offset,bytes.size()-offset))) {
            check(Arrays.equals(read(input),data),"binary producer roundtrip");
        }
        Path dest = Files.createTempFile("attachment-abort",".pdf");
        AtomicBoolean cancel = new AtomicBoolean();
        RuntimeException signal = new IllegalArgumentException("cancel");
        try {
            PdfWeave.write(dest,pdf -> {
                pdf.cancellationCheck(() -> { if (cancel.get()) throw signal; });
                pdf.attach("cancel.bin", out -> {
                    out.write(data,0,1024);
                    cancel.set(true);
                    out.write(data);
                });
            });
            throw new AssertionError("missing attachment cancellation");
        } catch (RuntimeException e) {
            check(e==signal && Files.size(dest)==0,"attachment cancellation retains signal");
        }
        IOException stop = new IOException("producer failed");
        try {
            PdfWeave.write(dest,pdf -> pdf.attach("failed",out -> { out.write(1); throw stop; }));
            throw new AssertionError("missing exception");
        } catch (IOException e) {
            check(e==stop && Files.size(dest)==0,"producer exception and staged cleanup");
        } finally { Files.delete(dest); }
    }
}
