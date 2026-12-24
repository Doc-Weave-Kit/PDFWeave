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

    static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }

    static void reject(Runnable r) {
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
        GenerationChecks.run();
        PaginationChecks.run();
        PageControlChecks.run();
        ControlChecks.run();
        RevisionChecks.run();
        RoadmapChecks.run();
        CanvasChecks.run();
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
        LayoutChecks.run();
        moreLayout();
        stream();
        tables();
        graphics();
        svgModes();
        check(!report.contains("/Subtype /Image"), "report has only vector graphics");
        http();
        fonts();
        System.out.println("PdfWeave passed " + checks + " checks");
    }

    static void moreLayout() throws Exception {
        Styles styles = new Styles();
        styles.add(Theme.theme().element("td",PdfStyle.style().set("border-color","#345678")
                .set("border-right-style","solid").set("border-right-width","2")));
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
        reject(() -> PdfStyle.style().set("unknown","red"));
        Styles styles = new Styles();
        styles.add(Theme.theme().within("grid","td",null,PdfStyle.style().set("padding","1 2 3"))
                .within("grid","td","hi",PdfStyle.style().background("#abc")));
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
        BufferedImage badge = svg(Paths.get("examples/badge.svg")).rasterize().image;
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
                pdf.font("Latin", Paths.get(ttf)).theme(Theme.theme().role("latin",PdfStyle.style().font("Latin").size(18)));
                p.add(text("Kraków / Łódź / Zürich").role("latin"));
            }
            if (ttc != null) {
                pdf.font(
                                "Han",
                                Paths.get(ttc),
                                Integer.parseInt(
                                        System.getenv().getOrDefault("PDFWEAVE_FACE", "0")))
                        .theme(Theme.theme().role("han",PdfStyle.style().font("Han").size(18)));
                p.add(text("月度趋势：广州、上海、北京").role("han"));
            }
            pdf.page(p);
        }
        check(load("fonts.pdf").contains("/ToUnicode"), "font mapping");
    }

    private static String svgDocument(Picture picture) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PdfWeave pdf = PdfWeave.open(output)) {
            pdf.page(Page.auto(320).margin(0).add(picture));
        }
        return validate(output.toByteArray());
    }

    private static void svgModes() throws Exception {
        String vector = svgDocument(svg(Paths.get("examples/harbor.svg")));
        check(
                vector.contains("/Subtype /Form") && !vector.contains("/Subtype /Image"),
                "native vector forms");
        check(
                vector.contains("/ShadingType 2")
                        && vector.contains("/ShadingType 3")
                        && vector.contains("/FunctionType 3"),
                "native shading types");
        check(
                vector.contains("/Luminosity") && vector.contains("/Transparency"),
                "soft masks and groups");
        String shadow = svgDocument(svg(Paths.get("examples/badge.svg")));
        check(
                !shadow.contains("/Subtype /Image") && shadow.contains("/ExtGState"),
                "vector shadow");
        String raster = svgDocument(svg(Paths.get("examples/harbor.svg"), 2));
        check(
                raster.contains("/Subtype /Image /Width 1000 /Height 400")
                        && !raster.contains("/ShadingType"),
                "explicit file raster");
        String icon =
                "<svg viewBox='0 0 16 16'><path fill='#2080f0' d='M2 8a6 6 0 0112 0a6 6 0 01-12"
                        + " 0'/></svg>";
        check((svg(icon, 2).image.getRGB(16, 16) & 0xffffff) == 0x2080f0, "compact arc flags");
        check(svg(icon).rasterize().image.getWidth() == 32, "raster default");
        check(svg(icon).rasterize(3).image.getWidth() == 48, "raster scale");
        check(
                svgDocument(svg(icon.replace("16 16", "50000 50000"))).contains("/Subtype /Form"),
                "large viewport stays vector");
        reject(() -> svg(icon.replace("16 16", "50000 50000")).rasterize());
        reject(() -> svg(icon).rasterize(0));
        reject(() -> svg("<svg><image href='file:///no-image'/></svg>"));
        reject(
                () ->
                        svg(
                                "<svg><defs><linearGradient id='x' href='#x'/></defs><circle r='5'"
                                        + " fill='url(#x)'/></svg>"));
        String css =
                "<svg viewBox='0 0 10 10'><style>#box { color:#ff0000 } .a {color:blue} g > rect.a"
                        + " {fill:currentColor}</style><g><rect id='box' class='a' width='100%'"
                        + " height='100%'/></g></svg>";
        check(
                svg(css, 1).image.getRGB(4, 4) == 0xffff0000,
                "selector specificity and currentColor");
        String repeat =
                "<svg viewBox='0 0 100 20'><defs><linearGradient id='g' spreadMethod='reflect'"
                    + " x2='25%'><stop stop-color='#fff'/><stop offset='1'"
                    + " stop-color='#000'/></linearGradient></defs><rect width='100%' height='100%'"
                    + " fill='url(#g)'/></svg>";
        BufferedImage stripes = svg(repeat, 1).image;
        check(
                (stripes.getRGB(1, 5) & 255) > 220
                        && (stripes.getRGB(25, 5) & 255) < 30
                        && (stripes.getRGB(50, 5) & 255) > 220,
                "reflected gradient");
        check(svgDocument(svg(repeat)).contains("/FunctionType 3"), "gradient stitching");
        String mask =
                "<svg viewBox='0 0 10 10'><mask id='m' mask-type='alpha'><rect width='5'"
                    + " height='10'/></mask><rect width='10' height='10' mask='url(#m)'/></svg>";
        BufferedImage alpha = svg(mask, 4).image;
        check(
                (alpha.getRGB(4, 4) >>> 24) == 255 && (alpha.getRGB(32, 4) >>> 24) == 0,
                "alpha mask pixels");
        check(svgDocument(svg(mask)).contains("/S /Alpha"), "vector alpha mask");
        Picture cached = svg(icon);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PdfWeave pdf = PdfWeave.open(out)) {
            pdf.page(Page.fixed(120, 120).cover(cached)).page(Page.auto(90).add(cached));
        }
        check(
                validate(out.toByteArray()).split("/Subtype /Form", -1).length == 2,
                "same form reused by cover and body");
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(alpha, "png", png);
        String mixed =
                "<svg viewBox='0 0 10 10'><image width='10' height='10'"
                        + " href='data:image/png;base64,"
                        + Base64.getEncoder().encodeToString(png.toByteArray())
                        + "'/></svg>";
        String mixedPdf = svgDocument(svg(mixed));
        check(
                mixedPdf.contains("/Subtype /Image") && mixedPdf.contains("/Subtype /Form"),
                "embedded bitmap preserved");
        check(load("svg-modes.pdf").contains("/Count 2 "), "comparison example");
    }
}
