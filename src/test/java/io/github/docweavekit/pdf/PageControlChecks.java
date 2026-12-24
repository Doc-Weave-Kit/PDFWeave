package io.github.docweavekit.pdf;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Checks.*;
import static io.github.docweavekit.pdf.PageStyle.pageStyle;
import static io.github.docweavekit.pdf.PaginationChecks.pages;

final class PageControlChecks {
    static void run() throws Exception {
        styles();
        pagination();
        pictures();
        PageControlReport.main(new String[0]);
        check(load("page-control.pdf").contains("/Count 3 "), "page control report");
    }

    private static void styles() throws Exception {
        List<String> calls = new ArrayList<>();
        List<Double> widths = new ArrayList<>();
        PageStyle base = pageStyle().margin(4,8,6,10).bodyPadding(2,3).gap(4)
                .headerGap(5).footerGap(7)
                .headerContext(c -> {
                    calls.add(c.pageNumber()+"/"+c.sectionPageNumber());
                    return canvas(10,d -> widths.add(d.width)).padding("1pt","2pt");
                })
                .footer(n -> space(8)).evenPages(p -> p.marginLeft(20));
        Component line = canvas(10,d -> widths.add(d.width));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (PdfWeave pdf = PdfWeave.open(bytes)) {
            pdf.pageStyle(base);
            pdf.page(Page.fixed(100,60).fullBleed().add(canvas(60,d -> widths.add(d.width))));
            pdf.page(Page.fixed(100,60).style(pageStyle().marginRight("10pt"))
                    .firstSectionPage(p -> p.noFooter()).onPage(3,p -> p.noHeader())
                    .add(line,line,line,line));
            pdf.page(Page.auto(100).marginLeft(12).add(line));
            check(pdf.pageCount()==4,"disabled furniture also releases gap");
        }
        String doc = validate(bytes.toByteArray());
        check(doc.contains("/MediaBox [0 0 100 56]"),"auto height includes body and furniture gaps");
        check(calls.equals(Arrays.asList("2/1","4/1")),"context numbering and local overrides "+calls);
        check(widths.equals(Arrays.asList(100d,66d,64d,64d,74d,74d,76d,74d)),"frame widths "+widths);
        check(pages(Page.fixed(80,30).margin(0).gap(20)
                .header(n -> fragment()).footer(n -> null).add(space(30))).size()==1,"empty furniture");
        List<String> parts = pages(Page.fixed(150,80).margin(0).gap(0)
                .footer(n -> text("regular")).lastPage(p -> p.footer(n -> text("end")))
                .add(space(60),space(60),pageBreak()));
        check(parts.size()==2 && parts.get(0).contains(encoded("regular"))
                && parts.get(1).contains(encoded("end")),"last decoration with trailing break");
        reject(() -> Page.a4().lastPage(p -> p.margin(5)));
        reject(() -> pageStyle().onPage(0,p -> p.noFooter()));
        reject(() -> pageStyle().marginLeft(-1));
        reject(() -> pageStyle().bodyPadding("1%"));
        reject(() -> Page.a4().onPage(2,p -> p.oddPages(o -> o.noHeader())));
        invalid(Page.fixed(80,80).margin(0).footer(n -> space(4))
                .lastPage(p -> p.footer(n -> space(5))));
        invalid(Page.fixed(80,80).margin(40));
    }

    private static void invalid(Page page) throws Exception {
        try {
            pages(page);
            throw new AssertionError("invalid page accepted");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("page 1"),"page diagnostic");
        }
    }

    private static Page alternating() {
        return Page.fixed(200,90).margin(0).gap(0).evenPages(p -> p.margin(0,50));
    }

    private static void pagination() throws Exception {
        List<Double> widths = new ArrayList<>();
        AtomicInteger calls = new AtomicInteger();
        Component item = () -> {
            calls.incrementAndGet();
            return canvas(22,d -> widths.add(d.width));
        };
        pages(alternating().add(space(75),stack(0,each(Collections.singletonList(item),v -> v)),
                pageBreak(),flow(0,space(75),item).padding(2)));
        check(calls.get()==2 && widths.equals(Arrays.asList(100d,96d)),"remeasure nested providers "+widths);

        StringBuilder words = new StringBuilder();
        for (int i=100;i<300;i++) words.append(i).append(" ");
        List<String> parts = pages(alternating().add(flow(1,rich().paragraph(words.toString(),
                PdfStyle.style().right()).paragraph("Finished",PdfStyle.style().left())).padding(3)));
        StringBuilder all = new StringBuilder();
        for (String part : parts) {
            Matcher m = Pattern.compile("<([0-9a-f]+)> Tj").matcher(part);
            while (m.find()) all.append(m.group(1).replace("20",""));
        }
        check(parts.size()>3 && all.toString().equals(encoded(words.toString().replace(" ","")+"Finished")),
                "reflow retains all words once");

        AtomicInteger records = new AtomicInteger(), cells = new AtomicInteger(), titles = new AtomicInteger();
        widths.clear();
        Table table = table(1).header(cell(() -> {
            titles.incrementAndGet();
            return canvas(9,d -> widths.add(d.width));
        })).cellPadding(0).rows(Collections.nCopies(11,"v"),v -> {
            records.incrementAndGet();
            return new Cell[]{cell(() -> {
                cells.incrementAndGet();
                return canvas(22,d -> widths.add(d.width));
            })};
        });
        int count = pages(alternating().add(flow(0,table).padding(3))).size();
        check(records.get()==11 && cells.get()==11 && titles.get()==1 && widths.size()==count+11,
                "one-shot data and header");
        for (int i=0;i<widths.size();i++)
            check(widths.get(i)==(i/4%2==0 ? 194d : 94d),"continued table grid "+widths);
        widths.clear();
        pages(alternating().add(space(60),canvas(12,d -> widths.add(d.width)).keepWithNext(),space(25)));
        check(widths.equals(Collections.singletonList(100d)),"kept block moves at new width");
        widths.clear();
        pages(alternating().add(space(60),flow(0,canvas(12,d -> widths.add(d.width)))
                .padding(2).keepWithNext(),space(25)));
        check(widths.equals(Collections.singletonList(96d)),"kept flow moves at new width");
        widths.clear();
        pages(alternating().add(space(70),table(1,1).cellPadding(0)
                .row(cell(canvas(36,d -> widths.add(d.width))).rowspan(2),cell("A"))
                .row(cell("B"))));
        check(widths.equals(Collections.singletonList(50d)),"pending rowspan moves at new width");
        records.set(0);
        widths.clear();
        pages(alternating().add(space(80),stack(0,table(1).cellPadding(0)
                .rows(Collections.nCopies(2,"item"),v -> {
                    records.incrementAndGet();
                    return new Cell[]{cell(canvas(20,d -> widths.add(d.width)))};
                }))));
        check(records.get()==2 && widths.equals(Arrays.asList(100d,100d)),"atomic table single pass");
        widths.clear();
        calls.set(0);
        pages(alternating().add(space(80),list(item).numbered(i -> {
            calls.incrementAndGet();
            return i+".";
        })));
        check(calls.get()==2 && widths.equals(Collections.singletonList(82d)),"list single pass");
    }

    private static void pictures() throws Exception {
        BufferedImage img = new BufferedImage(80,40,BufferedImage.TYPE_INT_RGB);
        String[] transforms = {"100 0 0 50 0 25","200 0 0 100 -50 0","100 0 0 50 0 25",
                "200 0 0 100 -50 0","80 0 0 40 10 30","80 0 0 40 10 30","100 0 0 100 0 0"};
        for (Fit fit : Fit.values()) {
            String op = transforms[fit.ordinal()]+" cm /I";
            String a = pages(Page.fixed(100,100).fullBleed().cover(image(img),fit)).get(0);
            String b = pages(Page.fixed(100,100).fullBleed().add(image(img).size(100,100).fit(fit))).get(0);
            check(a.contains(op) && b.contains(op) && b.contains("100 100 re W n"),"fit "+fit);
        }
        String src = "<svg width='80' height='40'><rect width='80' height='40' fill='red'/></svg>";
        check(pages(Page.fixed(100,100).fullBleed().cover(svg(src).fitHeight().position(1,0))).get(0)
                .contains("2.5 0 0 -2.5 -100 100 cm"),"vector crop anchor");
        check(pages(Page.fixed(100,100).fullBleed().add(svg(src).rasterize(3).scale(.5))).get(0)
                .contains("40 0 0 20 0 80 cm"),"resolution independent scale");
        check(pages(Page.fixed(100,100).fullBleed().add(image(img).height("30pt"))).get(0)
                .contains("60 0 0 30 0 70 cm"),"height only");
        check(pages(Page.fixed(100,100).fullBleed().add(image(img).size(100,100))).get(0)
                .contains("100 0 0 100 0 0 cm"),"unqualified size remains compatible");
        Picture shared = image(img).fitWidth();
        check(pages(Page.fixed(100,100).fullBleed().cover(shared,Fit.FIT_HEIGHT)).get(0)
                .contains("200 0 0 100 -50 0 cm") && shared.fit == Fit.FIT_WIDTH,"local cover override");
        reject(() -> image(img).position(-.1,0));
        reject(() -> image(img).position(0,1.1));
        reject(() -> image(img).scale(0));
    }
}
