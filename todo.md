# Refactoring TODO

Planning only — implementation pending. Breaking API changes are acceptable before release. Java 8 compatibility is required. Do not implement external Layout configuration, XML templates, SCSS, CSS selectors, or a replacement template language. Keep native document-format XML where required.

## P0 — Baseline and API
- [ ] Inventory all existing features and examples; capture a pre-refactor Git tag and functional/performance baselines before removing code.
- [ ] Draft representative new API examples first: simple, complex, dynamic and large documents.
- [ ] Adopt static factory functions, fluent typed components, ordinary Java method composition, lazy `each`, `when`, `fragment`, `style`, `derive`, `theme`, and `write` where appropriate. Avoid virtual DOM, hooks, diffing, custom scripting and unnecessary builders.
- [ ] Remove external XML/SCSS template parsing and obsolete dependencies, examples and documentation after feature parity is established. Preserve underlying format writers and useful implementations.
- [ ] Separate public API, component model, layout, rendering, format writer, resources and diagnostics. Keep internal implementation out of the public API.
- [ ] Immutable style definitions, property-level inheritance/composition, explicit false/reset, deterministic precedence, inline overrides, per-document style/resource deduplication and bounded caches. No mutable global rendering state.
- [ ] Java-defined themes, semantic design tokens, reusable styles and components; runtime theme objects may be supplied by callers. Keep dimensions in appropriate layout/component APIs, not generic style. No external layout importer/exporter/editor or external theme parser in this refactor.
- [ ] Keep project-specific engines independent; do not introduce WeaveCore until genuinely stable shared abstractions emerge.
- [ ] Define read-only render/measure contexts and lifecycle, including one-shot vs repeatable sources; prevent accidental double consumption. Support custom component composition without exposing unrestricted writer mutations.

## P0 — Cancellation and safe shutdown (implement early)
- [ ] Provide a per-generation, thread-safe CancellationToken/CancellationSource (Java 8), with cancel(), isCancellationRequested(), and throwIfCancellationRequested(). Accept a caller token via generation options or fluent API. No global cancellation flag.
- [ ] Make cancellation cooperative throughout source iteration, layout/measurement, rendering, encoding/compression, finalization and file copy. Check before starting and between bounded work units; tune check frequency using benchmarks and latency tests. Honor thread interruption without clearing it inadvertently. Never use Thread.stop().
- [ ] Throw a documented GenerationCancelledException (e.g. extends CancellationException); distinguish cancellation from I/O or rendering failure. Define race semantics for completion vs cancellation and guarantee exactly one terminal state. Cancel is idempotent.
- [ ] Always release owned resources and delete temporary files on cancellation/failure; close owned cursors/sources where ownership is explicit. Never close caller-owned streams by default. Avoid completing a huge archive or PDF merely to make a cancelled output valid; ensure abort cleanup does not trigger expensive normal finalization.
- [ ] Path output: stage to a temporary file in the target directory and publish only on successful completion (atomic move where supported; document fallback). Preserve existing destination on cancellation. OutputStream output: document that partially emitted bytes cannot be retracted and must be discarded; do not report success.
- [ ] Document blocking I/O, JDBC calls, user callbacks and native operations as limits of cooperative cancellation; support optional caller-provided cancellation/unblock hooks and timeouts. Do not promise immediate cancellation of arbitrary blocking operations or close resources from another thread unless explicitly supported.
- [ ] Provide progress and final statistics with throttled callbacks, clear terminal status, elapsed time, phase and counts; no per-cell logging. Cancellation must work even without a progress callback.
- [ ] Provide Java 8 executor integration examples: one task/token per export; register active jobs, reject new jobs during application shutdown, cancel active tasks, await bounded termination, unregister in finally. Integrate with the caller's existing lifecycle/task manager; no mandatory global registry, shutdown hook or application server dependency in the library.
- [ ] Test cancellation before start, mid-generation, during compression/finalization, concurrent cancellation, blocked source with supported unblock hook, exceptions, cleanup and unaffected parallel jobs. Measure cancel-request-to-worker-exit latency; target <= 1 second for ordinary nonblocking workloads, not a hard guarantee for blocked operations. Test graceful shutdown with a caller-defined deadline.

## P1 — Developer experience
- [ ] Provide simple method/lambda composition and documented extension interfaces; expose only safe context and drawing/rendering primitives.
- [ ] Add opt-in debug/diagnostics and throttled progress; report phase timings, output bytes where measurable, counts and resource/cache stats.
- [ ] Document output stream and data source ownership, cancellation semantics, errors, thread safety, reuse and limitations.
- [ ] Provide useful errors with component path and document position; avoid leaking sensitive cell/text content by default.

## P0 — Verification and release
- [ ] Unit, integration, independent format validation, visual/structural regression, concurrency, resource cleanup, failure and performance tests. Third-party readers may be test-only dependencies.
- [ ] Verify existing feature parity and compare output size, elapsed time, peak heap and GC against baseline; avoid performance regressions and premature optimization.
- [ ] Update all examples, English and Chinese documentation, API reference and AI guidance. Remove stale XML/SCSS instructions.
- [ ] Review package structure, dependency scope, public API and Java 8 compilation; commit in independently testable stages.

## PDFWeave-specific requirements (P0/P1)
- [ ] Preserve document/page/row/column/text/table/list/image/SVG/canvas components and fixed/dynamic page heights. Keep PDF-specific measurement, placement, wrapping, pagination and drawing separate from Excel.
- [ ] Preserve rich text, fonts, baseline alignment/vertical offset, padding, fixed/percentage/remaining-space table widths (one automatic remainder column), conditional/list-rendered columns, multi-level numbered/vector bullet lists, page headers/footers, links and page references; inventory all remaining existing features.
- [ ] Define measurement vs rendering contract: side-effect-free measurement where possible, no repeated one-shot iteration; bounded page/row buffering or explicit spill strategies. Document constraints for dynamic page size, page-count references and content requiring multiple passes.
- [ ] Provide Java dimension and style APIs, reusable layout components, explicit width/height/wrap/padding behavior; no external Layout.
- [ ] Stabilize Canvas API for vector paths, transforms, clipping, fill/stroke, text and images; isolate graphics state and coordinate conventions. Custom components may implement measure/render safely; do not put business-specific charts in core.
- [ ] Cancellation checkpoints in text measurement/wrapping, table layout, pagination, list expansion, font/image/SVG processing, canvas operation batches, stream compression, resource serialization and xref/trailer output. Abort without expensive normal finalization; document limits for user-provided canvas callbacks and image/font decoders.
- [ ] Debug overlays: component/content bounds, padding, baseline and component names; report page/component counts, layout/render/write timings and resource usage. Default off.
- [ ] Regression tests: rasterize generated PDFs with independent test tooling; compare against controlled reference images with font/environment tolerances. Validate page geometry, links, text extraction and PDF structure; benchmark long tables, dynamic pages, rich text, images and cancellation during measurement/render/finalization.
