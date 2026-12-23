# AI guide for PdfWeave

[Home](../README.md) · [简体中文](AI-GUIDE.zh-CN.md) · [API reference](API.md)

## Generate a report

1. Use `io.github.docweavekit.pdf.*` and `import static io.github.docweavekit.pdf.Blocks.*;`. The public types are `PdfWeave`, `Page`, `Component`, `Table`, `Column`, `Tree`, `Connector`, `Padded` and the nested types of `Blocks`. Check [AnnualReport.java](../src/test/java/io/github/docweavekit/pdf/AnnualReport.java) before inventing helper methods.
2. Use try-with-resources. Register fonts, styles and attachments before the first page using them. Leave a supplied stream open. For an HTTP endpoint set the MIME type and content disposition first, then pass the response stream directly.
3. Extract repeatable layout into Java functions returning `Component`. Capture ordinary parameters. Keep content, page dimensions and conditional branches in Java. Use the [stylesheet](../examples/report.scss) for shared appearance.
4. For a dashboard use `Page.auto(width)` and add sibling blocks for columns, chart and full-width table. For a cover use a separate fixed page with `cover` and `at`. For repeated furniture supply `header` and `footer` callbacks.
5. For a cursor use `Page.a4().add(table(...).rows(cursor, row -> cells(...)))`. Close the cursor outside the render call. Never collect it just to count pages. Nested groups are atomic. Keep spans within one physical page and omit occupied columns in the next row.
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
| Tables | `Table`, `Column` | Respect occupied slots, independent header boundaries, grouped rowspans, lazy iteration and page-specific remaining height. |
| Text | `Fonts`, `Styles` | Keep Unicode mappings synchronized with glyph widths and IDs. Preserve specificity, source order and final inline edge overrides. |
| SVG | `Svg`, `SvgStyle`, `SvgPath`, `SvgLayer`, `SvgPdf`, `SvgRaster` | Keep XML external access disabled. Resolve same-document IDs only. Bound recursion and raster size. |

Use only JDK APIs in production, examples and tests. Preserve Java 8 compatibility. Do not add PDF, graphics, Sass, XML or test libraries. Keep classes in `src/main` free of servlet APIs and sample data. Keep any third-party fonts out of the repository.

## Verification

```sh
mvn clean verify
java -Xmx64m -cp target/classes:target/test-classes io.github.docweavekit.pdf.LargeTable
```

For optional font coverage set `PDFWEAVE_TTF` to a Latin TrueType file, `PDFWEAVE_TTC` to a collection with simplified Chinese coverage and `PDFWEAVE_FACE` to its zero-based index before running Maven. [Checks.java](../src/test/java/io/github/docweavekit/pdf/Checks.java) validates xref offsets, page structure, links, attachments, invalid input, styles, SVG pixels, images, pagination and a loopback HTTP response.

For rendering changes inspect the first and last page, any page break, the dashboard and the department totals. Test copying multilingual text. Compare the attachment payloads against the originals. Verify viewer behavior separately from PDF structure. Run `pdfimages -list target/examples/svg-modes.pdf` when Poppler is available. Only the second page should list images. Compare both modes at high zoom. Update the six checked-in PDFs in `examples/output` and the page-two preview if the sample changes. Keep both language versions of the README, API reference and this guide aligned.
