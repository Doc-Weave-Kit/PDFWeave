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
- [ ] Final cross-JDK and rendering regression.
- [x] Bilingual layout chapter with worked sizing, page controls and migration examples.
- [x] Picture calculations, table mapping and pagination recipes, symbol usage and licensing notes.
