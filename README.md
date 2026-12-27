# PdfWeave

[简体中文](README.zh-CN.md) · [API reference](docs/API.md) · [AI guide](docs/AI-GUIDE.md) · [Six-page report](examples/output/annual-report.pdf) · [Layout, image fitting and table pagination](docs/LAYOUT.md)

Create PDF 1.7 reports from Java components, with a Java 8 API target and **no third-party library dependencies**. Combine a fixed cover, a content-sized dashboard and a paginated ledger in one output stream. Layout lives in Java. Immutable Java themes supply reusable defaults.

[![Page two of the example, showing two metrics and the monthly trend](examples/overview.png)](examples/output/annual-report.pdf)

## Streaming reports and code windows

Use a declared heading plan for a front contents page. A trailing `toc()` collects headings from sections already emitted. Page references and totals resolve on close. The [component guide](docs/COMPONENTS.md) explains bounded lookahead, corner clipping, VECTOR and GAUSSIAN shadows, and automatic underline metrics.

[Panels and shadows](examples/output/panel-comparison.pdf) · [Cards](examples/output/cards.pdf) · [Source code](examples/output/code.pdf) · [Text decorations](examples/output/decorations.pdf) · [Navigation](examples/output/navigation.pdf) · [Grouped report](examples/output/enterprise.pdf)

```java
Heading review = heading(1, "review", "Review");
pdf.page(Page.a4().add(toc(review), totalPages()));
pdf.page(Page.a4().add(
    review.keepWithNext(),
    card(code("int count = 42;\nreturn count;")
        .language(Language.JAVA).theme(CodeTheme.GITHUB_LIGHT)
        .fontSize(10).lineNumbers().startLine(100).wrap(true).padding(10))
        .macos().title("Review.java").radius(10).shadow()
        .allowSplit().repeatHeader(),
    text("Invalid").underline(u -> u.wavy().color("#cc3344")
        .width(0.8).offset(0.5).amplitude(1.2).wavelength(4)),
    pageRef("review")
));
```

## Layout and symbols

[Layout, image fitting and table pagination](docs/LAYOUT.md) includes eight tested snippets. Run `mvn test` and open `target/examples/layout-guide.pdf` for cards, pictures and tables. Compare arrows in `target/examples/symbols.pdf`.

```java
pdf.page(Page.a4().add(
    rich().add("Pending  ").wingdings(1, 0xD8).add("  Approved"),
    Wingdings.rightArrow().style(PdfStyle.style().size(22).color("#087775"))
));
```

The three bundled compatible faces use Noto glyphs and embed on demand. Call `pdf.wingdings(directory)` before drawing to use licensed originals. **Migration** Height overflow now fails by default. Select `.overflow(Overflow.CLIP)` to retain the old clipping behavior.

## Page defaults and image fitting

Set defaults once for subsequent pages with `pdf.pageStyle(...)`. Override individual settings on a `Page`. The rule `onPage(3, ...)` matches the third physical page, including automatic continuations.

```java
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PageStyle.pageStyle;

// Inside a report
pdf.pageStyle(pageStyle().margin("12mm", "16mm").gap(8)
    .header(n -> text("Operations").padding(4, 8))
    .footer(n -> text("Page " + n).right().paddingTop(4))
    .headerGap(12).footerGap(6)
    .onPage(3, p -> p.noHeader().marginTop(18)));

pdf.page(Page.a4().fullBleed().cover(image(coverFile).position(.5, .25), Fit.COVER));
pdf.page(Page.a4().footer(n -> text("Summary").right())
    .add(image(chartFile).size(320, 160).contain()));
```

Use `noHeaderFooter()` to remove both areas and their gaps. Use `fullBleed()` to also zero margins, body padding and block spacing. Both pictures and covers accept `fitWidth()`, `fitHeight()`, `contain()` and `cover()` to preserve proportions. See [PageControlReport.java](src/test/java/io/github/docweavekit/pdf/PageControlReport.java).

## Rows and report diagnostics

```java
// import static io.github.docweavekit.pdf.Blocks.*;
row(
    text("Regional sales").flex(1),
    text("Q4").width("25%").right()
).gap(10).alignItems(AlignItems.CENTER);
```

Use `row` for natural-width labels and `columns` for equally sized or weighted columns. Both accept fixed and percentage slots, flexible widths, alignment and explicit gaps. [ReportOptions.java](src/test/java/io/github/docweavekit/pdf/ReportOptions.java) generates a regular PDF, a PDF with layout guides and a separate JSON trace. It also demonstrates conditional number formatting, a table footer and ellipsis.

## Shared styles and custom drawing

Statically import `PdfStyle.style` and `Blocks.canvas`. Keep immutable constants in [ReportTheme.java](src/test/java/io/github/docweavekit/pdf/ReportTheme.java) and open each document separately. See [CanvasReport.java](src/test/java/io/github/docweavekit/pdf/CanvasReport.java) for a vector chart and styled table.

```java
public static final PdfStyle BASE = style().font("Helvetica").fontSize(11);
public static final PdfStyle HEADER = BASE.derive().bold().center()
    .background("#17365D").color("#FFFFFF");
```

```java
Component progress = () -> canvas("18mm", d -> {
    d.text("76%", 0, 0, d.width, BASE.bold());
    d.fillRoundRect(0, 24, d.width, 8, 4, "#E4EBF1");
    d.fillRoundRect(0, 24, d.width * .76, 8, 4, "#007568");
}).clip();
```

## Paginated sections and paragraph alignment

[FlowReport.java](src/test/java/io/github/docweavekit/pdf/FlowReport.java) is a runnable two-page example with typed columns and an embedded file.

```java
// import static io.github.docweavekit.pdf.Blocks.*;
// import static io.github.docweavekit.pdf.PdfStyle.style;
pdf.page(Page.a4().add(flow(8,
    text("Quarterly review").style(style().size(18), style().bold()).keepWithNext(),
    rich().paragraph(style().justify())
          .add("Sales grew in ").bold("four regions").add(" during the quarter.")
          .paragraph("Finance team", style().right().italic())
          .orphans(2).widows(2),
    table(column("Region", Region::name).auto(),
          column("Sales", Region::sales).width(110).right().format("#,##0.00"))
        .rows(regions).id("sales").headerStyle(HEADER)
        .bodyStyle(style().size(10)).alternateBackground("#EFF5F8")
).padding(4)));
```

- Use `text(value).justify()` for a whole block. Inside `rich()`, start a paragraph with `paragraph(style().justify())` or `paragraph(value, style().right())`. Alignment applies to complete lines. A span can change font and color within that line. Wrapped lines share extra space between words and adjacent CJK letters. Final lines, explicit breaks and words without gaps retain natural spacing.
- Use `flow(gap, ...)` to paginate related blocks, `stack(gap, ...)` to move them together and `pageBreak()` for a deliberate break on a fixed page. A styled fragment now retains its padding and inherited typography in the page body.
- Repeated `.style(...)` calls now merge in order. Later properties win. Use a single call with the final style to replace all earlier inline choices.

## Build and use

From the repository root, use Maven 3.9 with a full JDK, for example JDK 21. The build compiles with `--release 8`. The runtime needs Java desktop and XML support, and works headlessly. Maven downloads build plugins. Production and test sources use only JDK APIs.

```sh
mvn clean install
```

This runs the checks, including a loopback HTTP request, writes examples to `target/examples` and installs the snapshot locally. In a consuming project on the same machine, add this dependency. No public artifact repository is required for this local installation.

```xml
<dependency>
  <groupId>io.github.doc-weave-kit</groupId>
  <artifactId>pdfweave</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## First report

```java
import io.github.docweavekit.pdf.*;
import static io.github.docweavekit.pdf.Blocks.*;
import java.io.IOException;
import java.nio.file.Paths;

public class Review {
    static Component metric(String label, String value) {
        return () -> stack(4, text(label), text(value).role("value")).role("card");
    }

    public static void main(String[] args) throws IOException {
        try (PdfWeave pdf = PdfWeave.open(Paths.get("review.pdf"))) {
            pdf.property("Title", "Delivery review")
               .theme(Theme.theme()
                   .role("card", PdfStyle.style().background("#eaf6f2").set("padding","12"))
                   .role("value", PdfStyle.style().size(22).bold(true)));
            pdf.page(Page.auto(520).gap(16).anchor("summary")
                .add(columns(12, metric("On time", "96%"), metric("Target", "95%")),
                     rich().jump("Open the ledger", "ledger")));
            pdf.page(Page.a4().anchor("ledger")
                .header(n -> rich().jump("Back to summary", "summary"))
                .footer(n -> text("Dispatch   /   " + n))
                .add(table(2, 1).header("Region", "Requests")
                     .row("North", "125").row("South", "175")));
        }
    }
}
```

For a servlet, set the response headers before opening the writer. The caller owns the stream. Closing `PdfWeave` writes the final PDF index and flushes the stream.

```java
response.setContentType("application/pdf");
response.setHeader("Content-Disposition", "inline; filename=\"review.pdf\"");
try (PdfWeave pdf = PdfWeave.open(response.getOutputStream())) {
    pdf.page(Page.a4().add(text("Ready")));
}
```

## Trees and mixed column widths

Trees default to centered nodes sized to their content. Fixed widths include padding. `gap(4)` adds 4 pt between adjacent lines. `offsetY(0.5)` moves the painted content down half a point while preserving the measured baseline and row height.

```java
Tree status = tree(node("Findings",
    node("Within SLA").autoWidth().noWrap().padding(6, 12),
    node("Assign a service owner and set a due date")
        .width(120).wrap(true).padding(6, 10).paddingTop(8)))
    .connector(c -> c.orthogonal().radius(8).width(1.5)
        .color("#08786b").arrow(Connector.Arrow.TRIANGLE).arrowSize(9));

Table detail = table(fixed(80), percent(20), auto())
    .widthPercent(90).center().padding(6).cellPadding(5, 8)
    .header("Service", "Open", "Action")
    .row(cell("North"), cell("12").offsetY(0.5),
         cell(text("Check logs\nRetest").gap(4)));
pdf.page(Page.auto(540).add(status, detail));
```

## Run the examples

| Example | Source | Output |
| --- | --- | --- |
| Tree layout, six connector examples, column sizing, baselines and gaps | [LayoutExamples.java](src/test/java/io/github/docweavekit/pdf/LayoutExamples.java) · [ReportTheme.java](src/test/java/io/github/docweavekit/pdf/ReportTheme.java) | [layout.pdf](examples/output/layout.pdf) |
| Vector and raster comparison, gradients, masks and reuse | [SvgComparison.java](src/test/java/io/github/docweavekit/pdf/SvgComparison.java) · [harbor.svg](examples/harbor.svg) | [svg-modes.pdf](examples/output/svg-modes.pdf) |
| Full-bleed cover, dashboard, clickable contents, three departments | [AnnualReport.java](src/test/java/io/github/docweavekit/pdf/AnnualReport.java) · [ReportTheme.java](src/test/java/io/github/docweavekit/pdf/ReportTheme.java) | [annual-report.pdf](examples/output/annual-report.pdf) |
| Lazy rows, merged headers, page numbers | [Examples.ledger](src/test/java/io/github/docweavekit/pdf/Examples.java) | [ledger.pdf](examples/output/ledger.pdf) |
| Table edges form a tree, SVG uses a gradient, shadow and references | [Examples.tree](src/test/java/io/github/docweavekit/pdf/Examples.java) · [badge.svg](examples/badge.svg) | [branches.pdf](examples/output/branches.pdf) |
| Rich links, PDF, Excel and ZIP attachments | [Examples.attachments](src/test/java/io/github/docweavekit/pdf/Examples.java) | [attachments.pdf](examples/output/attachments.pdf) |
| Local HTTP endpoint | [HttpExample.java](src/test/java/io/github/docweavekit/pdf/HttpExample.java) | [Local report](http://127.0.0.1:8080/report) while running |
| 100,000 rows from an iterator | [LargeTable.java](src/test/java/io/github/docweavekit/pdf/LargeTable.java) | `target/large.pdf` |

```sh
mvn test
java -cp target/classes:target/test-classes io.github.docweavekit.pdf.LayoutExamples
java -Xmx64m -cp target/classes:target/test-classes io.github.docweavekit.pdf.LargeTable
java -cp target/classes:target/test-classes io.github.docweavekit.pdf.HttpExample
```

Use `;` between classpath entries on Windows. The HTTP example runs until stopped. Download the attachment example and open it in a desktop viewer to try the actions.

## Design limits

- Each `page(...)` writes completed physical pages immediately. The PDF becomes complete on `close()`. Physical page references, glyph maps, destinations and cross-reference offsets grow with the document.
- Put a lazy table in `Page.add` or a flow on a fixed page. Keep column groups, nested tables, individual paragraphs and rowspan groups small. These are measured in memory. A row group that cannot fit an empty page raises an error.
- Use a registered font for Chinese. SVG defaults to vector PDF forms. Call `svg(file).rasterize(2)` to request a bitmap. See [supported SVG features](docs/API.md#svg).
- PDF attachments use `GoToE`. Excel and ZIP use file annotations. The reader controls opening or saving, and may block either. There are no launch actions or embedded scripts.

See [API details and failure modes](docs/API.md) and [contributor guidance](docs/AI-GUIDE.md).

## Composition and cancellation

Existing method-based layouts can keep their page and table code. Register Java Theme values and use `role("name")` or inline `style(PdfStyle)`. External report stylesheets are removed. SVG retains its own internal styling.

```java
java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
PdfStats result = PdfWeave.write(java.nio.file.Paths.get("status.pdf"), pdf -> {
    pdf.cancellationCheck(() -> {
        if (stop.get()) throw new java.util.concurrent.CancellationException();
    });
    pdf.page(Page.a4().add(
        canvas(36, d -> d.fill(new java.awt.geom.Ellipse2D.Double(0,0,24,24), java.awt.Color.BLUE)),
        list(text("Prepare"), text("Review")).numbered(),
        each(java.util.Arrays.asList("East","West"), name -> text(name))));
});
```

- Use `fragment`, `when(test, () -> component)` and `each` directly in the page body to stream child blocks. Inside an atomic container, all children must fit together. Supply a fresh source for each rendering. Headers and footers run per physical page. Use totalPages() for fixed-width totals resolved on close. Layout callbacks cannot use the final count.
- Use `table(columnsOf(fixed(80), enabled ? percent(30) : null, auto()))` or `columnsOf(items, item -> ...)`. Null column definitions are omitted. Match the resulting cell count in every row.
- `list(...)` accepts nested components, one-based `numbered(i -> i + ")")`, or vector `bullet(PdfList.Bullet.STAR)`, TRIANGLE and DOT. Size controls marker diameter independently of row height. Gutter, gap, color and offset control placement. Reserve enough gutter for wide labels.
- `canvas(height, painter)` supplies a temporary Drawing with local top-left coordinates in points. Use fill and stroke with Java2D shapes, text, image, clip and transform. Scoped operations restore graphics state. The callback runs during painting. It must not retain the drawing.
- One writer per thread and job. The caller's Runnable decides when to throw. No implicit interrupt checks. `progress(stats -> ...)` samples pages and finalization. Read `stats()` after closing for page, component, resource, output byte and timing data. `debug(true)` marks wrapped components, padding and available baselines.
- Use `PdfWeave.write(path, report)` to cover exceptions in your own callback. With manual open, call `abort()` before closing if application code fails outside the writer. Path publication uses a sibling stage, a last check, then atomic replacement where available and regular replacement otherwise. Caller streams stay open, and incomplete bytes must be discarded. Cancellation cannot interrupt arbitrary blocking callbacks or native decoders. Stop new jobs, signal each active job and wait up to a caller-defined deadline.

## License

This project is licensed under the [Apache License 2.0](LICENSE). Third-party components retain their respective licenses.
