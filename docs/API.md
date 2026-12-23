# PdfWeave API reference

[Home](../README.md) · [简体中文](API.zh-CN.md) · [AI guide](AI-GUIDE.md)

[Document](#document) · [Components](#components) · [Pages](#pages) · [Text and links](#text-and-links) · [Tables](#tables) · [SCSS](#scss) · [Fonts](#fonts) · [Images](#images) · [SVG](#svg) · [Attachments](#attachments) · [Streaming](#streaming)

All examples assume the imports below. Lengths are PDF points, 72 per inch. Coordinates start at the top left and increase to the right and down. Builders are mutable. Configure them before rendering and use one writer per request.

```java
import io.github.docweavekit.pdf.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Blocks.Side.*;
import java.nio.file.*;
```

## Document

| Call | Behavior |
| --- | --- |
| `PdfWeave.open(Path file)` | Creates or truncates the file. Create parent directories first. Owns a buffered stream. |
| `PdfWeave.open(OutputStream out)` | Starts a PDF at the current output position. Use an empty stream. Flushes at close and leaves the stream open. |
| `property(String key, String value)` | Writes a Unicode string to the PDF Info dictionary. Standard keys include `Title`, `Author`, `Subject`, `Keywords` and `Creator`. Custom keys must match `[A-Za-z][A-Za-z0-9_-]{0,79}`. Last write wins. |
| `scss(Path)`, `scss(String source)` | Adds UTF-8 external rules or source text. Rules affect subsequent pages. |
| `font(String alias, Path file[, int faceIndex])` | Registers a unique face. Collection indexes start at zero. |
| `attach(Path)`, `attach(String filename, byte[] data)` | Embeds the file under a unique basename. Register before linking. |
| `page(Page section)` | Renders immediately. Returns the document for chaining. A fixed section may generate many pages. |
| `pageCount()` | Returns the number of physical pages written so far, including the cover. |
| `close()` | Required once, safe to call again. Resolves forward links, writes fonts, trees, metadata, xref and trailer. Requires at least one page. |

```java
try (PdfWeave pdf = PdfWeave.open(Paths.get("daily.pdf"))) {
    pdf.property("Title", "Daily dispatch").property("CostCenter", "EU-14")
       .scss(Paths.get("examples/report.scss"))
       .page(Page.auto(450).add(text("Summary").css("title")));
}
```

## Components

`Component` is a functional interface with `Blocks.Block<?> render()`. Pass data as ordinary Java arguments. Return a block directly or use a lambda to construct a fresh tree. Blocks implement `Component` themselves. The layout engine calls the component when it needs its block. There is no XML layout, DOM reconciliation or retained state between pages.

```java
static Component tile(String team, int count) {
    return () -> stack(5, text(team).css("label"), text(Integer.toString(count))
        .css("number")).css("panel");
}

static Component dashboard() {
    return () -> stack(16,
        columns(new double[]{2, 1}, 12, tile("North", 80), tile("West", 40)),
        columns(10, tile("A", 12), tile("B", 13), tile("C", 15)),
        table(2, 1).header("All teams", "Total").row("Requests", "120"));
}
```

| Factory | Measurement |
| --- | --- |
| `stack(double gap, Component... children)` | Vertical group, sum of child heights plus gaps. |
| `columns(double gap, Component... children)` | Equal widths, top aligned, height of the tallest child. The next body block spans the available width. |
| `columns(double[] weights, double gap, Component... children)` | Subtracts gutters first and divides remaining width by positive weights. Supply one weight per child. |
| `space(double height)` | Explicit vertical space. Page and group gaps still apply. |
| `block.css(String classes)` | Replaces the space-separated class list. Pass `"panel dark"` without dots. Applies to text, groups, space, pictures and tables. |

Groups are atomic. For automatic pagination, put long text and tables directly in `Page.add`. Use multiple sections for magazine-style columns that continue on another page.

## Pages

| Call | Details |
| --- | --- |
| `Page.a4()` | Portrait 595.28 × 841.89 pt. Use `fixed` with reversed dimensions for landscape. |
| `Page.fixed(double width, double height)` | Paginates the body. The page limit per axis is 14,400 pt. |
| `Page.auto(double width)` | One page sized to its content, including margins, header and footer. Oversized content raises an error. |
| `margin(double)`, `gap(double)` | Uniform margins default to 32 and vertical spacing to 8. Both accept zero. |
| `add(Component...)` | Appends components in reading order. Repeated calls append more. |
| `css(String classes)` | Sets the page selector context. Page background and inherited typography apply. Set geometry via page methods. |
| `anchor(String name)` | Names the first physical page in this section. Names are case-sensitive and unique. The `@` prefix is reserved. |
| `header(IntFunction<Component>)`, `footer(IntFunction<Component>)` | Evaluated per physical page with a one-based document page number. The returned component is measured and space is reserved. Omit either to hide it. |
| `cover(Blocks.Picture)` | Scales an image uniformly to cover the media box. Excess is cropped at the center. It does not create body height. |
| `at(double x, double y, double width, Component)` | Draws over the body, relative to the physical page. Later overlays paint on top. Includes overlay extent in auto height but does not push body content down. |

```java
pdf.page(Page.fixed(612, 792).cover(image(Paths.get("cover.jpg")))
    .at(42, 96, 480, text("Operations").css("title")));
pdf.page(Page.a4().anchor("detail")
    .header(n -> text("Operations / EU"))
    .footer(n -> columns(10, rich().page("Cover", 1), text("Page " + (n - 1)).css("right")))
    .add(text("Results")));
```

The callback can offset page numbers or use a custom format. Total pages are unknown during streaming. Precompute a total separately if a printed total is required. A cover or overlay repeats on continuation pages of its own section.

## Text and links

`text(String)` creates a text block with an initial run. `rich()` starts empty. Both return `Blocks.Text`. Each call appends a run and returns the same builder.

| Method | Effect |
| --- | --- |
| `add(String)` | Plain text, with newlines preserved and tabs expanded to four spaces. |
| `span(String value, String classes)` | Uses the `span` selector and class list. |
| `bold(String)` | Adds a `span.bold` run. |
| `link(String label, String url)` | Absolute HTTP or HTTPS URI with a host. |
| `jump(String label, String name)` | Named destination in this document. Forward references work. |
| `page(String label, int pageNumber)` | One-based physical page. Prefer named destinations if page counts vary. |
| `attachment(String label, String filename)` | Refers to a previously embedded file. |

```java
pdf.page(Page.auto(400).anchor("index").add(
    rich().bold("01  ").jump("Detail", "detail").add("  /  ")
          .link("Source", "https://example.org/")));
pdf.page(Page.auto(560).anchor("detail").add(rich().jump("Contents", "index")));
```

Text wraps at spaces, hyphens and CJK characters, with code-point splitting for long words. Each wrapped link segment has its own annotation. A fixed-page paragraph can split between lines. Complex shaping, bidirectional layout, grapheme-aware breaking and automatic font fallback are outside this version.

## Tables

`table(double... weights)` creates a full-width grid. Weights are proportions. `table(2, 1, 1)` gives the first column half of the usable width.

```java
Table t = table(2, 1, 1).css("ledger").repeatHeader(true)
    .header(cell("Team").rowspan(2), cell("Requests").colspan(2))
    .header("Closed", "Open")
    .row(cell("Service"), cell("30"), cell("2").background("#ffead7"))
    .row(cell("Total").colspan(2), cell("32").border(true, TOP));
pdf.page(Page.a4().add(t));
```

| API | Contract |
| --- | --- |
| `header(String...)`, `header(Cell...)` | Appends a header row. All header rows are measured together. |
| `repeatHeader(boolean)` | Defaults to true. False prints the header only in the first fragment. The first header stays with the first body group. |
| `row(String...)`, `row(Cell...)` | Appends a stored row. Useful for a small fixed report. |
| `rows(Iterable<Cell[]>)` | Reads arrays on demand. Use a fresh iterator per rendering. |
| `rows(Iterable<T>, Function<? super T, Cell[]>)` | Lazily maps application records. The caller owns database cursors and other resources. |
| `cells(String...)` | Constructs a `Blocks.Cell[]` for a mapper. |
| `cell(String)`, `cell(Component)` | Wraps text or a component, including a picture, nested table or stack. |
| `colspan(int)`, `rowspan(int)` | Positive counts including the current column or row. Omit occupied cells in subsequent rows. |
| `Cell.css(String)` | Selects `td` or `th` classes. |
| `background(String)` | Overrides just the cell fill. `transparent` clears it. |
| `border(boolean, Side...)` | Overrides the selected edges. Omit sides to set all. Later calls override earlier calls on the same side. |

```java
Table rows = table(2, 1).header("Team", "Count")
    .rows(java.util.Arrays.asList("A", "B"), team -> cells(team, "100"));
Blocks.Cell fork = cell("").border(false).border(true, TOP, LEFT, RIGHT);
```

Use `TOP`, `RIGHT`, `BOTTOM`, `LEFT`. A visible neighbor can still draw its side of a shared edge. For a tree start with borderless cells, then turn on only the connecting edges. There is no free-form inline style string. See [the tree](../src/test/java/io/github/docweavekit/pdf/Examples.java).

A group ends when all outstanding rowspans close. Header and body spans are independent. Overlap, incomplete rows, unfinished spans and oversized groups throw exceptions. A nested table is measured as a whole. Direct body tables on fixed pages keep the current fragment, header and incoming group in memory.

## SCSS

Load UTF-8 files with `scss(Paths.get("report.scss"))`. The string overload takes source. Variables are global to the document and expand when read. Define them before use. Supports block comments, line comments, comma lists, nested descendant selectors, `&`, universal selectors, element names and multiple classes. Classes take precedence over element names. Equal specificity uses later source order, then cell overrides apply.

```scss
$rule: #cad9d7;
.ledger {
  td, th { padding: 6 8; border: 0.5 solid $rule; }
  th { background-color: #10334a; color: white; }
  td {
    &.total { font-weight: bold; text-align: right; }
    &.branch { border-style: none; border-top-style: solid; }
  }
}
```

| Selectors | Scope |
| --- | --- |
| `page` | Background and inherited type settings |
| `stack`, `columns`, `space`, `image`, `table`, `text` | Block box and text settings |
| `tr` | Parent context for inherited text settings |
| `th`, `td` | Header or body box. Contains a component, usually `text`. Default padding 5. |
| `span`, `span.bold`, `span.link` | Runs within text. Use font, text color and background properties. |

| Property | Values |
| --- | --- |
| `font-family` | One registered alias, default Helvetica |
| `font-size`, `line-height` | Positive point size, default 11. Positive unitless line multiplier, default 1.35. |
| `font-weight`, `font-style` | normal, bold or 100 through 900 in hundreds, with 600 and up bold. normal or italic. |
| `text-align`, `vertical-align` | left, center, right. top, middle, bottom within spare box height. |
| `color`, `background`, `background-color` | `#RGB`, `#RRGGBB`, black, white, gray, grey, red, green, blue, yellow, orange. Fills also support none and transparent. |
| `padding`, `padding-{side}`, `min-height` | One to four padding lengths in CSS order or a single edge. Minimum outer height includes padding. |
| `border`, `border-{side}` | Solid shorthand such as `1 solid #008877` or `none`. Border lines sit on the box boundary. |
| `border-style`, `border-color`, `border-width` | Single value, also `border-left-color` and other sides. Styles are solid, none and hidden. Color alone leaves an initially hidden border hidden. |

Bare lengths, `pt` and `px` have the same numeric scale. This parser does not compile general Sass. Imports, mixins, functions, arithmetic, CSS layout, pseudo-selectors and media queries are unsupported. Use Java for conditional layout.

## Fonts

```java
pdf.font("Body", Paths.get("Body-Regular.ttf"))
   .font("Body-Bold", Paths.get("Body-Bold.ttf"))
   .font("Han", Paths.get("NotoSansCJK-Regular.ttc"), 2)
   .scss("page { font-family: Body; } span.han { font-family: Han; }");
pdf.page(Page.auto(520).add(rich().bold("Trend  ").span("月度趋势", "han")));
```

Use your own licensed fonts. Face index 2 is an example for a specific collection. Verify the order of your file. TrueType outlines use an embedded full face, CID-to-glyph map and Unicode map. TTC collections are unpacked at the selected index. JDK-readable OpenType CFF faces use PDF Type 3 outlines for used glyphs with Unicode mapping. Built-in Helvetica uses WinAnsi and is not embedded.

Register related faces with `-Bold`, `-Oblique` or `-BoldOblique` suffixes. A missing variant uses the base alias. A missing character raises an error. No synthetic bold, automatic language detection, variable-axis control or color emoji. Full TrueType embedding can increase file size.

## Images

| Factory or method | Behavior |
| --- | --- |
| `image(Path)`, `image(byte[])`, `image(BufferedImage)` | Reads through ImageIO or accepts an existing raster. PNG, JPEG, BMP and the first GIF frame are covered. Transparent pixels use a PDF soft mask. |
| `svg(Path)`, `svg(String xml)` | UTF-8 file or markup. Produces a reusable vector PDF form by default. |
| `svg(Path, double scale)`, `svg(String xml, double scale)` | Explicit bitmap mode. Scale is pixels per SVG viewport unit. |
| `Picture.rasterize()`, `Picture.rasterize(double scale)` | Converts this SVG builder once to a bitmap at 2× or the requested scale, preserving display dimensions and classes. Calling on a bitmap throws IllegalStateException. |
| `Picture.width(double)` | Sets display width and preserves aspect ratio. |
| `Picture.size(double width, double height)` | Sets an explicit aspect ratio. Both dimensions shrink together if wider than the available space. |

A picture fills the available width by default. Reuse the same immutable image instance for repeated graphics. Decoded images are written as compressed RGB, so JPEG bytes are not passed through unchanged.

## SVG

```java
Path file = Paths.get("examples/harbor.svg");
Blocks.Picture vector = svg(file).width(240);
Blocks.Picture bitmap = svg(file).rasterize(3).width(240);
pdf.page(Page.auto(540).margin(20).add(columns(20, vector, bitmap)));
```

The default creates a PDF Form XObject. Reuse the same Picture in the body, a table and the cover to share a single resource. Filters do not automatically rasterize the whole SVG. Embedded source bitmaps remain bitmaps. Both renderers share geometry, styles and glyph outlines.

The explicit calls `svg(xml, 2)` and `svg(xml).rasterize()` are equivalent. Scale controls source pixel density. Width and size control placement in PDF points. For a 500 × 200 viewport, `rasterize(3).width(240)` creates 1500 × 600 pixels displayed at 240 × 96 pt. Builders are mutable, so create two instances for a comparison.

The [two-page example](../examples/output/svg-modes.pdf) uses [harbor.svg](../examples/harbor.svg) and [badge.svg](../examples/badge.svg). Compare the dashed route, lettering and shadow at high zoom. Page one is vector and page two is a 1× raster. [Source](../src/test/java/io/github/docweavekit/pdf/SvgComparison.java)

| Area | Supported subset |
| --- | --- |
| Viewport and geometry | Nested svg, viewBox, preserveAspectRatio alignment, meet, slice, none, percentage geometry, g, rect, circle, ellipse, line, polygon, polyline and path |
| Paths and transforms | Absolute and relative M L H V C S Q T A Z, including compact arc flags. translate, scale, rotate, matrix, skewX and skewY |
| References and markers | defs, symbol, use, href, xlink:href, marker-start/mid/end, auto and auto-start-reverse. References must use local IDs. |
| Styling | Internal CSS and inline declarations, element, ID, compound class, descendant and child selectors, specificity, inherit, currentColor, HEX, RGB(A), HSL(A) and common named colors. Separate from report SCSS. |
| Paint | Fill, stroke, evenodd, caps, joins, dashes and offsets, non-scaling strokes, group opacity and simple tiled patterns |
| Gradients | Linear and focal radial gradients, multiple stops, stop opacity, linked gradients, gradientTransform, object bounds and user space. Linear gradients also support repeat and reflect. |
| Compositing | clipPath, luminance and alpha masks, PDF transparency groups and soft masks. Inlined base64 PNG, JPEG, GIF and BMP data. |
| Text | text, simple tspan, baselines, anchors, bold, italic and tracking. Outlines use fonts visible to the JDK. SVG text is not searchable. Use a separate PDF text component for copyable labels. |
| Shadows and blur | feDropShadow, CSS drop-shadow and blur, simplified offset and blur combinations. Vector mode approximates soft edges with translucent contours. Plain vector blur uses the first paint as an approximation. Bitmap mode uses separable Gaussian convolution with sigma capped at 32 output pixels. |

Complex filter graphs, multicolor blur, exact filter regions, rich text layout and some CSS properties may differ from browser rendering. Selecting raster mode does not add unsupported syntax. Scripts, animations, external assets and stylesheet imports are not executed. Unknown attributes may be ignored and unknown drawing elements usually raise errors. Use trusted assets and limit input sizes. A single raster is limited to 16 million pixels, isolated surfaces to 8 million pixels adjusted for nesting, and each pattern to 4,096 tiles. Vector viewports are independent of bitmap pixel limits.

## Attachments

```java
pdf.attach(Paths.get("appendix.pdf")).attach(Paths.get("data.xlsx"));
pdf.page(Page.auto(480).add(rich()
    .attachment("Appendix", "appendix.pdf").add("   ")
    .attachment("Spreadsheet", "data.xlsx")));
```

A `.pdf` link targets page one using `GoToE`. Other extensions use a `FileAttachment` annotation over the label. Both are also registered in the embedded-files name tree. Open or save from the reader's attachments panel if inline actions are unavailable. Reader settings, installed applications and enterprise policies govern the result. Never assume click-to-launch for Excel or ZIP. See [Adobe's attachment guidance](https://helpx.adobe.com/acrobat/desktop/edit-documents/use-links-and-attachments/open-attachment.html).

## Streaming

```java
response.setContentType("application/pdf");
response.setHeader("Content-Disposition", "attachment; filename=\"report.pdf\"");
try (PdfWeave pdf = PdfWeave.open(response.getOutputStream())) {
    pdf.page(Page.a4().add(table(1, 1).header("Item", "Count").row("A", "20")));
}
```

A non-seekable stream works. Output is sequential, with a classic xref at close, and is not linearized for progressive viewing. No content length is required. File and servlet buffering may delay visible bytes. Once sent, earlier bytes cannot be rolled back.

Memory includes current page operations, measured blocks, one paragraph's lines, active row groups, image buffers, fonts, attachment input during compression, object offsets, page IDs and named destinations. Avoid prebuilding millions of `row` calls. See [LargeTable.java](../src/test/java/io/github/docweavekit/pdf/LargeTable.java). Classic xref offsets are limited to ten digits.

Invalid dimensions, grids, links or unsupported inputs can throw `IllegalArgumentException`. File access and closing may throw `IOException`. Stream writes may throw `UncheckedIOException`. Discard partial output after any error. Use a temporary file and rename after successful close when publishing must be atomic. A closed writer cannot be reused.
