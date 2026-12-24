# PdfWeave API reference

[Home](../README.md) · [简体中文](API.zh-CN.md) · [AI guide](AI-GUIDE.md) · [Layout, image fitting and table pagination](LAYOUT.md)

[Document](#document) · [Components](#components) · [Pages](#pages) · [Text and links](#text-and-links) · [Trees](#trees) · [Tables](#tables) · [Theme](#theme) · [Fonts](#fonts) · [Images](#images) · [SVG](#svg) · [Attachments](#attachments) · [Streaming](#streaming)

All examples assume the imports below. Lengths are PDF points, 72 per inch. Coordinates start at the top left and increase to the right and down. Builders are mutable. Configure them before rendering and use one writer per request.

```java
import io.github.docweavekit.pdf.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Blocks.Side.*;
import java.nio.file.*;
```

## Component APIs

[Streaming components](COMPONENTS.md) covers flow bands, sizing, table callbacks, layers, shadows, decorations, Card, Code, lexers, outlines and fixed page references. These APIs target Java 8. Existing scalar border radii now clip panel contents by default. Use `.clip(false)` for open corners. Decoration metrics replace the fixed 1.5 pt offset and 0.55 pt stroke. Set `.underline(false)` to retain a link without an underline.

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

## Layout controls

[Layout, image fitting and table pagination](LAYOUT.md) explains these methods with a four-page example and symbol codes.

| Goal | API |
| --- | --- |
| Outer spacing | `margin(t,r,b,l), marginX(v), marginY(v), marginTop/Right/Bottom/Left` |
| Dynamic layout | `wrap(...), grid(n,...), colSpan(n), rowGap(v), columnGap(v), spacer(weight)` |
| Page breaks | `ensureSpace(v), flow(...).pageDecoration(PageDecoration.CONTINUOUS)` |
| Tables | `minRowsOnFirstPage(n), minRowsOnLastPage(n), keepFooterWithRows(n)` |
| Positioning | `Page.at(Area.BODY, Position.BOTTOM_LEFT, block), overlay(base, center(block))` |
| Responsive | `responsive(ctx -> ctx.width() > 400 ? wide : narrow)` |
| Symbols | `Wingdings.rightArrow(), Wingdings.symbol(set,slot), rich().wingdings(set,slot)` |

## Rows and report diagnostics

```java
// import static io.github.docweavekit.pdf.Blocks.*;
row(
    text("Regional sales").flex(1),
    text("Q4").width("25%").right()
).gap(10).alignItems(AlignItems.CENTER);
```

Use `row` for natural-width labels and `columns` for equally sized or weighted columns. Both accept fixed and percentage slots, flexible widths, alignment and explicit gaps. [ReportOptions.java](../src/test/java/io/github/docweavekit/pdf/ReportOptions.java) generates a regular PDF, a PDF with layout guides and a separate JSON trace. It also demonstrates conditional number formatting, a table footer and ellipsis.

### Sizing and migration

- `row(...)` or `row(gap, ...)` lays out one atomic horizontal line. Unsized text starts at its natural width and can shrink to wrap. Pictures and canvases with a specified width reserve that width. Other unassigned slots share the remainder. `columns` keeps its original equal or weighted defaults.
- Use `.basis(fixed(60))`, `.basis(percent(25))` or `.flex(2)` on a child. Text also accepts `.width(60)` or `.width("25%")` for its horizontal slot. Percentages use the width after subtracting gaps. Flexible slots divide the remaining space by weight. Unsatisfiable widths raise a layout error.
- `alignItems` accepts `AlignItems.START`, `CENTER`, `END`, `BASELINE` or `STRETCH`. For spare width use `justifyContent(JustifyContent.SPACE_BETWEEN)`. Other choices are `START`, `CENTER`, `END` and `SPACE_AROUND`. Flex allocation precedes justification.
- `minWidth`, `maxWidth` and `minHeight` constrain the outer box in points. `fixedHeight` and `maxHeight` opt into atomic measurement. Height overflow fails by default. Choose `overflow(Overflow.CLIP)` for clipping, ELLIPSIS for text or `shrinkToFit(.75)` for scaling. Use ordinary flow for pagination. Conflicting constraints fail.
- Migration: hidden children no longer create stack gaps or list markers. An explicit `space(0)` still counts. Cosmetic fragment styles preserve parent spacing. Wrap a fragment in `flow(0, ...)` for zero gaps. Text wrap now considers adjacent spans, avoids common CJK punctuation breaks where possible and can move the last lines of a kept block to the following page.

### Typography

- Text and PdfStyle support `firstLineIndent`, `hangingIndent` (continuation lines), `letterSpacing`, `wordSpacing` and `paragraphGap` in nonnegative points. `lineHeight(1.4)` is a positive multiplier. Explicit paragraph boundaries add extra space except at the start of a page.
- `text(value).maxLines(2).ellipsis()` fits U+2026 on the last visible line when possible. Without ellipsis the extra lines are dropped. Use `justifyLastLine()` to stretch final lines too. `justifyLimit(3)` caps additional space per gap at 3 pt.
- `rich().strikeThrough("old").underline("new").add(" m").superscript("2")` decorates individual runs. Use `subscript("2")` for subscripts. Use the parameterless methods on Text or PdfStyle for a whole block.

### Table rules

- `column("Amount", Sale::amount).right().styleIf(v -> v < 0, NEGATIVE).render(v -> text(v.toString()))` binds rules to the getter value type. Chain directly from a method reference or lambda, or use a `DataColumn.Getter<T,V>`. Null values become blank cells and skip rules and renderers. A renderer takes precedence over numeric formatting. Without a renderer, Component values still render directly.
- `columnStyle(NUMBER, 1, 3)` uses zero-based physical indices in body and summary rows. The first column owns a spanning cell. The order is theme, section defaults, stripe, columnStyle, individual column or cell styling, then matching typed conditions in declaration order. A component may override inherited typography.
- `footer(cell("Total").colspan(2),cell("42"))` adds a summary after the last data row, once. A footer group can move to a continuation page with the normal header policy. Spans cannot cross sections. With zero records the header remains visible, `empty(text("No records"))` fills a single spanning cell if configured and the footer is omitted.

### Diagnostics and resource lifetime

- `pdf.debug(true)` keeps the standard guides. Select any combination with `pdf.debug(PdfWeave.Debug.BOUNDS, PdfWeave.Debug.CELLS)`. Other flags are PADDING, BASELINE, FONT, FONT_SIZE, WEIGHT, DIMENSIONS, COORDINATES, IDS, OVERFLOW and BREAKS. Debug labels are short ASCII annotations over the drawing. Use the JSON trace for full labels.
- `pdf.debugLayout(path)` before the first page records a UTF-8 sidecar with physical pages, break reasons, parent indices, labels, cell positions, fonts, dimensions and vertical overflow. Geometry uses points from the top left. It retains diagnostic metadata in memory until close. Choose a path separate from the PDF. The two files are published separately.
- `pdf.picture("brand", () -> svg(path)).width(80)` returns an independent unstyled view. The first loader per document key supplies the underlying SVG or bitmap. Apply sizing after loading. References are released on close. Theme indices and fallback glyph caches belong to one writer.

## Shared styles and custom drawing

Statically import `PdfStyle.style` and `Blocks.canvas`. Keep immutable constants in [ReportTheme.java](../src/test/java/io/github/docweavekit/pdf/ReportTheme.java) and open each document separately. See [CanvasReport.java](../src/test/java/io/github/docweavekit/pdf/CanvasReport.java) for a vector chart and styled table.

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

- `derive()` is optional. Each setter returns a new style. `derive(other)` overlays specified properties. Use `bold()`, `italic()`, `wrap()` or their boolean forms, plus `noWrap()`, `left()`, `center()` and `right()`. Apply styles to blocks, `cell("Name").style(HEADER)` and `rich().span("Name", BASE)`.
- `BASE.font("Helvetica","Han")` selects the first face covering each code point. Register every non-built-in alias in each document. Commas separate aliases. Missing coverage is an error. Measurement, wrapping and painting use the same selection.
- `fontSize(11)` equals `size(11)`. Use `fontSize("14px")`, `Page.fixed("210mm","297mm")`, `table(fixed("32mm"),auto()).width("90%")` or a length on pictures and tree nodes. Use `points("4mm")` for any point-based method. **Migration** — 1px now means 0.75pt. Replace old px suffixes with pt to keep their prior dimensions.
- `canvas(height, painter)` fills available width. `canvas("80mm","30mm", painter)` fixes the outer width and content height. Horizontal padding reduces drawing width. A canvas stays on one page. Oversized blocks fail. Overflow is visible unless you call `.clip()` to restrict paint to the content area.
- Drawing uses local points from top left, increasing right and down. Use `width`, `height`, `line`, `fillRect`, `strokeRect`, `fillRoundRect`, `fillCircle`, `strokeCircle`, `text`, `image` or Java2D shapes. `measureText(text, style)` returns the widest unwrapped line without padding. Scoped `translate`, `scale`, `rotate(degrees,x,y,body)` and `clip` restore graphics state. Positive angles rotate clockwise. Drawing expires when the painter returns.

## Paginated sections and paragraph alignment

[FlowReport.java](../src/test/java/io/github/docweavekit/pdf/FlowReport.java) is a runnable two-page example with typed columns and an embedded file.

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

### Layout rules

- A flow reserves its padding and paints its background and borders on every fragment. Nested flows share the same physical page. Columns, stacks, cells, list items, trees and canvases remain atomic. Plain and styled fragments inherit the parent gap. Use an explicit flow to choose the gap.
- `keepTogether()` measures a block as a unit. `keepWithNext()` keeps the final fragment with the first part of the next sibling. Explicit breaks override that request. Leading, repeated and trailing breaks produce no extra pages. Automatic pages and atomic containers reject manual breaks.
- `orphans(n)` sets the minimum lines before a paragraph split, `widows(n)` the minimum after it. Both default to 1. A complete short paragraph can still fit. Impossible constraints fail with an exception. Use `.id("sales")` for readable height errors. Table overflow includes the physical page, one-based body row, header height and required and available space.
- `paragraph(...)` starts a fresh paragraph without inserting an empty line. Its inherited text properties and alignment apply until the next paragraph. The outer text controls padding, decorations, extra line gap and pagination. Use separate text blocks for independent boxes. A paragraph can contain bold runs and links. Justification adjusts both glyph positions and link hit areas.
- `PdfStyle.combine(BASE, EMPHASIS)`, `block.style(BASE, EMPHASIS)`, cell styles and styled spans reuse precompiled property changes. Each resolved cell owns its border strokes.

### Typed columns and attachments

- `table(column(...), ...).rows(records)` returns a regular Table. Call `rows` before Table methods. Getters may return a Component, a value or null (blank). Number patterns use DecimalFormat with Locale.ROOT. Use a getter for other formatting. With no widths, columns divide the table equally. Otherwise one omitted width or explicit `auto()` may take the remainder.
- The table applies `headerStyle` or `bodyStyle` over theme defaults, then `alternateBackground` on even body rows, then column or cell overrides. Striping continues across pages.
- `attach(name, inputStream)` reads without closing the caller's input. `attach(name, out -> exportWorkbook(out))` accepts a producer that may throw IOException. The producer can close the scoped stream. Do not store it or re-enter the writer during the callback. File and producer attachments use chunked compression, with cancellation checks and indirect lengths. Register before creating a link.
- Progress samples include layout time in the active section. Measurements use whole milliseconds. A callback cannot interrupt a blocking data provider.

## Document

| Call | Behavior |
| --- | --- |
| `PdfWeave.open(Path file)` | Stages next to the destination and publishes on successful close. Create the parent directory first. |
| `PdfWeave.open(OutputStream out)` | Starts a PDF at the current output position. Use an empty stream. Flushes at close and leaves the stream open. |
| `property(String key, String value)` | Writes a Unicode string to the PDF Info dictionary. Standard keys include `Title`, `Author`, `Subject`, `Keywords` and `Creator`. Custom keys must match `[A-Za-z][A-Za-z0-9_-]{0,79}`. Last write wins. |
| `theme(Theme)` | Adds Java defaults for subsequent pages. |
| `font(String alias, Path file[, int faceIndex])` | Registers a unique face. Collection indexes start at zero. |
| `attach(Path)`, `attach(String filename, byte[] data)` | Embeds the file under a unique basename. Register before linking. |
| `page(Page section)` | Renders immediately. Returns the document for chaining. A fixed section may generate many pages. |
| `pageCount()` | Returns the number of physical pages written so far, including the cover. |
| `close()` | Required once, safe to call again. Resolves forward links, writes fonts, trees, metadata, xref and trailer. Requires at least one page. |

```java
try (PdfWeave pdf = PdfWeave.open(Paths.get("daily.pdf"))) {
    pdf.property("Title", "Daily dispatch").property("CostCenter", "EU-14")
       .theme(Theme.theme().role("title", PdfStyle.style().size(22).bold(true)))
       .page(Page.auto(450).add(text("Summary").role("title")));
}
```

## Components

`Component` is a functional interface with `Blocks.Block<?> render()`. Pass data as ordinary Java arguments. Return a block directly or use a lambda to construct a fresh tree. Blocks implement `Component` themselves. The layout engine calls the component when it needs its block. There is no XML layout, DOM reconciliation or retained state between pages.

```java
static Component tile(String team, int count) {
    return () -> stack(5, text(team).role("label"), text(Integer.toString(count))
        .role("number")).role("panel");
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
| `block.role(String classes)` | Replaces the space-separated class list. Pass `"panel dark"` without dots. Applies to text, groups, space, pictures, tables and trees. |

Stacks and columns are atomic. Use `Page.add` or `flow` for paginated text and tables. Use multiple sections for magazine-style columns that continue on another page.

## Pages

| Call | Details |
| --- | --- |
| `Page.a4()` | Portrait 595.28 × 841.89 pt. Use `fixed` with reversed dimensions for landscape. |
| `Page.fixed(double width, double height)` | Paginates the body. The page limit per axis is 14,400 pt. |
| `Page.auto(double width)` | One page sized to its content, including margins, header and footer. Oversized content raises an error. |
| `margin(all)`, `margin(vertical, horizontal)`, `margin(top, right, bottom, left)` | Outer insets default to 32 pt. They apply to header, body and footer. Override one edge with `marginTop/Right/Bottom/Left`. |
| `bodyPadding(...)` | Additional body insets, zero by default. Same forms and individual sides as margins. |
| `gap(v)`, `headerGap(v)`, `footerGap(v)` | Body spacing defaults to 8 pt. Header and footer gaps independently follow gap until explicitly set. |
| `noHeader()`, `noFooter()`, `noHeaderFooter()` | Release the disabled region and its spacing. |
| `fullBleed()` | Hide both regions, zero margins, body padding and block gaps, and reset header and footer gaps. |
| `add(Component...)` | Appends components in reading order. Repeated calls append more. |
| `role(String classes)` | Sets the page role. Page background and inherited typography apply. Set geometry via page methods. |
| `anchor(String name)` | Names the first physical page in this section. Names are case-sensitive and unique. The `@` prefix is reserved. |
| `header(IntFunction<Component>)`, `footer(IntFunction<Component>)` | Evaluated per physical page with a one-based document page number. The returned component is measured and space is reserved. Unset values inherit. Returning null or an empty fragment releases the area and gap. |
| `cover(Blocks.Picture)` | Defaults to a centered crop across the full sheet. Override via the picture or `cover(picture, Fit)`. Backgrounds add no body height and preserve inherited headers and footers. |
| `at(double x, double y, double width, Component)` | Draws over the body, relative to the physical page. Later overlays paint on top. Includes overlay extent in auto height but does not push body content down. |

### Precedence and automatic pagination

`PageStyle.pageStyle()` starts an immutable style. Retain the value returned by each change. Calling `pdf.pageStyle(style)` replaces the defaults for subsequent sections. Each `pdf.page(...)` is a section that may span several physical pages. Apply document defaults, then `Page.style(style)`, then direct page settings. Each layer applies ordinary fields first, followed by matching rules in declaration order. Later settings override only the fields or sides they set.

- Margins, body insets, gaps and component `padding` take points or absolute lengths such as `"3mm"`. Use `header(n -> row(...).padding(4, 8))` for inner header spacing. Body padding leaves the header, footer, background and absolute overlays unchanged.
- `firstPage`, `oddPages`, `evenPages` and `onPage(3, ...)` use document numbering. Use `firstSectionPage` for the first page of each section. A predicate such as `onPage(n -> n >= 3, p -> p.marginLeft(28))` selects a range. Rules cannot nest.
- `headerContext`, `footerContext` and `onPageContext` receive a `PageContext`. Both `pageNumber()` and `sectionPageNumber()` start at 1. Covers count. Paper dimensions are `width()` and `height()`. Auto height is zero before layout.
- Each physical page resolves its settings before measuring the body. A width change reflows remaining text and remeasures repeated headers and pending rowspan groups. Data streams advance once. Fixed columns and indivisible components must fit the destination.
- `Page.lastPage(p -> p.noFooter())` only changes what is painted in the final page of this section. Space remains reserved. A replacement must fit the existing region. Margins, gaps and padding cannot change. The original callback runs for measurement and the replacement only runs on the last page. Use `onPage` with a known page number to reclaim space.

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

```java
pdf.page(Page.fixed(612, 792).cover(image(Paths.get("cover.jpg")))
    .at(42, 96, 480, text("Operations").role("title")));
pdf.page(Page.a4().anchor("detail")
    .header(n -> text("Operations / EU"))
    .footer(n -> columns(10, rich().page("Cover", 1), text("Page " + (n - 1)).role("right")))
    .add(text("Results")));
```

The callback can offset page numbers or use a custom format. Use totalPages() for a late-bound printed total. The final count remains unknown to layout callbacks. A cover or overlay repeats on continuation pages of its own section.

## Text and links

`text(String)` creates a text block with an initial run. `rich()` starts empty. Both return `Blocks.Text`. Each call appends a run and returns the same builder.

| Method | Effect |
| --- | --- |
| `add(String)` | Plain text, with newlines preserved and tabs expanded to four spaces. |
| `span(String value, String classes)` | Uses the span role list. |
| `bold(String)` | Adds a `bold` run. |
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

Text wraps at spaces, hyphens and CJK characters, with code-point splitting for long words. Each wrapped link segment has its own annotation. A fixed-page paragraph can split between lines. Complex shaping, bidirectional layout, grapheme-aware breaking and automatic system font discovery are outside this version.

### Line spacing and optical alignment

`gap(points)` adds nonnegative space only between adjacent lines of this paragraph. A fragment with N lines gains `(N - 1) × gap` points. The first baseline measured from the top and the bottom inset of the last line stay unchanged. A single line gains nothing. There is no gap across a page break. `line-height` still defines the line box itself. `wrap(true)` is the default. `noWrap()` or `wrap(false)` keeps explicit newlines but rejects an overlong line.

Text, rich text, pictures (including SVG and covers) and cells accept `offset(x, y)`, `offsetX(x)` and `offsetY(y)`. Positive values move right and down. Each setter replaces the corresponding offset. Use `span(value, classes, x, y)` or `runOffset(x, y)` immediately after adding a run to move only that run. Link targets, underlines and run fills follow the glyphs. A cell offset moves its contents, leaving its border and fill in place. Shifts do not reserve space or change pagination. Large shifts can overlap neighbors.

```java
Blocks.Text label = rich().bold("ABC").runOffset(0, 0.6)
    .span("   12", "amount", 1, -0.5).gap(3);
Blocks.Picture icon = svg(Paths.get("examples/badge.svg")).width(18).offset(-1, 0.5);
```

## Trees

Use [LayoutExamples.java](../src/test/java/io/github/docweavekit/pdf/LayoutExamples.java), [ReportTheme.java](../src/test/java/io/github/docweavekit/pdf/ReportTheme.java) and the [three-page result](../examples/output/layout.pdf) together.

```java
Tree.Node review = node("In review", 42).noWrap()
    .incoming(c -> c.color("#a64223").width(2));
Tree flow = tree(node("Requests", review,
    node(text("Assign a service owner").gap(3)).width(100).padding(6, 9)))
    .direction(Tree.Direction.TOP_DOWN)
    .align(Tree.Align.CENTER).nodeAlign(Tree.Align.CENTER)
    .levelAlign(Tree.LevelAlign.MIDDLE)
    .levelGap(38).siblingGap(16)
    .connector(c -> c.orthogonal().radius(7).width(1.5).color("#08786b")
        .endArrow(a -> a.type(Connector.Arrow.TRIANGLE).length(10).width(9).gap(2)));
```

| API | Meaning |
| --- | --- |
| `tree(root)`, `node(label, children...)` | A tree is a component. Append children with `Node.add(...)`. The overloads accept a label plus a `Number`, or any `Component`. Use `role(classes)` on the tree and individual nodes. |
| `direction(...)` | `TOP_DOWN` (default), `BOTTOM_UP`, `LEFT_RIGHT` or `RIGHT_LEFT`. Text stays upright. |
| `align(...)`, `nodeAlign(...)` | Place the tree within the available width and each node across its subtree respectively. Both default to `CENTER`. `LEFT` and `RIGHT` select the low and high ends of the cross axis for nodes. |
| `levelAlign(...)` | `START`, `MIDDLE` (default) or `END` along the direction of growth within each level. Node content defaults to centered text and middle vertical alignment. |
| `levelGap(pt)`, `siblingGap(pt)` | Defaults are 30 and 16. Levels can expand for arrowheads. |
| `nodeWidth(pt)`, `minNodeHeight(pt)` | Tree-wide defaults. A node can use `width(pt)`, `autoWidth()`, `minWidth(pt)`, `maxWidth(pt)` and `minHeight(pt)`. Width includes padding, which defaults to 8 on all sides. |
| `wrap(boolean)`, `noWrap()` | Set on a tree or a node. Automatic width uses intrinsic content size and shrinks wrappable nodes before computing heights. Fixed width wraps to automatic height. An unbreakable line wider than its box fails. |
| `equalNodeWidth()`, `equalNodeHeight()` | Use one width within all constraints, or the tallest measured height. Incompatible fixed widths are rejected. |
| `fitWidth()` | When minimum widths exceed the available space, proportionally reduce the whole diagram, including links. Without this option the layout fails. The tree moves as a unit on fixed pages and must fit the height of an empty page. |

`connector(c -> ...)` configures the tree. `Node.outgoing(...)` overrides the branches to immediate children and `Node.incoming(...)` selects one branch. A shared orthogonal trunk and crossbar use the outgoing style. The child controls its own drop. Paths and tips are PDF vectors.

- `orthogonal().radius(0).noArrow()` draws square table-like branches (default). Set a positive radius for rounded corners. Other routes are `straight()`, `curve()` and `none()`. Use `color(String)`, `width(pt)`, `dashed(on, off)` and `solid()`.
- `arrow(type)` sets the end. `startArrow` and `endArrow` accept a type or a tip callback. `arrowSize(pt)` sets length and width on both ends. Tip methods are `type`, `size`, `length`, `width`, `gap` and `color`. Choose `Connector.Arrow.NONE`, `TRIANGLE`, `HOLLOW_TRIANGLE`, `OPEN`, `DIAMOND`, `HOLLOW_DIAMOND`, `CIRCLE` or `BAR`.

## Tables

`table(double... weights)` creates a full-width grid. Weights are proportions. `table(2, 1, 1)` gives the first column half of the usable width.

```java
Table t = table(2, 1, 1).role("ledger").repeatHeader(true)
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
| `Cell.role(String)` | Selects `td` or `th` classes. |
| `background(String)` | Overrides just the cell fill. `transparent` clears it. |
| `border(boolean, Side...)` | Overrides the selected edges. Omit sides to set all. Later calls override earlier calls on the same side. |

```java
Table rows = table(2, 1).header("Team", "Count")
    .rows(java.util.Arrays.asList("A", "B"), team -> cells(team, "100"));
Blocks.Cell fork = cell("").border(false).border(true, TOP, LEFT, RIGHT);
```

Use `TOP`, `RIGHT`, `BOTTOM`, `LEFT`. A visible neighbor can still draw its side of a shared edge. For manual table-based branches start with borderless cells, then turn on only the connecting edges. There is no free-form inline style string. See [the tree](../src/test/java/io/github/docweavekit/pdf/Examples.java).

A group ends when all outstanding rowspans close. Header and body spans are independent. Overlap, incomplete rows, unfinished spans and oversized groups throw exceptions. A nested table is measured as a whole. Direct body tables on fixed pages keep the current fragment, header and incoming group in memory.

### Widths, padding and baselines

```java
Table grid = table(fixed(80), percent(25), auto(), fixed(20))
    .widthPercent(90).center().padding(5, 25).cellPadding(4, 8)
    .row(cell("West").paddingLeft(12), cell("96%").offsetY(0.5),
         cell("On schedule"), cell("A").padding(1));
Table exact = table(fixed(80), fixed(160)).width(240).row("Item", "Amount");
```

- `width(points)` fixes the outer width. `widthPercent(p)` takes a percentage of the enclosing content area, with `0 < p <= 100`. The last width call wins. The default position is left. `center()` centers each fragment.
- Pass typed columns individually or as `Column[]`. Percentages use the grid width after subtracting table padding. At 500 pt available, the example yields a 450 pt table and a 400 pt grid. Columns are 80, 100, 200 and 20 pt. At most one `auto()` can claim the positive remainder. No data scan is needed.
- Without `auto()` the columns must fill the grid. Pure percentages must total 100. If fixed columns are present and the table width is omitted, the grid width is the fixed sum divided by one minus the percentage fraction. Other grids default to available width. The table must fit its container.
- All blocks, nodes and cells inherit `padding(all)`, `padding(vertical, horizontal)`, `padding(top, right, bottom, left)` and `paddingTop/Right/Bottom/Left(pt)`. Table padding surrounds the grid on each fragment. `cellPadding(...)` and `cellPaddingTop/Right/Bottom/Left(pt)` apply to headers and body cells. Per side, the individual cell overrides the table default, which overrides Theme.
- By default single-row text cells share the first baseline. Row sizing accommodates the maximum space above and below it, including padding. Rowspans and content without a baseline fall back to middle alignment. Specify `vertical-align` in Theme to change this. For an optical correction, use a small offset.

## Theme

Styles and themes are immutable. Inherited text settings come first. Apply element and role definitions in registration order, followed by block inline styles and explicit padding. Derive reusable variants with explicit false for bold or wrap. A role is a plain name. Use within to restrict a default to an enclosing role.

```java
PdfStyle base = PdfStyle.style().color("#112f45").size(12);
Theme report = Theme.theme()
    .element("page", base)
    .role("heading", base.derive(PdfStyle.style().size(22).bold(true)))
    .within("ledger", "td", "amount", PdfStyle.style().set("text-align", "right"));
pdf.theme(report).page(Page.a4().add(text("Summary").role("heading"),
    text("Details").style(base.bold(false))));
```

| Elements | Scope |
| --- | --- |
| `page` | Background and inherited type settings |
| `stack`, `columns`, `space`, `image`, `table`, `text` | Block box and text settings |
| `tree`, `node`, `connector` | Both nodes and connectors resolve directly under the tree. |
| `tr` | Parent context for inherited text settings |
| `th`, `td` | Header or body box. Contains a component, usually `text`. Default padding 5. |
| `span`, `bold`, `link` | Runs within text. Use font, text color and background properties. |

| Property | Values |
| --- | --- |
| `font-family` | Ordered registered aliases, default Helvetica |
| `font-size`, `line-height` | Positive point size, default 11. Positive unitless line multiplier, default 1.35. |
| `font-weight`, `font-style` | normal, bold or 100 through 900 in hundreds, with 600 and up bold. normal or italic. |
| `text-align`, `vertical-align` | left, center, right, justify. top, middle, bottom or baseline (default for cells). |
| `color`, `background`, `background-color` | `#RGB`, `#RRGGBB`, black, white, gray, grey, red, green, blue, yellow, orange. Fills also support none and transparent. |
| `padding`, `padding-{side}`, `min-height` | One to four padding lengths in CSS order or a single edge. Minimum outer height includes padding. |
| `border`, `border-{side}` | Solid shorthand such as `1 solid #008877` or `none`. Border lines sit on the box boundary. |
| `border-style`, `border-color`, `border-width` | Single value, also `border-left-color` and other sides. Styles are solid, none and hidden. Color alone leaves an initially hidden border hidden. |
| `line-gap`, `white-space` | Nonnegative extra spacing and wrapping mode (normal or nowrap). |
| `border-radius`, `min-width`, `max-width` | Corner radius. Width limits apply to blocks and tree nodes. |
| `tree` | `tree-direction`, `tree-align`, `node-align`, `level-align`, `level-gap`, `sibling-gap`, `node-width`, `min-node-height` |
| `connector` | `line-type` (orthogonal, straight, curve, none), `stroke`, `stroke-width`, `stroke-radius`, `stroke-dasharray` (none, `4 3`) |
| `connector` | `arrow-start`, `arrow-end`, `arrow-size`, `arrow-length`, `arrow-width`, `arrow-color`, `arrow-gap` |

Use lowercase hyphenated enum values such as `left-right` and `hollow-triangle`.

Bare lengths use points. Supported units are pt, px, in, mm, cm and pc. One inch equals 72 pt, 96 px or 6 pc. Use PdfStyle.set for the properties above.

## Fonts

```java
pdf.font("Body", Paths.get("Body-Regular.ttf"))
   .font("Body-Bold", Paths.get("Body-Bold.ttf"))
   .font("Han", Paths.get("NotoSansCJK-Regular.ttc"), 2)
   .theme(Theme.theme().element("page", PdfStyle.style().font("Body"))
       .role("han", PdfStyle.style().font("Han")));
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
| `Picture.width(w)`, `height(h)` | Specify one dimension and preserve proportions within the available width. |
| `Picture.size(w,h)` | Set a frame, shrunk proportionally if too wide. Used alone it keeps the original stretch behavior. |
| `contain()`, `cover()` | Show the whole image with possible whitespace, or fill the frame and crop excess. Both preserve proportions. |
| `fitWidth()`, `fitHeight()` | Match the chosen dimension proportionally. Crop overflow or leave space along the other axis. |
| `scaleDown()`, `fit(Fit.NONE)`, `fit(Fit.FILL)` | Shrink only to fit, keep intrinsic size, or stretch to the frame. |
| `position(x,y)` | Align crop or whitespace with two fractions in [0,1]. Defaults to center. Use `(0,0)` for top left or `(.5,1)` for bottom center. |
| `scale(factor)` | Positive multiplier. Without a frame, scale the intrinsic size or a single requested dimension within available width. Inside a frame, zoom after fitting and clip overflow. |

Pictures default to filling the available width proportionally. Use `.size(240,120).contain()` for a whole chart or `.size(240,120).cover().position(.5,0)` to preserve the top edge. Every mode is available through `fit(Fit.…)`. A page cover always uses the whole sheet as its frame. An explicit argument such as `Page.cover(picture, Fit.FIT_WIDTH)` wins. Combining only `size` and `scale` starts with CONTAIN. Intrinsic dimensions use one point per bitmap pixel or SVG viewport unit. Rasterizing an SVG changes sampling resolution independently. Keep shared pictures unchanged or obtain separate views with `pdf.picture`. JPEG bytes are decoded and written as compressed RGB.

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
| Styling | Internal CSS and inline declarations, element, ID, compound class, descendant and child selectors, specificity, inherit, currentColor, HEX, RGB(A), HSL(A) and common named colors. Separate from report Theme. |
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

Memory includes current page operations, measured blocks, one text block's lines, active row groups, image buffers, fonts, bounded attachment buffers, object offsets, page IDs and named destinations. Avoid prebuilding millions of `row` calls. See [LargeTable.java](../src/test/java/io/github/docweavekit/pdf/LargeTable.java). Classic xref offsets are limited to ten digits.

Invalid dimensions, grids, links or unsupported inputs can throw `IllegalArgumentException`. File access and closing may throw `IOException`. Stream writes may throw `UncheckedIOException`. Discard partial output after any error. Prefer PdfWeave.write(path, report) for automatic cleanup on application failure. A closed writer cannot be reused.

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
