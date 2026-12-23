package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import com.sun.net.httpserver.HttpServer;

import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.InflaterInputStream;

import javax.imageio.ImageIO;

/** JDK-only regression suite, invoked by Maven's test phase. */
public final class Checks {
    private static int checks;

    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }

    private static void reject(Runnable r) {
        try {
            r.run();
            throw new AssertionError("Expected rejection");
        } catch (IllegalArgumentException ok) {
            checks++;
        }
    }

    private static final Path DIR = Paths.get("target/examples");

    public static void main(String[] args) throws Exception {
        Examples.main(args);
        String report = load("annual-report.pdf");
        check(
                report.contains("/Count 6 ") && report.contains("/MediaBox [0 0 760 "),
                "report size");
        check(report.contains("/ReportingYear " + PdfOutput.str("2026")), "custom property");
        Matcher pages = Pattern.compile("/Kids \\[([^]]+)\\]").matcher(report);
        check(pages.find(), "page tree");
        String[] ids = pages.group(1).trim().split(" 0 R ?");
        for (int i = 0; i < 3; i++) {
            String key = PdfOutput.str("team" + i);
            check(
                    report.contains(key + " [" + ids[3 + i] + " 0 R /Fit]")
                            && report.contains("/GoTo /D " + key),
                    "contents link " + i);
            check(
                    content(report, ids[3 + i]).contains(encoded("Total"))
                            && content(report, ids[3 + i]).contains(encoded("Next step")),
                    "complete department");
        }
        String files = load("attachments.pdf");
        check(
                files.contains(PdfOutput.str("cohorts.xlsx"))
                        && files.contains("/GoToE")
                        && files.contains("/FileAttachment")
                        && files.contains("/URI")
                        && files.contains("/EmbeddedFiles"),
                "actions");
        load("branches.pdf");
        load("ledger.pdf");
        moreLayout();
        stream();
        tables();
        graphics();
        http();
        fonts();
        System.out.println("PdfWeave passed " + checks + " checks");
    }

    static void moreLayout() throws Exception {
        Styles styles = new Styles();
        styles.parse(
                "td {border-color: #345678; border-right-style: solid; border-right-width: 2;}");
        Styles.Style style = styles.resolve(null, "td", "");
        check(
                !style.edge[0].visible
                        && style.edge[1].visible
                        && style.edge[1].width == 2
                        && style.edge[1].color.getRGB() == 0xff345678,
                "individual edges");
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        try (PdfWeave pdf = PdfWeave.open(buf)) {
            pdf.page(
                    Page.fixed(220, 170)
                            .margin(12)
                            .add(
                                    space(84),
                                    table(1, 1)
                                            .header("Left", "Right")
                                            .row(cell("Span").rowspan(2), cell("one"))
                                            .row("two")
                                            .rows(
                                                    Arrays.asList(3, 4),
                                                    it -> cells("mapped", it.toString()))));
            check(pdf.pageCount() == 2, "group break");
            pdf.page(
                    Page.fixed(145, 90)
                            .margin(8)
                            .add(text(String.join(" ", Collections.nCopies(120, "hello")))));
            check(pdf.pageCount() > 3, "paragraph pagination");
        }
        String data = validate(buf.toByteArray());
        Matcher m = Pattern.compile("/Kids \\[([^]]+)\\]").matcher(data);
        check(m.find(), "span page tree");
        String[] pages = m.group(1).trim().split(" 0 R ?");
        String first = content(data, pages[0]), second = content(data, pages[1]);
        check(
                !first.contains(encoded("Left"))
                        && second.contains(encoded("Span"))
                        && second.contains(encoded("two")),
                "header and span kept together");
        check(second.contains(encoded("mapped")), "row mapper");
        reject(() -> invalid(table(1).row(cell("Missing").rowspan(2))));
    }

    static String encoded(String value) {
        return PdfOutput.hex(PdfOutput.bytes(value)).toLowerCase(Locale.ROOT);
    }

    static String load(String name) throws IOException {
        return validate(Files.readAllBytes(DIR.resolve(name)));
    }

    static String validate(byte[] data) {
        String s = new String(data, StandardCharsets.ISO_8859_1);
        check(s.startsWith("%PDF-1.7") && s.endsWith("%%EOF\n"), "PDF envelope");
        int xref =
                Integer.parseInt(
                        s.substring(s.lastIndexOf("startxref\n") + 10, s.lastIndexOf("\n%%EOF")));
        String[] lines = s.substring(xref).split("\n");
        check(lines[0].equals("xref"), "xref location");
        int count = Integer.parseInt(lines[1].substring(2));
        for (int i = 1; i < count; i++)
            check(
                    s.startsWith(i + " 0 obj\n", Integer.parseInt(lines[i + 2].substring(0, 10))),
                    "xref " + i);
        return s;
    }

    static String content(String pdf, String id) throws IOException {
        int page = pdf.indexOf("\n" + id + " 0 obj\n");
        int ref = pdf.indexOf("/Contents ", page) + 10;
        String obj = pdf.substring(ref, pdf.indexOf(" ", ref));
        int index = pdf.indexOf("\n" + obj + " 0 obj\n");
        int start = pdf.indexOf("stream\n", index) + 7;
        try (InputStream in =
                new InflaterInputStream(
                        new ByteArrayInputStream(
                                PdfOutput.bytes(
                                        pdf.substring(
                                                start, pdf.indexOf("\nendstream", start)))))) {
            return new String(read(in), StandardCharsets.ISO_8859_1);
        }
    }

    static byte[] read(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) >= 0; ) b.write(buf, 0, n);
        return b.toByteArray();
    }

    static void stream() throws Exception {
        class Sink extends ByteArrayOutputStream {
            boolean closed;

            public void close() {
                closed = true;
            }
        }
        Sink sink = new Sink();
        try (PdfWeave pdf = PdfWeave.open(sink)) {
            pdf.page(Page.auto(200).add(rich().page("forward", 2)));
            check(
                    sink.toString("ISO-8859-1").contains("/Type /Page ")
                            && !sink.toString("ISO-8859-1").contains("%%EOF"),
                    "incremental output");
            pdf.page(Page.fixed(300, 150).add(text("Next page")));
            check(pdf.pageCount() == 2, "physical counter");
        }
        check(!sink.closed, "stream ownership");
        validate(sink.toByteArray());
        reject(
                () -> {
                    try (PdfWeave pdf = PdfWeave.open(new ByteArrayOutputStream())) {
                        pdf.page(Page.auto(200).add(rich().jump("missing", "absent")));
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
        reject(() -> rich().link("bad", "file:///tmp"));
        reject(() -> new Styles().parse(".x { unknown: red; }"));
        Styles styles = new Styles();
        styles.parse("$t: #abc; .grid { td { padding: 1 2 3; &.hi { background:$t; } } }");
        Styles.Style td = styles.resolve(styles.resolve(null, "table", "grid"), "td", "hi");
        check(td.pad[3] == 2 && td.bg.getRGB() == 0xffaabbcc, "nested declarations");
    }

    static void tables() throws Exception {
        for (boolean repeat : new boolean[] {true, false}) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            Table t = table(1, 1).repeatHeader(repeat).header("Header", "Value");
            t.rows(
                    () ->
                            new Iterator<Cell[]>() {
                                int row = 0;

                                public boolean hasNext() {
                                    return row < 100;
                                }

                                public Cell[] next() {
                                    if (row == 50)
                                        check(bytes.size() > 300, "write while iterating");
                                    return cells("Item", "" + row++);
                                }
                            });
            try (PdfWeave pdf = PdfWeave.open(bytes)) {
                pdf.page(Page.fixed(240, 145).margin(10).add(t));
                check(pdf.pageCount() > 5, "many pages");
            }
            String s = validate(bytes.toByteArray());
            Matcher m = Pattern.compile("/Kids \\[([^]]+)\\]").matcher(s);
            check(m.find(), "table tree");
            int n = 0;
            for (String id : m.group(1).trim().split(" 0 R ?")) {
                String data = content(s, id);
                check(data.contains(encoded("Header")) == (repeat || n == 0), "repeat");
                n += data.split(encoded("Item"), -1).length - 1;
            }
            check(n == 100, "no lost rows");
        }
        reject(() -> invalid(table(1, 1).row(cell("bad").rowspan(2), cell("ok"))));
        reject(() -> invalid(table(1).row(cell("bad").colspan(2))));
        reject(() -> invalid(table(1).row(cell(space(400)))));
        reject(() -> invalid(table(1, 1).row("bad")));
    }

    static void invalid(Table table) {
        try (PdfWeave pdf = PdfWeave.open(new ByteArrayOutputStream())) {
            pdf.page(Page.fixed(240, 150).add(table));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void graphics() throws Exception {
        reject(() -> svg("<!DOCTYPE svg><svg/>"));
        reject(() -> svg("<svg><use href='https://example.org/icon.svg'/></svg>"));
        reject(() -> svg("<svg><g id='a'><use href='#a'/></g></svg>"));
        BufferedImage badge = svg(Paths.get("examples/badge.svg")).image;
        check(badge.getRGB(40, 80) != badge.getRGB(400, 80), "gradient");
        check((badge.getRGB(200, 151) >>> 24) > 0, "shadow");
        check((badge.getRGB(0, 0) >>> 24) == 0, "transparent");
        check(
                new SvgPath("M0 0h2v2l2 2q1 1 2 2t2 2a3 3 0 1 1 4 4z").read().getBounds().width > 8,
                "path");
        try (PdfWeave pdf = PdfWeave.open(DIR.resolve("images.pdf"))) {
            Page page = Page.auto(330);
            for (String type : new String[] {"png", "jpg", "gif", "bmp"}) {
                BufferedImage rgb = new BufferedImage(160, 65, BufferedImage.TYPE_INT_RGB);
                java.awt.Graphics2D g = rgb.createGraphics();
                g.setColor(java.awt.Color.WHITE);
                g.fillRect(0, 0, 160, 65);
                g.drawImage(badge, 0, 0, 160, 65, null);
                g.dispose();
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                check(ImageIO.write(rgb, type, buffer), type);
                page.add(columns(12, text(type), image(buffer.toByteArray()).width(96)));
            }
            pdf.page(page);
        }
        load("images.pdf");
    }

    static void http() throws Exception {
        HttpServer server = HttpExample.server(0);
        server.start();
        try {
            HttpURLConnection conn =
                    (HttpURLConnection)
                            new URL("http://127.0.0.1:" + server.getAddress().getPort() + "/report")
                                    .openConnection();
            conn.setReadTimeout(15000);
            conn.setConnectTimeout(5000);
            check("application/pdf".equals(conn.getContentType()), "PDF response");
            try (InputStream in = conn.getInputStream()) {
                check(validate(read(in)).contains("/Count 6 "), "HTTP document");
            }
        } finally {
            server.stop(0);
        }
    }

    static void fonts() throws Exception {
        String ttf = System.getenv("PDFWEAVE_TTF"), ttc = System.getenv("PDFWEAVE_TTC");
        if (ttf == null && ttc == null) return;
        try (PdfWeave pdf = PdfWeave.open(DIR.resolve("fonts.pdf"))) {
            Page p = Page.auto(440);
            if (ttf != null) {
                pdf.font("Latin", Paths.get(ttf)).scss(".latin {font-family:Latin;font-size:18;}");
                p.add(text("Kraków / Łódź / Zürich").css("latin"));
            }
            if (ttc != null) {
                pdf.font(
                                "Han",
                                Paths.get(ttc),
                                Integer.parseInt(
                                        System.getenv().getOrDefault("PDFWEAVE_FACE", "0")))
                        .scss(".han {font-family:Han;font-size:18;}");
                p.add(text("月度趋势：广州、上海、北京").css("han"));
            }
            pdf.page(p);
        }
        check(load("fonts.pdf").contains("/ToUnicode"), "font mapping");
    }
}
