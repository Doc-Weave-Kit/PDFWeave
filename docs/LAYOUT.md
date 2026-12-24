# Layout, pictures and tables in practice

[API reference](API.md) · [简体中文](LAYOUT.zh-CN.md) · [Four-page example](../src/test/java/io/github/docweavekit/pdf/LayoutGuideReport.java) · [Page and cover example](../src/test/java/io/github/docweavekit/pdf/PageControlReport.java)

The commands below produce `target/examples/layout-guide.pdf` and `target/examples/symbols.pdf`. The examples supply their own artwork and symbol resources. The following independent snippets use these imports and an open writer named `pdf`.

```sh
mvn test
```

```java
import io.github.docweavekit.pdf.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PageStyle.pageStyle;
import static io.github.docweavekit.pdf.PdfStyle.style;
import java.nio.file.*;
import java.util.*;
```

## 1. From page to component

### Calculate the body first

The first sample page is 420 pt wide. Margins of 24 pt leave 372 pt. Adding `bodyPadding(0,10)` leaves 352 pt for content while headers and footers keep 372 pt. Four arguments follow top, right, bottom, left. Two arguments mean vertical and horizontal. Numbers are points at 72 per inch. Use `"12mm"` where accepted or `points("12mm")` for numeric parameters.

Subtract vertical margins, vertical body padding, measured header and footer heights, and their respective gaps from the page height. A header's own padding is already measured. The `gap` between body siblings is also the default for `headerGap` and `footerGap` until overridden.

```java
pdf.pageStyle(pageStyle().margin(24).gap(12)
    .header(n -> text("Operations").padding(4, 8))
    .footerContext(c -> text("Page " + c.pageNumber()
        + " / Section page " + c.sectionPageNumber()).right())
    .headerGap(14).footerGap(8)
    .evenPages(p -> p.marginLeft(32)));

pdf.page(Page.a4().fullBleed().cover(image(Paths.get("cover.png")), Fit.COVER));
pdf.page(Page.a4().firstSectionPage(p -> p.noHeader())
    .onPage(3, p -> p.bodyPadding(0, 10))
    .lastPage(p -> p.noFooter())
    .add(text("Summary"), pageBreak(), text("Details")));
```

Covers count as page 1. `fullBleed()` clears header, footer, margins, body padding and gaps. Use `noHeaderFooter()` to retain the other settings. The next `pdf.page` starts a section at document page 2. Page 3 is also the section's last page. An ordinary `noFooter()` releases height. A `lastPage` patch only changes the reserved area's appearance.

Apply document PageStyle, section `Page.style(...)`, then direct Page settings. Within each layer apply plain fields first and matching rules in declaration order. Keep the new value returned by immutable PageStyle methods.

### Choose a container

| Goal | Expression | If space runs out |
| --- | --- | --- |
| Move a group together | `stack(8, a, b)` | Move the group or fail if too tall for an empty page |
| Paginate text and tables | `flow(8, a, b)` | Children follow their own pagination rules |
| Title and status | `row(a, spacer(), b)` | Text can wrap inside its slot. The row stays whole |
| Two columns at 2 to 1 | `columns(new double[]{2,1}, 12, a, b)` | Both move together. No automatic newspaper flow |
| Labels and legends | `wrap(a,b,c).columnGap(8).rowGap(4)` | Start a new line when necessary and paginate whole lines |
| Metric cards | `grid(3, a,b,c).gap(8)` | Three tracks per line. Spanning cards move as units |
| Optional component | `when(show, () -> a)` | False skips the factory and normal spacing |

### Widths, gaps and alignment

```java
pdf.page(Page.fixed(420, 496).margin(24).add(
    row(text("Requests").flex(1).minWidth(110),
        text("Q4").width(52).right(),
        text("88%").style(style().size(20)).right().flex(1).maxWidth(84))
        .gap(8).alignItems(AlignItems.BASELINE),
    grid(3, text("West").colSpan(2).padding(10), text("East").padding(10))
        .gap(8).alignItems(AlignItems.STRETCH),
    wrap(text("Pending").padding(4, 8), text("Reviewed").padding(4, 8))
        .columnGap(6).rowGap(4),
    spacer(),
    text("Approved").right()
));
```

- Subtract two 8 pt gaps and the 52 pt fixed slot from 372 pt. Two equal flex weights initially receive 152 pt each. The right side caps at 84 pt and returns 68 pt to the left. Final widths are 220, 52 and 84. Percentages use post-gap width. Unsatisfiable minima cause a layout error.
- A grid track measures `(372 - 2 × 8) / 3`. A two-track card includes the gap between the tracks. Use `colSpan(2)` on blocks and lowercase `colspan(2)` on table cells. Grid supports horizontal spans only. Wrap measures text, sized pictures and canvases naturally. Give complex blocks an explicit `basis(fixed(96))`.
- `BASELINE` aligns text baselines for values and units. `STRETCH` extends flexible boxes without scaling text. Fixed and maximum heights still apply. `justifyContent(JustifyContent.SPACE_BETWEEN)` distributes space left after flex allocation.
- `marginTop(12).marginX(6)` leaves space outside the border. `padding(8)` adds space inside it. Adjacent margins add to the container gap. The top-level body omits the first block's top margin at page start. Use `bodyPaddingTop` for a persistent inset.
- A horizontal `spacer(2)` receives two units of flex weight. Vertical spacers share surplus height at the root of a fixed page, above the footer. Auto-height pages have no predetermined surplus.

### Pagination, overflow and layers

```java
pdf.page(Page.a4()
    .at(Area.BODY, Position.BOTTOM_LEFT, text("Internal")).offset(0, -2)
    .add(ensureSpace(96),
         text("Findings").keepWithNext(),
         flow(6, text("First paragraph"), text("Second paragraph"))
             .padding(8).pageDecoration(PageDecoration.CONTINUOUS),
         responsive(ctx -> ctx.width() >= 420
             ? row(text("Trend"), spacer(), text("Q4"))
             : stack(4, text("Trend"), text("Q4"))),
         overlay(space(80).style(style().background("#ECF5F4")),
             center(text("Preview")), bottomRight(text("Draft")).offset(-8, -6))));
```

`ensureSpace(96)` requests a break on a fixed page with insufficient room. It reserves no space. Use `keepWithNext()` on headings and `keepTogether()` for a small indivisible block. A flow defaults to `CLONE` with full borders and padding on each page. `CONTINUOUS` omits horizontal edges and corresponding vertical padding at internal breaks. Use `orphans(2).widows(2)` for paragraph line minima.

Choose `Area.PAGE` for the sheet, `Area.MARGIN` for the inside of the margins, or `Area.BODY` for body bounds. The nine positions run from TOP_LEFT to BOTTOM_RIGHT. Positive offsets move right and down. A local overlay takes the base size and paints layers in order within that rectangle. Layers reserve no flow space. Use a spacer or footer if a signature must avoid body content. A responsive factory returns an atomic block. It may run again at a different width, so keep it pure and avoid one-shot cursors inside it.

| Requirement | Choice |
| --- | --- |
| Keep amounts and terms intact | Default `Overflow.ERROR`. Remove the height cap for pagination |
| Crop decoration | `.fixedHeight(72).overflow(Overflow.CLIP)` also clips link rectangles |
| Show complete summary lines | `.maxHeight(48).overflow(Overflow.ELLIPSIS)` needs room for one line. Use `.maxLines(2).ellipsis()` for a line count |
| Uniformly shrink content | `.maxHeight(100).shrinkToFit(.75)` fails if more than 25% reduction is needed |

**Migration** Set CLIP explicitly for older code that relied on implicit cropping. Both fixedHeight and maxHeight make a block atomic.

## 2. Pictures, SVG and covers

### Choose the frame before choosing a fit

The source size is measured in bitmap pixels or SVG viewport units. The frame occupies space in layout. The fitted artwork may be larger than the frame, in which case the excess is clipped. A normal picture defaults to the available width with proportional height. Specify one dimension or `scale` for proportional sizing. For a fixed photo slot, specify both dimensions and a fit mode.

```java
Path photo = Paths.get("photo.png");
Path logo = Paths.get("logo.svg");
pdf.page(Page.auto(420).margin(24).add(
    image(photo).width("45mm"),
    image(photo).height(64),
    svg(logo).scale(.5),
    image(photo).size(240,120).contain(),
    image(photo).size(240,120).cover().position(.5,0)
));
pdf.page(Page.a4().fullBleed()
    .cover(image(photo).position(.75,.25), Fit.COVER)
    .at(Area.PAGE, Position.BOTTOM_LEFT, text("Field notes")).offset(30,-30));
```

### Read page 2 of the sample

The 160 × 80 source fits a 180 × 136 frame. Width scale is 1.125 and height scale is 1.7. The table uses centered alignment unless noted. Pale gray is exposed frame background.

| Mode | Drawn size | Result and use |
| --- | --- | --- |
| `contain()` | 180 × 90 | 23 pt above and below. Good for charts, logos and screenshots |
| `cover()` | 272 × 136 | Crop 46 pt on each side. Good for photos and backgrounds |
| `fitWidth()` | 180 × 90 | Match width. Taller sources can crop vertically |
| `fitHeight()` | 272 × 136 | Match height. Narrower sources can leave side space |
| `fit(Fit.NONE)` | 160 × 80 | Original dimensions. Larger sources may be cropped |
| `scaleDown()` | 160 × 80 | Keep small artwork unchanged and use CONTAIN to shrink large sources |
| `fit(Fit.FILL)` | 180 × 136 | Independent horizontal and vertical scale. Circles become ovals |
| `cover().position(1,.5)` | 272 × 136 | Preserve the right edge and crop 92 pt from the left |

For this aspect ratio, fitWidth matches contain and fitHeight matches cover. Portrait sources may reverse those relationships. For compatibility `size(w,h)` alone stretches the image. Calling `width` or `height` replaces the earlier size. A frame wider than its parent shrinks proportionally.

### Cropping, positioning and reuse

```java
Path asset = Paths.get("brand.svg");
Picture first = pdf.picture("brand", () -> svg(asset))
    .size(170, 90).contain();
Picture second = pdf.picture("brand", () -> svg(asset))
    .size(170, 90).cover().position(1, .5);
pdf.page(Page.auto(420).margin(24).add(columns(12, first, second)));
```

- `position(x,y)` takes two fractions in [0,1]. The top-left displacement is `(frame width - drawn width) × x` and `(frame height - drawn height) × y`. Cropping gives negative offsets and spare space gives positive offsets. It does not detect faces or subjects. `offset` adds a paint translation without changing layout.
- `scale(.5)` halves the intrinsic or single requested size within parent width. With a frame, scale applies after fitting. Using size and scale alone starts from CONTAIN. `svg(asset).rasterize(3)` changes sampling density for bitmap output, independently of display size.
- `pdf.picture` loads one source per key per document and returns independent unstyled views. Use different keys for different assets. This is useful for recurring table icons.
- `Page.cover` uses the entire sheet as its frame and defaults to centered COVER. An explicit Fit argument takes precedence. A background contributes no body height and preserves headers and footers. Choose a fixed page for a background-only cover. An ordinary image participates in body pagination.

## 3. Tables

### Choose a column model

| Requirement | Expression | Calculation |
| --- | --- | --- |
| Relative weights | `table(2,1,1)` | 50%, 25%, 25% of inner width |
| Fixed plus flexible | `table(fixed(80),percent(25),auto())` | 80, 100 and 220 at an inner width of 400 |
| Percentage only | `table(percent(60),percent(40))` | Must total 100% without fixed or auto columns |
| Fixed columns | `table(fixed(100),fixed(180)).center()` | Natural inner width 280, centered in its parent |
| Typed records | `table(column(...), column(...)).rows(records)` | Getters, conditional styles and custom renderers |

Size the outer table with `width(300)`, `width("120mm")`, `width("90%")` or `widthPercent(90)`. Subtract horizontal block margins and padding to get the grid width. Each cell then subtracts its own `cellPadding`. In the next example 84% of a 500 pt container is 420 pt. Horizontal padding of 10 pt per side leaves a 400 pt grid.

```java
Table summary = table(fixed(80), percent(25), auto())
    .width("84%").center().padding(0,10).cellPadding(5,8)
    .header(cell("Team").rowspan(2), cell("Requests").colspan(2))
    .header("Closed", "Open")
    .row(cell("West").rowspan(2), cell("36"), cell("4"))
    .row("21", "2")
    .footer(cell("Total").colspan(2), cell("63"))
    .headerStyle(style().background("#123448").color("white").bold())
    .columnStyle(style().right(),1,2);
pdf.page(Page.fixed(548,360).margin(24).add(summary));
```

`auto()` takes the remainder without scanning data. Only one column may be auto. Without one the widths must fit exactly. For example, `fixed(100),percent(50)` implies a natural inner width of 200. Forcing an inner width of 300 would account for only 250 and fails. A table's percentage uses the parent, while column percentages use the inner grid.

### Spans, styles and mapping

Team occupies two header rows, so the second header supplies two cells. The row below West also supplies only two cells. Omit occupied positions without passing placeholders. Overlapping rowspans form an indivisible group. A span cannot cross between header, data and summary sections. Each physical row must cover the grid exactly without overlap.

The next example runs with a Java 8 list of integers. Pages 3 and 4 of the report use the same approach for 15 rows.

```java
List<Integer> values = Arrays.asList(12, -3, 7);
Table ledger = table(
    column("Change", (Integer n) -> n).width(92).right()
        .format("#,##0").styleIf(n -> n < 0, style().color("#B8481F").bold()),
    column("Review", (Integer n) -> n).auto()
        .render(n -> n < 0 ? text("Check") : rich().wingdings(1,0xD8).add(" Accepted")))
    .rows(values)
    .cellPadding(5,8).alternateBackground("#EBF4F5")
    .repeatHeader(true).empty(text("No records").center())
    .footer("16", "Net change")
    .minRowsOnFirstPage(3).minRowsOnLastPage(2).keepFooterWithRows(2);

pdf.page(Page.a4().add(ensureSpace(110), text("Adjustments").keepWithNext(), ledger));
```

- A getter supplies the raw value for conditional styles. Numeric formatting uses DecimalFormat with ROOT symbols. A custom renderer takes precedence. Null produces an empty cell and skips conditions and renderers. Format 0.88 with `format("0%")` to display 88%.
- Apply `columnStyle(style,1,2)` to multiple zero-based physical columns. A merged cell uses its starting column. Common precedence is theme, section defaults, alternate shading, columns, then individual cells. Explicit nested text styles can override inherited settings.
- Use an `Iterable` or manual `.rows(records, r -> cells(...))`. Put streaming tables directly in `Page.add` or `flow` on fixed pages. The caller closes the source after `pdf.page` returns. Avoid sharing a one-shot iterator across reports.

### Page boundaries and conflicts

| Method | Behavior |
| --- | --- |
| `repeatHeader(true)` | Default. Repeat the entire header with a group that fits |
| `minRowsOnFirstPage(3)` | Move the start if only two rows fit here and a break is possible |
| `minRowsOnLastPage(2)` | Look ahead to avoid an isolated final row |
| `keepFooterWithRows(2)` | Try to keep the summary and two data rows together when a footer exists |
| `empty(component)` | Retain headers, show one spanning message, omit the summary |

All three row counts concern physical data rows only. Zero disables a rule and negative values fail. The larger tail requirement wins when both apply. The input advances once. Lookahead may extend to the end of an entire rowspan group. Large minima cause more records to be read before placement. When constraints conflict with available height, preserve whole groups and make progress. A group that cannot fit on an empty page with its required header still raises an error.

### Diagnose a layout

Before the first page call `pdf.debug(true).debugLayout(Paths.get("layout.json"))`. Give tables an identifier such as `.id("teams")`. Inspect physical page numbers, break reasons, dimensions and cell indices. For width errors check parent insets and fixed column totals. For height errors check pictures, rowspan groups and repeated headers. Avoid enclosing large paginated tables in stack, fixedHeight or keepTogether.

## 4. Wingdings slots and on-demand embedding

[SymbolReport.java](../src/test/java/io/github/docweavekit/pdf/SymbolReport.java) compares five right-pointing symbols. The split arrowhead is set 1, hex 0xD8, decimal 216, Unicode U+2B9A. For an arrow with a shaft and a shaded lower edge use set 3 slot 0x5B. For the upper edge use 0x5D.

```java
pdf.page(Page.auto(360).add(
    Wingdings.rightArrow().style(style().size(24).color("#087775")),
    rich().add("Pending  ").wingdings(1, 0xD8).add("  Approved"),
    Wingdings.symbol(3, 0x5B),
    text(Wingdings.code(0x52)).style(style().font("Wingdings 2"))
));
```

Three built-in compatible fonts use Noto glyphs and differ visually from Microsoft originals. The JAR includes [source and license information](../src/main/resources/pdfweave/NOTICE.txt). Loading is lazy. Only faces used in painting are embedded, each as a full TrueType face. Choose sets 1, 2 or 3 with legacy slots or 0xF000 plus the slot. Undefined positions may raise a missing-glyph error.

If licensed for your deployment and document embedding, call `pdf.wingdings(Paths.get("private-fonts"))` before using any symbols. Supply `wingding.ttf`, `wingdng2.ttf` and `wingdng3.ttf` as needed. Explicit directories fail if a requested file is absent. A licensed private classpath may also supply those names under `/pdfweave/`. Keep proprietary originals out of the public repository.

## Fragment layout and paint order

[PanelReport](../src/test/java/io/github/docweavekit/pdf/PanelReport.java) combines a dashboard, a regional table, repeated Card headers and page-local subtotals. Look at [the resulting ledger](../examples/output/enterprise.pdf). Each page reserves its own furniture. The inner flow subtracts panel insets and measured header/footer bands, then the table subtracts its repeated headings and fixed subtotal budget. A row spanning several physical rows is admitted as one group. A footer that exceeds its budget fails. For long sources place the table or Code directly under `card(...).allowSplit()`.

A shadow precedes the gradient or flat fill. The rounded path clips children. The outline follows restoration of the clip. Reserve a margin for shadows and padding for glyphs near corners. Adding decoration lines to code or body text never reserves space. See the [component guide](COMPONENTS.md) and [comparison](../examples/output/panel-comparison.pdf).
