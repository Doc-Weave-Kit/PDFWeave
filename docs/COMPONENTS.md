# Streaming components

[简体中文](COMPONENTS.zh-CN.md) · [API](API.md) · [Measurements](PERFORMANCE.md)

[Panels and shadows](../examples/output/panel-comparison.pdf) · [Cards](../examples/output/cards.pdf) · [Source code](../examples/output/code.pdf) · [Text decorations](../examples/output/decorations.pdf) · [Navigation](../examples/output/navigation.pdf) · [Grouped report](../examples/output/enterprise.pdf)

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

Use `import io.github.docweavekit.pdf.*;` and `import static io.github.docweavekit.pdf.Blocks.*;`. The examples assume an open PdfWeave writer. Configure mutable blocks before use. Share immutable styles, shadows and palettes.

## Sizing and fragment rules

* Width flows from the containing slot. A row deducts gaps before distributing fixed, percentage, natural text/image and weighted widths. Use `row` or `wrap` for natural sizes, `flex(weight)` to distribute space, `fixedWidth(120)` for a fixed slot. A grid allocates equal tracks and includes intervening gaps in a span. Min/max must admit the chosen width. The slot includes margins and padding.
* `aspectRatio(2)` means panel width divided by panel height, excluding margins. Conflicting fixed dimensions fail. A fixed or maximum height makes a block atomic. Overflow defaults to ERROR. CLIP and SHRINK are explicit. `fillRemaining()` stretches an atomic box to finite remaining height. A content-sized page rejects it. Do not constrain a streaming iterator to an atomic box.
* `keepTogether()` fails if no fresh page can fit the whole block. `avoidBreak()` moves text or one bounded prefix of a uniform flow/table before splitting. With varying geometry, streaming containers may split immediately. `keepWithNext()` holds the final fragment, subject to legal orphan/widow splits. An explicit break releases the chain, adjacent breaks coalesce. `ensureSpace(n)` is an advisory break request on fixed pages. Oversized rows fail. No automatic disk spill.
* `flow(a,b).firstHeader(h).continuationHeader(next).repeatFooter(f)` reserves atomic bands on nonempty fragments. `repeatHeader(h)` sets both headers. Bands are separate from Page headers. CLONE repeats corners, borders and insets. CONTINUOUS flows suppress interior horizontal borders, top/bottom radii and adjoining vertical insets. Remaining bottom space is conservatively reserved. Continuous tables retain padding. Shadows paint per fragment.
* `responsive(ctx -> ...)` builds atomic components during measurement. `width()`, `bodyWidth()`, `bodyHeight()`, `availableHeight()`, `fragmentNumber()` and `page()` describe that measurement. The latter is nullable outside body layout. Unbounded heights use NaN. The callback can run more than once, including after a move. Create fresh inputs in responsive factories and repeating bands. Keep one-shot rows in the body. `debugLayout(path,10000)` counts pages and nodes together and sets `truncated` when capped. Errors identify the failing flow path and page. Debugging and paint-only transforms do not reserve space.

## Groups, policies and subtotals

```java
pdf.page(Page.a4().add(table(1, 1)
    .layout(TableLayout.GRID).radiusTop(8)
    .cellStyle(c -> c.column == 0 ? PdfStyle.style()
        .border(Side.BOTTOM, .7, "#436380", PdfStyle.BorderStyle.DASHED) : null)
    .header("Team", "Count")
    .row(cell("East"), cell("21").data(21))
    .row(cell("West"), cell("30").data(30))
    .pageFooter(18, rows -> text("Subtotal " + rows.stream()
        .mapToInt(r -> r[1].dataAs(Integer.class)).sum()))
    .footer("Grand total", "51")));
```

Choose GRID, HORIZONTAL, HEADER_ONLY or BOOKTABS. The callback receives section, one-based row, zero-based column and spans. Style order is theme, preset, callback, section, stripe, column, table padding and explicit cell overrides. Visible shared edges use the widest stroke and favor later sweep candidates on ties. A coincident panel border wins. Default unstyled tables skip the grid collector.

Use `each(groups, g -> table(...).header(...).rows(...))` for pre-grouped input. Each table is a logical group with strict or soft placement. `breakBefore(4)` starts a new fragment at body row four after prior rows. A break inside a rowspan fails. `continuation(text("Continued"))` precedes repeated column headers. Page footers receive only accepted body cells for the current fragment. They may be remeasured, so keep the function pure. Empty placeholders have no subtotal. A totals-only continuation gets an empty list. Reserve enough points, including padding, or rendering fails. The ordinary footer appears once after the data. Use `keepFooterWithRows` for a best-effort tail. Table page breaks and continuation labels apply in paginated flow.

## Paint and type

Inherited text properties precede matching local theme/role rules and explicitly supplied styles in order. Inline padding and per-run styles win locally. Dimensions, borders, padding and fills are local. Code installs its own typography and palette before explicit styles. Set a flat background after a gradient to clear the gradient.

* `radius(10)`, `radius(12,6,0,3)`, `radiusTop`, `radiusBottom` and individual corner methods accept pt numbers or lengths like "3mm". Start at top left and proceed clockwise. Later values replace the affected corners and adjacent pairs scale proportionally to fit. Round clipping defaults on for wrapped panels. `clip(false)` disables the rounded content clip. CanvasBlock.clip controls its drawing rectangle. Table outline corners are independent of cell styles. Link annotations are rectangles bounding visible intersections.
* `gradient("#ffffff","#eff5fa")` is vertical. Local overlay layers support `zIndex(-1)` behind the base, then nonnegative indices in stable order, `offset`, clockwise `rotate(12)` around the layer center and `opacity(.6)`. Rotation can extend past the measured bounds. Opacity applies to paint operations. Page overlays retain insertion order.
* `shadow()` selects MEDIUM, VECTOR, black at .16 opacity, offset (3,4), blur 8, spread 0 pt. Other presets are Shadow.SMALL and LARGE. Use `shadow(s -> s.mode(ShadowMode.GAUSSIAN).dpi(216).offsetX(-3).offsetY(2).blur(8).spread(1).color("#162438").opacity(.2))` or `noShadow()`. Shadow values replace the whole shadow. HARD and zero blur draw a silhouette. VECTOR uses axial and radial gray shadings. GAUSSIAN uses sigma = blur/2, approximately three sigma padding, 144 dpi default, 36–600 dpi, 4M pixel and 240M convolution-tap ceilings. Limits fail explicitly. Blur is 0–512 pt, absolute spread and offsets at most 14,400 pt. The shadow excludes the panel interior even for transparent fills. Parent clips and page edges still apply. No implicit clearance.
* Use `underline(u -> u.doubleLine().doubleGap(1))`, `strikeThrough(s -> s.dashed().dashLength(3).gap(2))`, or solid, dotted, wavy and dashDot. All dimensions use points. Font metrics at the actual size replace the old 1.5 pt underline and .55 pt thickness. Fallbacks are +.12em, -.30em and .05em thickness. Positive offset moves down. Wavelength spans one cycle and amplitude is center to peak. Compatible runs share phase. Size, effective metrics, style changes or a new line start a new path. Decorations can overlap neighboring text. `underline(false)` resets and suppresses automatic link lines. Rich spans accept the same PdfStyle values. U+200B marks an invisible break opportunity. Use explicit licensed fallback fonts for non-WinAnsi text. No full shaping, bidi or dictionary hyphenation.

## Cards, code and navigation

A plain `card(...)` is atomic. Add `allowSplit()` for streaming children. Default decoration is CONTINUOUS. `repeatHeader()` repeats the first title and `footer(component)` repeats per fragment. Custom `header(component)` replaces a window bar. Window values are NONE, MACOS_LIGHT, MACOS_DARK, WINDOWS, BROWSER and TERMINAL. Configure titleHeight, titleBackground, titleFont, titleAlign and controls. Narrow bars fail if controls cannot fit. Use `card(image(path).fitWidth()).macos().title("Dashboard").padding(0).radius(8)` for an edge-to-edge image. Window controls are static.

Code keeps the input String, one tokenized line and current visual fragment. Tabs advance to a tab stop, four columns by default. CRLF and CR become line boundaries. A final newline produces an empty source row. Wrapped lines get one number. `wrap(false)` fails on overflow. The automatic gutter estimates digits conservatively from source length. Use `gutter(pt)`, `tabWidth(n)`, `lineHeight(multiplier)`, `highlight(line,color)`, `added(line)` or `deleted(line)`. Selection uses displayed source numbers. Default Courier is WinAnsi. Set a registered fallback with `style(PdfStyle.style().font("Courier","Han"))`. Use `rich().inlineCode("count")` for a short span.

GITHUB_LIGHT, GITHUB_DARK and DRACULA accept immutable `colors` and `token` overrides. For example `code("ledger 123").lexer(() -> Lexer.of(Language.PLAIN,"ledger")).theme(CodeTheme.GITHUB_LIGHT.token(Lexer.Kind.KEYWORD,PdfStyle.style().color("red")))`. A custom Lexer emits ordered, nonoverlapping, half-open UTF-16 offsets per logical line. Gaps are plain. Return a fresh stateful scanner for each scan. The fourteen Language modes provide lexical hints only. Nested templates, language embeddings, complex SQL dialects and malformed input can be colored approximately.

Use levels 1–32 for `heading(level,id,title)` and invisible `bookmark(level,id,title)`. Skip outline generation on individual headings with `bookmark(false)`. Explicitly use `keepWithNext()` when desired. IDs must be unique and cannot start with @. `toc().depth(2)` uses previously painted headings. Put it in a new section. A front TOC needs a declared plan. `pageRef(id)` and `totalPages()` reserve six Courier digits by default. Set `digits(n)` for 1–10. Missing destinations and insufficient digits fail at close. No seeking, implicit second pass or live final-page count. Flush or publish only after successful close.
