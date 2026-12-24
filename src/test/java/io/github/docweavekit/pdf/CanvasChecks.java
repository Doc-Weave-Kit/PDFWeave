package io.github.docweavekit.pdf;

import java.io.*;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Checks.*;
import static io.github.docweavekit.pdf.ReportTheme.*;

final class CanvasChecks {
    static void run() throws Exception {
        CanvasReport.main(new String[0]);
        String chart = load("canvas.pdf");
        check(!chart.contains("/Subtype /Image"),"chart remains vector");
        for (String unit : new String[]{"1in","72pt","96px","2.54cm","25.4mm","6pc"})
            check(Math.abs(points(unit)-72)<1e-8,"unit "+unit);
        for (String bad : new String[]{"-1pt","100%","NaN","1e320in","7em","0"})
            reject(() -> fixed(bad));
        reject(() -> BASE.font("Helvetica"," "));
        reject(() -> BASE.fontSize("0px"));
        reject(() -> table(1).width("101%"));
        reject(() -> table(1).width("1pt%"));
        reject(() -> invalid(table(1).row(cell(text("x").style(BASE.font("Helvetica","Missing"))))));
        reject(() -> canvas("0mm",d -> {}));
        reject(() -> invalid(table(1).row(cell(canvas(400,40,d -> {})))));
        Styles.Style base = new Styles.Style(), derived = new Styles.Style();
        BASE.apply(base);
        HEADER.italic().fontSize("16px").center().noWrap().apply(derived);
        check(!base.bold && !base.italic && base.bg==null && base.size==11,"unmodified base");
        check(derived.bold && derived.italic && !derived.wrap && derived.size==12
                && derived.align.equals("center"),"derived properties");
        HEADER.derive(PdfStyle.style().bold(false).wrap()).apply(derived);
        check(!derived.bold && derived.wrap,"explicit reset");

        AtomicInteger calls = new AtomicInteger();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (PdfWeave pdf = PdfWeave.open(bytes)) {
            pdf.page(Page.fixed("4in","2in").margin(10).add(
                canvas("2in","1in",d -> {
                    calls.incrementAndGet();
                    check(d.width==140 && d.height==72,"inner drawing dimensions");
                    d.fillRect(-20,-10,190,95,"#eef");
                    d.strokeRect(1,1,138,70,"#112233",1);
                    d.fillCircle(10,10,3,"#850");
                    d.strokeCircle(10,10,4,"#850",1);
                    d.rotate(15,20,20,a -> a.scale(1.1,1,b -> b.line(2,3,12,14,"#123",2)));
                    d.text("Canvas",25,12,90);
                    check(d.measureText("AB",BASE)>d.measureText("A",BASE),"advance");
                }).padding(2).clip(),text("Outside").style(BASE)));
        }
        String data = validate(bytes.toByteArray());
        Matcher page = Pattern.compile("/Kids \\[([0-9]+)").matcher(data);
        check(page.find(),"canvas page");
        String ops = content(data,page.group(1));
        check(calls.get()==1 && ops.contains("W n") && ops.contains(encoded("Outside")),
            "one paint and a scoped clip");
        int depth=0;
        for (String op : ops.split("\\s+")) {
            if (op.equals("q")) depth++;
            if (op.equals("Q")) check(--depth>=0,"scope underflow");
        }
        check(depth==0,"balanced drawing scopes");
        String han = System.getenv("PDFWEAVE_TTC");
        if (han == null) return;
        PdfStyle mixed = BASE.font("Helvetica","Han");
        PdfWeave.write(Paths.get("target/examples/mixed.pdf"), pdf -> {
            pdf.font("Han",Paths.get(han),Integer.parseInt(System.getenv().getOrDefault("PDFWEAVE_FACE","0")));
            pdf.page(Page.auto(320).add(text("A广州B").style(mixed),canvas(30,d -> {
                double width = d.measureText("A广州B",mixed);
                check(width>22 && width<50,"mixed advance");
                d.text("A广州B",0,0,width,mixed.noWrap());
            })));
            pdf.page(Page.auto(117.5).margin(10).add(text("广州上海北京杭州南京苏州深圳").style(mixed).justify()));
        });
        String mixedPdf = load("mixed.pdf");
        Matcher kids = Pattern.compile("/Kids \\[([0-9]+) 0 R ([0-9]+) 0 R").matcher(mixedPdf);
        check(kids.find() && content(mixedPdf,kids.group(2)).contains("] TJ"),"CJK gap expansion");
        check(mixedPdf.contains("/Helvetica") && mixedPdf.contains("/ToUnicode"),"both fonts used");
    }
}
