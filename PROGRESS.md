# PdfWeave implementation progress

Each checkpoint is committed to main with its tests. Use the Git history of this file to resume.

- [x] Weighted width redistribution at min/max bounds, baseline and stretch alignment, empty conditional after a break, ensureSpace.
- [x] Lazy symbol sets 1, 2 and 3, private Wingdings overrides, painted-only embedding and SymbolReport. The bundled fonts are OFL Noto derivatives, not Microsoft originals. 1,789 checks passed.
- [x] Explicit ERROR (default), CLIP, SHRINK with minimum scale, and text ELLIPSIS. 1,802 checks passed.
- [x] Outer margins, fixed-page and horizontal spacers, CLONE and CONTINUOUS on flow. 1,841 checks passed.
- [x] Wrapping rows and column-span grids, automatic whole-row pagination. 1,875 checks passed.
- [x] Best-effort table first and last row minima and footer grouping. Single-pass lookahead preserves rowspan groups. 1,912 checks passed.
- [x] Nine-position anchors against paper, margin or body, local overlays, width-dependent atomic components. 1,942 checks passed.
- [x] Four-page LayoutGuideReport exercises cards, overlays, all image modes and a paginated ledger. 1,960 checks passed.
- [x] README, API, AI guides and 8 compiled and executed snippets in both languages.
- [x] Java 8 and 21 regression run. See docs/PERFORMANCE.md for the 11 baseline pixel differences.
- [x] Bilingual layout chapter with worked sizing, page controls and migration examples.
- [x] Picture calculations, table mapping and pagination recipes, symbol usage and licensing notes.

## Eight-stage component work

1. Flow, sizing, bounded traces, table layout policies and page-local row summaries.
2. Shared clipped panel paths, corner normalization, gradients and paint layers.
3. Vector, hard and Gaussian shadows with document-local reuse and resource limits.
4. Font-specific underline and strike patterns and rich text overrides.
5. Atomic and fragmenting Cards with six window settings.
6. Independent line lexer, fourteen modes and selectable, paginated source.
7. Heading destinations, bookmarks, front and trailing contents, fixed-width page forms.
8. Cross-JDK checks, constrained-heap profiles, two reader engines and bilingual guides.

See [todo.md](todo.md) for implementation decisions and [the component guide](docs/COMPONENTS.md) for limits. Temporary storage remains deferred.
