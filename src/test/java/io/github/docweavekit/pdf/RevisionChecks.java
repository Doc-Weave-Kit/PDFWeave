package io.github.docweavekit.pdf;

import java.util.*;
import java.io.*;
import java.nio.file.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Checks.*;
import static io.github.docweavekit.pdf.PdfStyle.style;
import static io.github.docweavekit.pdf.PaginationChecks.pages;

final class RevisionChecks {
    private static Page page(Component... blocks) { return Page.auto(120).margin(0).add(blocks); }
    static void run() throws Exception {
        features();
        Component hidden = when(false, () -> { throw new AssertionError(); });
        List<Integer> indices = new ArrayList<>();
        Component list = list(text("A"),hidden,text("B")).numbered(n -> { indices.add(n); return n+"."; });
        try (PdfWeave pdf = PdfWeave.open(new ByteArrayOutputStream())) {
            Styles.Style root = pdf.styles.resolve(null,"page","");
            double height = stack(10,text("A"),hidden,fragment(fragment()),text("B")).measure(pdf,root,120).h;
            check(Math.abs(height-39.7)<.001,"hidden gaps");
            check(stack(10,text("A"),space(0),text("B")).measure(pdf,root,120).h>49,"explicit spacer");
            pdf.page(page(list));
            check(indices.equals(Arrays.asList(1,2)), "visible numbering");
            check(list(hidden).measure(pdf,root,90).h==0,"nested hidden bullet");
            if (System.getenv("PDFWEAVE_TTC")!=null) {
                pdf.font("Han",Paths.get(System.getenv("PDFWEAVE_TTC")),
                        Integer.parseInt(System.getenv().getOrDefault("PDFWEAVE_FACE","0")));
                Text cn = text("销售增长，利润上升。").style(style().font("Han")).justify();
                Box measured = cn.measure(pdf,root,45);
                Canvas c = new Canvas(pdf,100);
                measured.draw(c,0,0);
                String comma = pdf.fonts.get("Han",false,false).glyph('，',pdf.out).encoded;
                check(!c.ops.toString().contains(" Td <"+comma)
                        && !c.ops.toString().contains(" Td [<"+comma),"CJK line start");
            }
        }
        Component ab = fragment(text("A"),text("B")).style(style().color("red"));
        String plain = pages(page(text("A"),text("B"))).get(0);
        String styled = pages(page(ab)).get(0);
        check(styled.substring(styled.lastIndexOf(" rg ")).equals(plain.substring(plain.lastIndexOf(" rg "))),
                "fragment spacing");
        String ops = pages(Page.auto(80).margin(0).add(rich().add("Status Depart").add("ment"))).get(0);
        check(ops.contains("<"+encoded("Depart")+">") && !ops.contains(encoded("Status Depart")),"run boundaries");
        List<String> split = pages(Page.fixed(160,60).margin(0).gap(0)
                .add(text("a\nb\nc\nd").keepWithNext(),text("e")));
        check(split.size()==2 && split.get(0).contains("<63>") && split.get(1).contains("<64>") &&
                split.get(1).contains("<65>"), "reflow 3+2");
    }

    private static void features() throws Exception {
        ReportOptions.main(new String[0]);
        VisualCases.main(new String[0]);
        String json = new String(Files.readAllBytes(ReportOptions.DIR.resolve("layout.json")),"UTF-8");
        check(json.contains("table#ledger") && json.contains("footer r1 c1")
                && json.contains("\"parent\":") && json.contains("\"bold\":true"),"layout tree");
        String clean=load("options.pdf"), marked=load("options-debug.pdf");
        check(clean.contains("/Count 1 ") && marked.contains("/Count 1 "),"debug pages");
        String empty=pages(Page.auto(200).add(table(1,1).header("Name","Value")
                .empty(text("No data")).footer("Total","0"))).get(0);
        check(empty.contains(encoded("Name")) && empty.contains(encoded("No data"))
                && !empty.contains(encoded("Total")),"empty table state");
        List<String> parts=pages(Page.fixed(180,80).margin(0).add(table(1,1)
                .header("Name","Value").rows(Collections.nCopies(4,"Row"), v->cells(v,"1"))
                .footer(cell("Sum").colspan(2))));
        check(parts.size()==3 && parts.get(2).contains(encoded("Sum")) &&
                !parts.get(0).contains(encoded("Sum")),"footer after paginated rows");
        reject(()->table(1).columnStyle(style(),1));
        String cells=pages(page(table(column("Value",(Integer n)->n).right()
                .styleIf(n->n<0,style().color("red")).render(n->text("x"+n)))
                .rows(Arrays.asList(-3,null,2)))).get(0);
        check(cells.contains("1 0 0 rg") && cells.contains(encoded("x-3")),"null-safe typed hook");
        String typography=pages(page(rich().underline("base").superscript("2").subscript("3")
                .strikeThrough("old").letterSpacing(.2).wordSpacing(1).hangingIndent(4))).get(0);
        check(typography.contains("] TJ") && typography.contains("7.700 Tf") &&
                typography.contains(" l S"),"decorations and glyph spacing");
        String ellipsis=pages(page(text("Lorem ipsum dolor sit amet consectetur adipiscing elit")
                .maxLines(1).ellipsis())).get(0);
        check(ellipsis.contains("85> Tj") && !ellipsis.contains(encoded("elit")),"ellipsis truncation");
        String last=pages(page(text("One two").justify().justifyLastLine().justifyLimit(1))).get(0);
        check(last.contains("-90.909"),"stretch limit in points");
        List<String> columns=pages(Page.auto(220).margin(0).add(columns(10,text("a").basis(fixed(30)),
                text("b").basis(percent(25)),text("c").flex(1),text("d").flex(2))));
        check(columns.get(0).contains(" rg 40 ") && columns.get(0).contains(" rg 97.500 "),"mixed widths");
        String natural=pages(page(row(text("A"),when(false,()->text("x")),text("B")).gap(7)
                .justifyContent(JustifyContent.SPACE_BETWEEN))).get(0);
        check(natural.contains(" rg 112.663 "),"row intrinsic sizing and hidden slots");
        String spaced=pages(page(row(text("X").width(20),text("Y").width("20%")).gap(10)
                .justifyContent(JustifyContent.SPACE_AROUND))).get(0);
        check(spaced.contains(" rg 17 ") && spaced.contains(" rg 81 "),"space around");
        String aligned=pages(page(row(space(40).basis(fixed(30)),text("Z").flex(1))
                .alignItems(AlignItems.CENTER))).get(0);
        check(aligned.contains(" rg 30 16.260 "),"row cross-axis centering");
        try {
            pages(page(row(text("x").width(100),text("y").width(30)).id("tight")));
            throw new AssertionError("excessive row widths");
        } catch (IllegalArgumentException e) {
            check(e.getMessage().contains("tight") && e.getMessage().contains("page 1"),"row diagnostics");
        }
        String spread=pages(page(columns(0,text("l").basis(fixed(20)),text("r").basis(fixed(20)))
                .justifyContent(JustifyContent.SPACE_BETWEEN))).get(0);
        check(spread.contains(" rg 100 "),"distribute extra width");
        try (PdfWeave pdf=PdfWeave.open(new ByteArrayOutputStream())) {
            Styles.Style root=pdf.styles.resolve(null,"page","");
            check(text("m").minHeight(50).measure(pdf,root,80).h==50,"minimum height");
            check(text("a\nb").maxHeight(18).overflow(Overflow.CLIP).measure(pdf,root,80).h==18,"maximum height");
            reject(()->text("x").minWidth(90).measure(pdf,root,80));
            reject(()->text("x").minHeight(90).fixedHeight(80).measure(pdf,root,80));
            Theme theme=Theme.theme();
            for(int i=0;i<12;i++) theme=theme.role("r"+i,style().size(12+i));
            pdf.theme(theme.within("report","text","r2",style().size(42)));
            Styles.Style parent=pdf.styles.resolve(root,"stack","report");
            check(pdf.styles.resolve(parent,"text","r9 r2").size==42,"scope and rule order");
            pdf.theme(Theme.theme().element("text",style().size(12)));
            check(pdf.styles.resolve(parent,"text","r9 r2").size==12,"theme invalidation");
            Picture a=pdf.picture("icon",()->svg(Paths.get("examples/badge.svg"))).width(20);
            Picture b=pdf.picture("icon",()->{throw new AssertionError("duplicate load");});
            check(b.width==0,"resource views are independent");
            pdf.page(page(a,b.width(25)));
            check(pdf.stats().vectors==1,"form reused");
        }
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (PdfWeave pdf=PdfWeave.open(out)) {
            pdf.page(Page.fixed(120,100).margin(0).add(rich().link("one","https://example.org")
                    .add("\n").link("two","https://example.org").fixedHeight(9).overflow(Overflow.CLIP),
                    rich().add("First\n").link("hidden","https://example.org").maxLines(1).ellipsis()));
        }
        String clipped=validate(out.toByteArray());
        check(clipped.contains("/Rect [0 91 ") && clipped.split("/Subtype /Link",-1).length==2,
                "clip link rectangle and remove truncated links");
    }
}
