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
        result=pages(page(45,flow(space(23),space(23)).firstHeader(text("First")).continuationHeader(text("More"))));
        check(result.size()==2 && result.get(0).contains(encoded("First")) &&
                result.get(1).contains(encoded("More")),"reserve local headers");
        check(pages(page(50,space(1).fixedWidth(100).aspectRatio(2),space(1))).size()==2,"aspect ratio");
        check(pages(page(60,space(5),space(1).fillRemaining(),space(1))).size()==2,"fill");
        pages(page(50,responsive(ctx->{
            check(ctx.page().pageNumber()==1 && ctx.bodyHeight()==50 && ctx.availableHeight()==50,"context");
            return text("Selected");
        })));
        for (TableLayout policy:TableLayout.values()) {
            String grid=pages(page(100,table(1,1).layout(policy).header(cell("AB").colspan(2))
                    .row("A","B").cellStyle(ctx->ctx.row==1 ? PdfStyle.style().set("padding","2") : null))).get(0);
            check(grid.contains(encoded("AB")) && grid.contains(" l S"),"merged grid "+policy);
            if (policy==TableLayout.GRID) check(grid.split(" l S").length-1==10,"collapsed edges");
        }
        List<Integer> counts=new ArrayList<>();
        result=pages(page(90,table(1).header("Group").row("one").row("two").row("three")
                .breakBefore(3).continuation(text("more")).pageFooter(15,rows->{
                    counts.add(rows.size());
                    return text("items "+rows.size());
                })));
        check(counts.equals(Arrays.asList(2,1)) && result.size()==2 &&
                result.get(1).contains(encoded("more")),"single-count page subtotals");
        result=pages(page(50,table(1).radius(100,6,8,4).pageDecoration(PageDecoration.CONTINUOUS)
                .header("Head").row("one").row("two").row("three")));
        check(result.size()==3 && result.get(0).contains(" W n") && !result.get(1).contains(" W n")
                && result.get(2).contains(" W n"),"continuous clipping");
        check(pages(page(50,text("Layer").radiusTop("2mm").gradient("red","blue"))).get(0)
                .contains(" sh Q"),"gradient");
        String stack=pages(page(80,overlay(space(50),center(text("Front")).opacity(.5).rotate(12),
                center(text("Back")).zIndex(-1)))).get(0);
        check(stack.indexOf(encoded("Back"))<stack.indexOf(encoded("Front")) && stack.contains(" gs "),"stable z order");
        PdfStyle shared=PdfStyle.style().bold().radius(5).background("blue");
        Styles.Style parent=new Styles.Style();
        shared.apply(parent);
        Styles.Style child=new Styles().resolve(parent,"text","");
        check(child.bold && child.bg==null && child.radius==0,"only typography inherited");
        shared.bold(false).apply(child);
        check(parent.bold && !child.bold,"explicit false survives");
        try (PdfWeave pdf=PdfWeave.open(Paths.get("target/shadows.pdf"))) {
            for (ShadowMode mode:ShadowMode.values()) {
                Component panel=text(mode.name()).padding(12).radius(16,0,6,3).gradient("white","#eef3f7")
                        .shadow(s->s.mode(mode));
                pdf.page(Page.fixed(300,180).margin(20).gap(20).add(panel,panel));
            }
            check(pdf.shadows.size()==3,"shadow reuse");
        }
        String shadows=validate(Files.readAllBytes(Paths.get("target/shadows.pdf")));
        check(shadows.contains("/ShadingType 3") && shadows.contains("/Luminosity") &&
                shadows.contains("/Subtype /Image"),"mask resources");
        reject(()->Shadow.of(s->s.opacity(1.1)));
        reject(()->Shadow.of(s->s.blur(Double.NaN)));
        try (PdfWeave pdf=PdfWeave.open(Paths.get("target/decorations.pdf"))) {
            Page samples=Page.auto(340).margin(24).gap(10);
            for (TextDecoration.Pattern pat:TextDecoration.Pattern.values())
                samples.add(rich().add(pat.name()+"  ").add("Example").superscript("2").subscript("3")
                        .underline(u->u.pattern(pat).color("#1459af").offset(1))
                        .strikeThrough(u->u.pattern(pat).color("#cb4466")));
            pdf.page(samples);
        }
        String linked=pages(page(40,rich().link("Go","https://example.org").underline(false))).get(0);
        check(!linked.contains(" l S"),"link decoration off");
        String joined=pages(page(40,rich().add("First").add("Second").underline(u->u.dashed()))).get(0);
        check(joined.split(" l S").length==2,"joined pattern");
        check(pages(page(50,table(1).row(cell(text("x").underline(u->u.wavy()))).row("y"))).size()==1,"paint-only waves");
        reject(()->text("bad").underline(u->u.width(-1)));
        Styles.Style reset=new Styles.Style();
        PdfStyle.style().underline(u->u.wavy()).underline(false).underline().apply(reset);
        check(reset.underline && reset.under.pattern==TextDecoration.Pattern.SOLID,"reset inherited pattern");
        PdfStyle.style().underline(u->u.dashed().width(2)).derive(PdfStyle.style().underline(u->u.offset(1))).apply(reset);
        check(reset.under.width==2 && reset.under.offset==1,"property merge");
        result=pages(page(95,card(table(1).header("Group").row("R1").row("R2").row("R3"))
                .macos().title("Report").repeatHeader().allowSplit().radius(8).shadow()));
        check(result.size()==3 && result.get(2).contains(encoded("Report")) &&
                result.get(2).contains(encoded("R3")),"card band reservation");
        try (PdfWeave pdf=PdfWeave.open(Paths.get("target/cards.pdf"))) {
            Page demo=Page.auto(380).margin(30).gap(19);
            for (Card.Window preset:Card.Window.values()) demo.add(card(text("Active accounts    1,248").padding(12))
                    .window(preset).title("Portfolio").radius(8).shadow().style(PdfStyle.style().background("white")));
            demo.add(card(card(text("Nested").padding(8)).radius(4)).padding(8).header(text("Custom")).footer(text("Total")));
            pdf.page(demo);
        }
        for (Language lang:Language.values()) {
            Lexer lexer=Lexer.of(lang);
            for (String line:Arrays.asList("  foo 123 /* start"," 末尾 */ <tag a='b'> 😀","\"unfinished","")) {
                StringBuilder rebuilt=new StringBuilder();
                for (Lexer.Token tok:lexer.tokens(line)) rebuilt.append(tok.text(line));
                check(line.equals(rebuilt.toString()),"token coverage "+lang);
            }
        }
        Lexer sql=Lexer.of(Language.SQL);
        check(sql.tokens("SELECT [Name] FROM t").get(0).kind==Lexer.Kind.KEYWORD,"SQL keyword");
        Lexer comments=Lexer.of(Language.JAVA);
        comments.tokens("/* start");
        check(comments.tokens("end */").get(0).kind==Lexer.Kind.COMMENT,"comment state");
        Lexer invalid=(line,emit)->emit.accept(new Lexer.Token(1,3,Lexer.Kind.PLAIN));
        reject(()->invalid.tokens("ab"));
        result=pages(page(44,code("A\r\n\tB\rC\n").lineNumbers().startLine(100)));
        check(result.size()==2 && result.get(1).contains(encoded("103")),"preserve trailing code row");
        String longToken=String.join("",Collections.nCopies(150,"a"));
        result=pages(page(30,code(longToken).lineNumbers().startLine(400)));
        check(result.size()>=3 && !result.get(1).contains("<"+encoded("400")+">"),"wrap without duplicate number");
        try (PdfWeave pdf=PdfWeave.open(Paths.get("target/code.pdf"))) {
            String java="public class Account {\n\t/* sample\n\t   balance */\n\tint total = 100;\n}\n";
            pdf.page(Page.auto(400).margin(24).gap(24).add(code(java).language(Language.JAVA).lineNumbers().added(4),
                    card(code(java).language(Language.JAVA).lineNumbers().theme(CodeTheme.DRACULA).padding(10))
                            .macos().title("Account.java").radius(9).shadow(),
                    card(code("$ echo 'ready'\nready").language(Language.SHELL).theme(CodeTheme.GITHUB_DARK).padding(10))
                            .window(Card.Window.TERMINAL).title("Shell").radius(9)));
        }
        Heading intro=heading(1,"intro","Overview"), detail=heading(2,"detail","Details");
        Path nav=Paths.get("target/navigation.pdf");
        try (PdfWeave pdf=PdfWeave.open(nav)) {
            pdf.page(Page.fixed(300,180).margin(12).add(toc(intro,detail),text("Pages"),totalPages()));
            pdf.page(page(65,intro,space(30),detail,space(24)));
            pdf.page(page(100,toc().depth(1)));
        }
        String catalog=validate(Files.readAllBytes(nav));
        check(catalog.contains("/Type /Outlines") && catalog.contains("/FitH ") &&
                catalog.contains("(3) Tj") && catalog.contains("(4) Tj"),"late forms and outlines");
        try { pages(page(90,intro,intro)); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { check(expected.getMessage().contains("Duplicate"),"duplicate heading"); }
        List<Integer> sums=new ArrayList<>();
        pages(page(65,table(1).row(cell("value").data(21)).row(cell("value").data(30))
                .pageFooter(15,rows->{
                    sums.add(rows.stream().mapToInt(row->row[0].dataAs(Integer.class)).sum());
                    return text("sum");
                })));
        check(sums.equals(Collections.singletonList(51)),"subtotal inputs");
        result=pages(page(50,space(40),responsive(ctx->text("Page"+ctx.page().pageNumber()))));
        check(result.get(1).contains(encoded("Page2")),"remeasure responsive page on uniform widths");
        result=pages(page(50,space(40),space(20).fillRemaining(),space(1)));
        check(result.size()==3,"fill after retry");
        if (System.getenv("PDFWEAVE_TTF")!=null && System.getenv("PDFWEAVE_TTC")!=null) {
            try (PdfWeave pdf=PdfWeave.open(Paths.get("target/metrics.pdf"))) {
                pdf.font("Latin",Paths.get(System.getenv("PDFWEAVE_TTF")));
                pdf.font("Han",Paths.get(System.getenv("PDFWEAVE_TTC")),2);
                PdfStyle mixed=PdfStyle.style().font("Helvetica","Latin","Han");
                Text sample=rich().add("A广州 e\u0301 \ud83d\ude00").superscript("2").style(mixed);
                Styles.Style root=pdf.styles.resolve(null,"page","");
                double before=sample.measure(pdf,root,180).h;
                sample.underline(u->u.wavy()).strikeThrough(u->u.dotted());
                check(before==sample.measure(pdf,root,180).h,"mixed glyph metrics stable");
                pdf.page(page(90,sample,code("广州").style(PdfStyle.style().font("Courier","Han"))));
            }
        }
        String optional=pages(page(90,rich().add("aa\u200b").add("bbbb").fixedWidth(27))).get(0);
        check(optional.contains("<"+encoded("bbbb")+">"),"explicit break across spans");
        String continuous=pages(page(90,text("aa\u200bbbb").fixedWidth(100))).get(0);
        check(continuous.contains("<"+encoded("aabbb")+">"),"invisible break opportunity");
        PanelReport.main(new String[0]);
        validate(Files.readAllBytes(Paths.get("target/panel-comparison.pdf")));
        validate(Files.readAllBytes(Paths.get("target/enterprise.pdf")));
        Path cancelled=Paths.get("target/cancel-shadow.pdf");
        Files.write(cancelled,new byte[]{4,2});
        int[] checks={0};
        try (PdfWeave pdf=PdfWeave.open(cancelled)) {
            pdf.cancellationCheck(()->{
                if (++checks[0]>120) throw new java.util.concurrent.CancellationException();
            });
            pdf.page(page(200,space(160).shadow(s->s.mode(ShadowMode.GAUSSIAN))));
            throw new AssertionError("Expected convolution cancellation");
        } catch (java.util.concurrent.CancellationException expected) {
            check(Arrays.equals(Files.readAllBytes(cancelled),new byte[]{4,2}),"cancel preserves destination");
        }
        try {
            pages(Page.fixed(3000,3000).add(space(2000).shadow(s->s.mode(ShadowMode.GAUSSIAN))));
            throw new AssertionError("Expected mask limit");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("Gaussian mask"),"bounded gray buffer");
        }
        String edges=pages(page(65,table(1).layout(TableLayout.GRID).row("A").row("B")
                .cellStyle(ctx->PdfStyle.style().border(Side.BOTTOM,.7,"red",PdfStyle.BorderStyle.DASHED))
                .radiusBottom(5))).get(0);
        check(edges.contains("[2.800 1.400] 0 d"),"shared edge dash");
        String extensions=pages(page(100,code("ledger 123").lexer(()->Lexer.of(Language.PLAIN,"ledger"))
                .theme(CodeTheme.GITHUB_LIGHT.token(Lexer.Kind.KEYWORD,PdfStyle.style().color("red"))))).get(0);
        check(extensions.contains("1 0 0 rg"),"custom lexical palette");
        result=pages(page(60,card(code("/* init\nstill a comment\nend */\nreturn 0;").language(Language.JAVA))
                .macos().title("More.java").repeatHeader().allowSplit()));
        check(result.size()==2 && result.get(1).contains(encoded("end */")) && result.get(1).contains(encoded("More.java")),
                "multiline lexer across window pages");

        // next
    }
}
