# Refactor status

Baseline [331e484](https://github.com/Doc-Weave-Kit/PDFWeave/commit/331e4845361e6dc602835acaa156fd6555de82a3) preserves the original checklist. Caller-owned Runnable checks supersede token and automatic interrupt handling.

## Implemented

- [x] Java-only report styles, reusable immutable themes and overrides, function composition, lazy page-body sequences and conditional columns. Native SVG handling remains independent.
- [x] Keep fixed and dynamic pages, rich text, tree layout, pagination, links, fonts, attachments, tables, images, overlays and repeated headers. Add nested lists and scoped vector drawing.
- [x] Cancellation checkpoints during layout, painting, resource serialization, chunked compression and output. Abort path and staged publication. Throttled progress, statistics and optional body bounds.
- [x] English and Chinese API, guides and examples. Java 8 checks include cancellation, original exception, publication, canvas lifetime and regression coverage.
- [x] Styled fragments, incremental vertical flows, explicit page breaks, keep constraints, paragraph alignment and table overflow diagnostics.
- [x] Compiled Java style composition, typed table columns, live layout timing and chunked attachment producers. See [FlowReport.java](src/test/java/io/github/docweavekit/pdf/FlowReport.java) and PaginationChecks.

## Verification

On Linux Zulu 8u442 the 100,000-row LargeTable run with a 64 MiB heap yielded 4,167 pages and 5,714,044 bytes in both revisions. The files compared byte for byte. Single wall-clock observations were 6.81 s before and 3.04 s after, with different concurrent host load. These are smoke measurements. Six generated reports covering 17 pages matched the baseline on page rectangles, extracted text and rendered pixels in MuPDF on this host.

## Open

- [x] Debug labels on wrapped components, inner and outer bounds, baseline guides and layout timing. Resource counts describe the live cache.
- [ ] Add a reproducible raster comparison job across fonts and platforms, peak heap and GC profiling, and multi-job cancellation latency under blocked sources.
- [ ] Explore bounded spilling for oversized nested content. Tables in a fixed page body or flow stream by row group. Nested content, images and fonts still require working memory.
