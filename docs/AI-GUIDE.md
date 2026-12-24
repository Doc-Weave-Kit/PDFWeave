# AI guide for PdfWeave

[Home](../README.md) · [简体中文](AI-GUIDE.zh-CN.md) · [API reference](API.md) · [Layout, image fitting and table pagination](LAYOUT.md)

## Generate a report

1. Use `io.github.docweavekit.pdf.*` and `import static io.github.docweavekit.pdf.Blocks.*;`. Core public types include `PdfWeave`, `Page`, `PageStyle`, `PageContext`, `Component`, `Table`, `DataTable`, `DataColumn`, `Column`, `Tree`, `Connector`, `Padded` and the nested types of `Blocks`. Check [AnnualReport.java](../src/test/java/io/github/docweavekit/pdf/AnnualReport.java) before inventing helper methods.
2. Use try-with-resources. Register fonts, styles and attachments before the first page using them. Leave a supplied stream open. For an HTTP endpoint set the MIME type and content disposition first, then pass the response stream directly.
3. Extract repeatable layout into Java functions returning `Component`. Capture ordinary parameters. Keep content, page dimensions and conditional branches in Java. Use the [ReportTheme.java](../src/test/java/io/github/docweavekit/pdf/ReportTheme.java) for shared appearance.
4. Use `Page.auto(width)` for summaries. Share defaults via `pdf.pageStyle(PageStyle.pageStyle().margin(24).gap(8).header(...).footer(...))`. Use `Page.a4().fullBleed().cover(image(path), Fit.COVER)` for a cover or `noHeaderFooter()` to keep margins. Use `onPage` for physical page overrides. Section `lastPage` can only change reserved regions. Keep charts proportional with `.size(w,h).contain()`. [PageControlReport.java](../src/test/java/io/github/docweavekit/pdf/PageControlReport.java)
5. For a cursor use `Page.a4().add(table(...).rows(cursor, row -> cells(...)))`. Close the cursor outside the render call. Never collect it just to count pages. Stacks and columns are atomic. Use flow for pagination. Keep spans within one physical page and omit occupied columns in the next row.
6. Use stable `anchor` and `jump` names for navigation. Avoid hardcoding numbers that change with pagination. Check that every link resolves on close. Use `attachment` for embedded files and `link` for HTTP(S).
7. Register fonts for all non-WinAnsi runs and use explicit classes for multilingual text. Supply fonts licensed for embedding. Test the actual strings for missing glyphs. Use `svg(file)` or `svg(xml)` for PDF vectors. Use `.rasterize(scale)` only when explicitly requested or needed for filter fidelity. Reuse the same picture for repeated icons. SVG text uses installed fonts and becomes outlines.

8. Use `tree(node(...))` for branches. Follow [LayoutExamples.java](../src/test/java/io/github/docweavekit/pdf/LayoutExamples.java) for tree, outgoing and incoming styles. Keep each tree on one page. Check that equal widths satisfy every node constraint.
9. Subtract table padding before computing percentage and fixed columns, then assign the remainder to at most one `auto()` column. Use `offsetY` for optical alignment and `runOffset` for one rich-text run. Use `gap` for extra space between lines.

## Maintain the library

| Concern | Code | Invariant |
| --- | --- | --- |
| PDF objects | `PdfOutput`, `PdfWeave`, `Canvas` | Reserve once, serialize once. Count bytes. Use Unicode strings for user text and validated names for dictionary keys. Never seek or close a caller-owned stream. |
| Layout | `Blocks`, `Box`, `Flow`, `Page` | Measure with the same font and width used for painting. Use top-left coordinates until the canvas converts them. Every pagination loop must consume data, emit content or fail. |
| Trees | `Tree`, `TreeLayout`, `TreeEdges`, `Connector` | Build each node component once. Transform link rectangles with the tree. Check directions, baselines and page breaks in `LayoutChecks`. |
| Tables | `Table`, `DataTable`, `DataColumn`, `Column` | Respect occupied slots, independent header boundaries, grouped rowspans, lazy iteration and page-specific remaining height. |
| Text | `Fonts`, `Styles` | Keep Unicode mappings synchronized with glyph widths and IDs. Preserve registration order and final inline overrides. |
| SVG | `Svg`, `SvgStyle`, `SvgPath`, `SvgLayer`, `SvgPdf`, `SvgRaster` | Keep XML external access disabled. Resolve same-document IDs only. Bound recursion and raster size. |

Use only JDK APIs in production, examples and tests. Preserve Java 8 compatibility. Do not add PDF, graphics, Sass, XML or test libraries. Keep classes in `src/main` free of servlet APIs and sample data. Keep any third-party fonts out of the repository.

## Verification

```sh
mvn clean verify
java -Xmx64m -cp target/classes:target/test-classes io.github.docweavekit.pdf.LargeTable
```

For optional font coverage set `PDFWEAVE_TTF` to a Latin TrueType file, `PDFWEAVE_TTC` to a collection with simplified Chinese coverage and `PDFWEAVE_FACE` to its zero-based index before running Maven. [Checks.java](../src/test/java/io/github/docweavekit/pdf/Checks.java) validates xref offsets, page structure, links, attachments, invalid input, styles, SVG pixels, images, pagination and a loopback HTTP response.

For rendering changes inspect the first and last page, any page break, the dashboard and the department totals. Test copying multilingual text. Compare the attachment payloads against the originals. Verify viewer behavior separately from PDF structure. Run `pdfimages -list target/examples/svg-modes.pdf` when Poppler is available. Only the second page should list images. Compare both modes at high zoom. Update the six checked-in PDFs in `examples/output` and the page-two preview if the sample changes. Keep both language versions of the README, API reference and this guide aligned.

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

## Shared styles and custom drawing

Statically import `PdfStyle.style` and `Blocks.canvas`. Keep immutable constants in [ReportTheme.java](../src/test/java/io/github/docweavekit/pdf/ReportTheme.java) and open each document separately. See [CanvasReport.java](../src/test/java/io/github/docweavekit/pdf/CanvasReport.java) for a vector chart and styled table.

- `derive()` is optional. Each setter returns a new style. `derive(other)` overlays specified properties. Use `bold()`, `italic()`, `wrap()` or their boolean forms, plus `noWrap()`, `left()`, `center()` and `right()`. Apply styles to blocks, `cell("Name").style(HEADER)` and `rich().span("Name", BASE)`.
- `BASE.font("Helvetica","Han")` selects the first face covering each code point. Register every non-built-in alias in each document. Commas separate aliases. Missing coverage is an error. Measurement, wrapping and painting use the same selection.
- `fontSize(11)` equals `size(11)`. Use `fontSize("14px")`, `Page.fixed("210mm","297mm")`, `table(fixed("32mm"),auto()).width("90%")` or a length on pictures and tree nodes. Use `points("4mm")` for any point-based method. **Migration** — 1px now means 0.75pt. Replace old px suffixes with pt to keep their prior dimensions.
- `canvas(height, painter)` fills available width. `canvas("80mm","30mm", painter)` fixes the outer width and content height. Horizontal padding reduces drawing width. A canvas stays on one page. Oversized blocks fail. Overflow is visible unless you call `.clip()` to restrict paint to the content area.
- Drawing uses local points from top left, increasing right and down. Use `width`, `height`, `line`, `fillRect`, `strokeRect`, `fillRoundRect`, `fillCircle`, `strokeCircle`, `text`, `image` or Java2D shapes. `measureText(text, style)` returns the widest unwrapped line without padding. Scoped `translate`, `scale`, `rotate(degrees,x,y,body)` and `clip` restore graphics state. Positive angles rotate clockwise. Drawing expires when the painter returns.

Follow [FlowReport.java](../src/test/java/io/github/docweavekit/pdf/FlowReport.java) for flow, paragraph justification, typed columns and streaming attachments. Use paragraph-level `justify()` and `keepWithNext()` on headings. Later styles override matching properties.

## Rows and report diagnostics

```java
// import static io.github.docweavekit.pdf.Blocks.*;
row(
    text("Regional sales").flex(1),
    text("Q4").width("25%").right()
).gap(10).alignItems(AlignItems.CENTER);
```

Use `row` for natural-width labels and `columns` for equally sized or weighted columns. Both accept fixed and percentage slots, flexible widths, alignment and explicit gaps. [ReportOptions.java](../src/test/java/io/github/docweavekit/pdf/ReportOptions.java) generates a regular PDF, a PDF with layout guides and a separate JSON trace. It also demonstrates conditional number formatting, a table footer and ellipsis.

Before release, run [visual checks](../tools/README.md). Keep columns for weighted grids, use row for labels and flex items. Avoid collecting a cursor twice. Use maxLines for summaries and explicitly request `.overflow(Overflow.CLIP)` for intentional clipping. Check footer placement with empty input.

## Layout verification

Run LayoutGuideReport for Wrap, Grid, flex constraints, fitting and table tails. Run SymbolReport for all three compatible symbol sets. Preserve resource licenses and mappings. For manual javac builds, copy src/main/resources to the runtime classpath. Responsive factories must tolerate a new call at a changed width.

## Component generation rules

Read [the component contract](COMPONENTS.md) and [RoadmapChecks](../src/test/java/io/github/docweavekit/pdf/RoadmapChecks.java). Prefer `card(code(source).language(Language.JAVA).lineNumbers()).macos().title("Main.java").radius(10).shadow().allowSplit().repeatHeader()` for a long listing. Use `PdfStyle.style().underline(u -> u.dotted())` for shared text. Use `radiusTop(8)` for a header table. Default shadows are vector masks, Gaussian is explicit. Select explicit diff rows and a fresh lexer per scan. In repeatable bands and layout callbacks use only deterministic components with fresh inputs. Never collect an iterator for navigation. For front matter pass the same Heading objects to toc and the body, then close the writer before reading bytes. Run Checks and tools/check_components.py.
