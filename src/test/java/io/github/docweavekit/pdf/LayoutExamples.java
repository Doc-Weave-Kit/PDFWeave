package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Connector.Arrow.*;
import static io.github.docweavekit.pdf.Tree.Align.CENTER;
import static io.github.docweavekit.pdf.Tree.Direction.*;
import static io.github.docweavekit.pdf.Tree.LevelAlign.MIDDLE;

import java.nio.file.*;
import java.util.function.Consumer;

/** Standalone examples for node sizing, connectors and text measurement. */
public final class LayoutExamples {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createDirectories(Paths.get("target/examples"));
        try (PdfWeave pdf = PdfWeave.open(dir.resolve("layout.pdf"))) {
            pdf.property("Title", "PdfWeave | Trees and table layout")
                    .theme(ReportTheme.report())
                    .theme(ReportTheme.layout())
                    .page(findings())
                    .page(connectors())
                    .page(sizing());
        }
    }

    static Page section(String name, String title) {
        return Page.auto(640)
                .margin(35)
                .gap(18)
                .header(
                        n ->
                                columns(
                                                6,
                                                text("PDFWEAVE     /     LAYOUT"),
                                                text(name).role("right"))
                                        .role("top"))
                .footer(
                        n ->
                                columns(
                                                8,
                                                rich().page("Findings", 1)
                                                        .add("     /     ")
                                                        .page("Connectors", 2)
                                                        .add("     /     ")
                                                        .page("Tables", 3),
                                                text("EXAMPLES     /     0" + n).role("right"))
                                        .role("foot"))
                .add(text(title).role("title"));
    }

    static Component metric(String label, String count) {
        return () -> stack(4, text(label).gap(2), text(count).role("amount").offsetY(.5));
    }

    static Page findings() {
        Tree.Node overdue =
                node(metric("Overdue", "3,000"))
                        .role("late")
                        .noWrap()
                        .incoming(
                                c ->
                                        c.color("#ac402d")
                                                .width(2)
                                                .endArrow(
                                                        a ->
                                                                a.type(TRIANGLE)
                                                                        .length(10)
                                                                        .width(9)
                                                                        .gap(3)));
        Tree.Node open =
                node(metric("Open", "8,000"), overdue, node(metric("Within SLA", "5,000")));
        Tree.Node closed =
                node(
                                metric("Closed", "4,000"),
                                node(metric("Remediated", "3,500")),
                                node(metric("Exception", "500")))
                        .role("done")
                        .outgoing(c -> c.color("#08786b").arrow(OPEN).arrowSize(8));
        Tree overview =
                tree(node(metric("Total findings", "12,000"), open, closed).role("all"))
                        .role("findings")
                        .align(CENTER)
                        .nodeAlign(CENTER)
                        .levelAlign(MIDDLE)
                        .equalNodeWidth()
                        .equalNodeHeight();
        Tree actions =
                tree(node(
                                        "Triage",
                                        node("Assign to the service owner and schedule a review")
                                                .width(162)
                                                .wrap(true)
                                                .padding(9, 12),
                                        node("Resolved")
                                                .autoWidth()
                                                .noWrap()
                                                .paddingLeft(18)
                                                .paddingRight(18)
                                                .role("done"))
                                .role("all"))
                        .role("findings")
                        .direction(LEFT_RIGHT)
                        .levelGap(54)
                        .connector(c -> c.curve().width(1.7).color("#08786b").arrow(TRIANGLE));
        return section("TREE COMPONENT", "Finding status")
                .add(
                        text(
                                "The two branches below account for all 12,000 findings. The"
                                    + " overdue group is highlighted."),
                        overview,
                        text("Follow-up actions").role("h2"),
                        columns(
                                        new double[] {1, 2},
                                        16,
                                        text("The longer action uses a fixed width and wraps. The"
                                                 + " shorter action takes only the space it needs.")
                                                .gap(3)
                                                .role("narrow"),
                                        actions)
                                .role("chip"));
    }

    static Component sample(String label, Tree.Direction direction, Consumer<Connector> style) {
        Tree t =
                tree(node("Review", node("Accept"), node("Reject")).role("source"))
                        .role("choices")
                        .direction(direction)
                        .connector(style)
                        .levelGap(42)
                        .siblingGap(14);
        return stack(15, text(label).role("label"), t).role("sample");
    }

    static Page connectors() {
        return section("CONNECTOR STYLES", "Routing and arrows")
                .add(
                        columns(
                                14,
                                sample(
                                        "01    SHARED ORTHOGONAL",
                                        TOP_DOWN,
                                        c -> c.orthogonal().noArrow().color("#364a5a").width(1)),
                                sample(
                                        "02    ROUNDED BRANCHES",
                                        TOP_DOWN,
                                        c ->
                                                c.orthogonal()
                                                        .radius(10)
                                                        .color("#08786b")
                                                        .width(2)
                                                        .endArrow(
                                                                a ->
                                                                        a.type(TRIANGLE)
                                                                                .length(11)
                                                                                .width(12)
                                                                                .gap(3)))),
                        columns(
                                14,
                                sample(
                                        "03    CURVE",
                                        LEFT_RIGHT,
                                        c ->
                                                c.curve()
                                                        .color("#2767b1")
                                                        .width(1.5)
                                                        .arrow(OPEN)
                                                        .arrowSize(10)),
                                sample(
                                        "04    DASHED STRAIGHT",
                                        BOTTOM_UP,
                                        c ->
                                                c.straight()
                                                        .dashed(4, 3)
                                                        .color("#98532f")
                                                        .endArrow(HOLLOW_DIAMOND)
                                                        .arrowSize(10))),
                        columns(
                                14,
                                sample(
                                        "05    TWO ENDS",
                                        RIGHT_LEFT,
                                        c ->
                                                c.orthogonal()
                                                        .radius(6)
                                                        .width(1.6)
                                                        .startArrow(CIRCLE)
                                                        .endArrow(HOLLOW_TRIANGLE)
                                                        .color("#73579c")),
                                sample("06    NO CONNECTORS", TOP_DOWN, Connector::none)));
    }

    static Page sizing() {
        Picture arrow = AnnualReport.arrow(true).width(13).offset(2, 1);
        Table mixed =
                table(fixed(100), percent(22), auto(), fixed(45))
                        .widthPercent(94)
                        .center()
                        .padding(9)
                        .paddingBottom(12)
                        .cellPadding(9, 10)
                        .role("measurements")
                        .header("Service", "On time", "Comment", "")
                        .row(
                                cell("North"),
                                cell(text("96%").role("figure")),
                                cell("Two points above the previous month."),
                                cell(arrow))
                        .row(
                                cell("Central").paddingLeft(15),
                                cell(text("92%").role("figure").offsetY(.6)),
                                cell("The team reduced the number of delayed deliveries."),
                                cell(AnnualReport.arrow(false).offsetX(2)));
        Table fixedGrid =
                table(fixed(140), fixed(180), fixed(140))
                        .width(460)
                        .center()
                        .header("Label", "First baseline", "Adjustment")
                        .row(cell(text("ABC").role("figure")), cell("Small text"), cell("0 pt"))
                        .row(
                                cell(text("ABC").role("figure").offsetY(2)),
                                cell("Small text"),
                                cell("+2 pt"));
        Table rhythm =
                table(percent(50), percent(50))
                        .role("rhythm")
                        .cellPadding(10, 14)
                        .header("No extra gap", "6 pt between lines")
                        .row(
                                cell(text("First line\nSecond line\nThird line")),
                                cell(text("First line\nSecond line\nThird line").gap(6)))
                        .row(cell(text("Single line")), cell(text("Single line").gap(6)));
        return section("TABLE GEOMETRY", "Column sizing and type")
                .add(
                        text("Mixed widths").role("h2"),
                        text("The table takes 94% of the content area. The comment fills the space"
                                 + " left after 100 pt, 22% and 45 pt columns.")
                                .role("note"),
                        mixed,
                        text("Aligned baselines").role("h2"),
                        fixedGrid,
                        text("Line spacing").role("h2"),
                        rhythm);
    }
}
