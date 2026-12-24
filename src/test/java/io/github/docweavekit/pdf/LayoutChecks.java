package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Checks.*;

import io.github.docweavekit.pdf.Styles.Style;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.regex.*;

final class LayoutChecks {
    static void near(double actual, double expected) {
        check(Math.abs(actual - expected) < .001, "Expected " + expected + " but saw " + actual);
    }

    static String draw(PdfWeave pdf, Box b) {
        Canvas canvas = new Canvas(pdf, 500);
        b.draw(canvas, 0, 0);
        return canvas.ops.toString();
    }

    static double[] positions(String ops, int runs) {
        Matcher m = Pattern.compile(" rg ([-.0-9]+) ([-.0-9]+) Td ").matcher(ops);
        double[] result = new double[runs * 2];
        for (int i = 0; i < runs; i++) {
            check(m.find(), "Missing text position");
            result[2 * i] = Double.parseDouble(m.group(1));
            result[2 * i + 1] = Double.parseDouble(m.group(2));
        }
        check(!m.find(), "Unexpected line break");
        return result;
    }

    static void run() throws Exception {
        String sample = load("layout.pdf");
        check(
                sample.contains("/Count 3 ") && !sample.contains("/Subtype /Image"),
                "vector tree pages");
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        try (PdfWeave pdf = PdfWeave.open(sink)) {
            pdf.theme(Theme.theme()
                    .role("big",PdfStyle.style().size(25))
                    .role("spaced",PdfStyle.style().set("line-gap","5"))
                    .role("tight",PdfStyle.style().wrap(false))
                    .role("inset",PdfStyle.style().set("padding","1 3 4 7"))
                    .role("org",PdfStyle.style().set("node-width","50"))
                    .within("org","connector",null,PdfStyle.style().set("stroke-dasharray","3 7")));
            Style s = pdf.styles.resolve(null, "page", "");
            spacing(pdf, s);
            grids(pdf, s);
            trees(pdf, s);
            pdf.page(Page.fixed(100, 16).margin(0).add(text("a\nb\nc").gap(80)));
            check(pdf.pageCount() == 3, "No gap at page boundaries");
            pdf.page(Page.fixed(160, 80).margin(0).add(space(55), tree(node("Moved"))));
            check(pdf.pageCount() == 5, "Move tree as one unit");
            pdf.page(
                    Page.fixed(230, 80)
                            .margin(10)
                            .add(
                                    table(fixed(40), auto())
                                            .widthPercent(90)
                                            .center()
                                            .padding(3)
                                            .cellPadding(4)
                                            .header("ID", "Label")
                                            .row("1", "One")
                                            .row("2", "Two")));
            check(pdf.pageCount() == 7, "Sized table with repeated header and padding");
            pdf.page(
                    Page.auto(120)
                            .margin(10)
                            .add(
                                    tree(node(rich().link("Go", "https://example.org")
                                                            .runOffset(6, 2))
                                                    .width(200)
                                                    .padding(0))
                                            .fitWidth()));
        }
        String data = validate(sink.toByteArray());
        Matcher hit =
                Pattern.compile("/Rect \\[([.0-9]+) ([.0-9]+) ([.0-9]+) ([.0-9]+)\\]")
                        .matcher(data);
        check(hit.find(), "link rectangle");
        near((Double.parseDouble(hit.group(1)) + Double.parseDouble(hit.group(3))) / 2, 63);
        near(Double.parseDouble(hit.group(2)), 9);
    }

    static void spacing(PdfWeave pdf, Style s) {
        Box one = text("A").measure(pdf, s, 100), other = text("A").gap(500).measure(pdf, s, 100);
        check(draw(pdf, one).equals(draw(pdf, other)), "Single-line operations unchanged");
        near(one.h, other.h);
        Box three = text("A\nB\nC").role("spaced").measure(pdf, s, 100);
        near(three.h, 3 * one.h + 10);
        near(three.baseline, one.baseline);
        double[] p = positions(draw(pdf, three), 3);
        near(p[1] - p[3], one.h + 5);
        near(p[3] - p[5], one.h + 5);
        near(p[5], 500 - three.h + one.h - one.baseline);
        Box shifted =
                rich().span("A", "", 3, 2)
                        .add("B")
                        .runOffset(0, -1)
                        .offset(-2, 5)
                        .measure(pdf, s, 100);
        double[] r = positions(draw(pdf, shifted), 2);
        near(r[0], 1);
        near(p[1] - r[1], 7);
        near(p[1] - r[3], 4);
        near(shifted.h, one.h);
        reject(() -> text("X").gap(-1));
        reject(() -> text("X").offsetY(Double.NaN));
        reject(() -> text("too long").role("tight").measure(pdf, s, 14));
        check(
                text("too long").role("tight").wrap(true).measure(pdf, s, 14).h > one.h,
                "inline wrap");
        near(text("A").role("inset").paddingTop(6).measure(pdf, s, 100).h, one.h + 10);
        check(
                draw(
                                pdf,
                                image(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB))
                                        .width(10)
                                        .offset(4, 5)
                                        .measure(pdf, s, 100))
                        .contains("4 485 cm"),
                "Bitmap shift");
        check(
                draw(
                                pdf,
                                svg("<svg width='10' height='10'><rect width='5'"
                                        + " height='5'/></svg>")
                                        .width(10)
                                        .offsetX(4)
                                        .offsetY(5)
                                        .measure(pdf, s, 100))
                        .contains("4 495 cm"),
                "SVG shift");
    }

    static void grids(PdfWeave pdf, Style s) {
        Table t = table(fixed(80), percent(25), auto(), fixed(20)).widthPercent(90).padding(5, 25);
        near(t.preferred(s, 500), 450);
        double[] x = t.gridOffsets(t.style(pdf, s).inner(450));
        near(x[1], 80);
        near(x[2], 180);
        near(x[3], 380);
        near(x[4], 400);
        near(table(fixed(60), percent(40)).preferred(s, 500), 100);
        near(table(percent(40), percent(60)).gridOffsets(200)[1], 80);
        near(table(new Column[] {fixed(30), auto()}).gridOffsets(100)[1], 30);
        reject(() -> table(new Column[0]));
        near(table(2, 1).gridOffsets(300)[1], 200);
        reject(() -> table(auto(), auto()));
        reject(() -> table(percent(90)));
        reject(() -> table(percent(100), auto()));
        reject(() -> table(fixed(90), auto()).gridOffsets(90));
        reject(() -> table(1).widthPercent(101));
        reject(() -> table(fixed(40)).width(70).measure(pdf, s, 200));
        reject(() -> table(1).width(200).measure(pdf, s, 150));
        Box a =
                table(1, 1, 1)
                        .padding(5, 6, 7, 8)
                        .cellPadding(4)
                        .cellPaddingLeft(10)
                        .row(
                                cell(text("A").role("big")),
                                cell("B").paddingLeft(13),
                                cell("C").offsetY(2))
                        .measure(pdf, s, 312);
        double[] p = positions(draw(pdf, a), 3);
        near(p[0], 18);
        near(p[2], 8 + 298d / 3 + 13);
        near(p[1], p[3]);
        near(p[1] - p[5], 2);
        near(a.h, 12 + 8 + 25 * 1.35);
    }

    static void trees(PdfWeave pdf, Style s) {
        Box a = tree(node("One two three").width(40).padding(4)).measure(pdf, s, 300);
        Box b = tree(node("One two three").noWrap().padding(4)).measure(pdf, s, 300);
        check(a.h > b.h, "Fixed width reflows into auto height");
        near(
                tree(node("a").padding(1, 2, 3, 4).paddingBottom(6)).measure(pdf, s, 300).h,
                7 + 11 * 1.35);
        reject(() -> tree(node("Too long").width(30).noWrap()).measure(pdf, s, 300));
        reject(() -> tree(node("X").maxWidth(30).minWidth(40)).measure(pdf, s, 300));
        reject(
                () ->
                        tree(node("X", node("Y").width(50)).width(45))
                                .equalNodeWidth()
                                .measure(pdf, s, 300));
        Tree.Node recursive = node("Cycle");
        recursive.add(recursive);
        reject(() -> tree(recursive).measure(pdf, s, 300));
        Tree wide = tree(node("A", node("B"), node("C"))).nodeWidth(80).siblingGap(0);
        reject(() -> wide.measure(pdf, s, 80));
        near(wide.fitWidth().measure(pdf, s, 80).h, wide.measure(pdf, s, 160).h / 2);
        int[] renders = {0};
        Tree once =
                tree(node(
                                stack(
                                        2,
                                        () -> {
                                            renders[0]++;
                                            return text("Once");
                                        }),
                                node("Child", 42)))
                        .role("org");
        check(draw(pdf, once.measure(pdf, s, 250)).contains("[3 7] 0 d"), "Connector style");
        check(renders[0] == 1, "Single-pass nested components");
        for (Tree.Direction d : Tree.Direction.values())
            for (Connector.Arrow arrow : Connector.Arrow.values()) {
                Tree diagram =
                        tree(node("A", node("B"), node("C").incoming(c -> c.width(2))))
                                .direction(d)
                                .connector(
                                        c ->
                                                c.orthogonal()
                                                        .radius(5)
                                                        .startArrow(arrow)
                                                        .endArrow(arrow)
                                                        .arrowSize(11));
                String ops = draw(pdf, diagram.measure(pdf, s, 300));
                check(
                        !ops.contains("NaN") && !ops.contains("Infinity") && ops.contains(" c"),
                        "Valid " + d + " " + arrow);
            }
    }
}
