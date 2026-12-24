# PdfWeave TODO

Keep only open work here. Prioritize predictable layout for ordinary business reports. Preserve the Java 8 public API and dependency-free runtime. API names below are proposals.

## P0 — Reproduced layout defects

Add a regression test for each case before changing the implementation.

- [ ] Skip hidden children before computing layout. With 11 pt defaults, `stack(10, text("A"), when(false, ...), text("B"))` should measure 39.70 pt instead of 49.70 pt. Check empty sequences and nested containers. Preserve explicit spacers.
- [ ] Skip hidden list items before drawing markers or assigning one-based indices. A hidden middle item must leave two visible rows numbered 1 and 2. Cover nested bullets and custom numbering callbacks.
- [ ] Make fragment spacing independent of cosmetic styles. Adding only a color currently changes two lines from 37.70 to 29.70 pt. Preserve inherited gaps, explicit padding and typography across page bodies, flows and measured groups.
- [ ] Break words across rich-text runs using the same rules as plain text. At 80 pt, `rich().add("Status Depart").add("ment")` must keep “Department” intact on line two. Preserve span styles, links and offsets.
- [ ] Apply CJK punctuation rules before justification. At 45 pt with 11 pt Noto Sans CJK SC, “销售增长，利润上升。” currently starts line two with a comma. Avoid closing punctuation at line starts and opening punctuation at line ends. Ensure progress in narrow columns.
- [ ] Allow limited reflow for `keepWithNext()`. In a 60 pt body with zero gap, four 14.85 pt lines followed by one line should split 3 + 2. Respect widow and orphan limits, variable headers and explicit breaks. Never replay a one-shot source. Report genuinely impossible constraints.

## P1 — Typography and tables

- [ ] Add `firstLineIndent`, `hangingIndent`, `letterSpacing`, `wordSpacing`, `paragraphGap` and a fluent `lineHeight` setter for the existing line-height property. Use consistent measurements for wrapping, painting and links.
- [ ] Add `maxLines` and `ellipsis` for fixed-size summaries and cells. Fit the ellipsis within the final line and remove hidden link targets.
- [ ] Add `justifyLastLine` and a configurable stretch limit for sparse lines. Preserve natural final lines by default.
- [ ] Add ordinary underline, strikethrough, superscript and subscript for text and rich runs. Test mixed font sizes, baselines and links.
- [ ] Add typed column `styleIf(predicate, style)` and `render(value -> component)` hooks. Define null handling and precedence with column, stripe and cell styles. Preserve lazy mapping and existing component-valued getters.
- [ ] Add table summary footers with spans and an `empty(component)` state. Specify header visibility and footer placement for empty and paginated tables.
- [ ] Add `columnStyle(style, indices...)` for applying shared styles to several columns. Document indexing, spans and precedence.

## P1 — Diagnostics, internals and regression coverage

- [ ] Extend `debug(true)` with independently selectable outer bounds, padding, baselines, font family and size, weight, dimensions, coordinates, component IDs, overflow, page-break reasons and table row, column and cell geometry. Debug overlays must leave layout and pagination unchanged.
- [ ] Keep `Blocks` as the public factory facade. Extract text measurement, line breaking, justification and painting. Separate container, picture and cell implementation details while preserving public types. Clarify the boundary between flow and page rendering.
- [ ] Unify size constraints and overflow decisions across measurement, pagination and painting. Include component and page context in failures.
- [ ] Automate visual regression checks with reproducible fonts and renderer versions. Compare page dimensions, extracted text, link rectangles and rendered pixels across platforms. Save useful failure diffs. Cover the existing examples and the P0 cases.

## P2 — Layout and measured optimizations

- [ ] Add a focused horizontal `row` layout with fixed and percentage widths, weighted `flex`, gap, cross-axis alignment and `justifyContent` including `SPACE_BETWEEN` and `SPACE_AROUND`. Define behavior when available width is insufficient.
- [ ] Extend minimum and maximum width and height constraints consistently across blocks. Add fixed-height clipping, including link hit areas.
- [ ] Unify font metric and fallback caching. Index theme rules by element, role and scope while preserving declaration order. Benchmark representative reports before and after.
- [ ] Support explicit reuse of repeated SVG and image resources across components within a document. Define cache lifetime and avoid duplicate PDF objects.
- [ ] Add optional `debugLayout(Path)` JSON export with component hierarchy, page and geometry data, typography, overflow and pagination decisions. Defer a browser inspector until the export is useful on its own.
- [ ] Profile peak heap and GC, and measure cancellation latency for concurrent jobs with blocked sources. Separate time spent in caller code from time between library checkpoints.
- [ ] Revisit bounded temporary storage for oversized nested content only if real reports justify it. Check cleanup on cancellation and failure.

## Release follow-up

- [ ] Update English and Chinese API references, examples and AI guides alongside each public change. Document migration details where layout behavior changes.
