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
