# PdfWeave implementation progress

Each checkpoint is committed to main with its tests. Use the Git history of this file to resume.

- [x] Weighted width redistribution at min/max bounds, baseline and stretch alignment, empty conditional after a break, ensureSpace.
- [x] Lazy symbol sets 1, 2 and 3, private Wingdings overrides, painted-only embedding and SymbolReport. The bundled fonts are OFL Noto derivatives, not Microsoft originals. 1,789 checks passed.
- [x] Explicit ERROR (default), CLIP, SHRINK with minimum scale, and text ELLIPSIS. 1,802 checks passed.
- [ ] Outer margins, flexible spacers, continuation decorations.
- [ ] Wrapping rows, grids and row-group pagination constraints.
- [ ] Anchored layers, overlays and width-dependent components.
- [ ] Bilingual documentation, examples and final regression checks.
