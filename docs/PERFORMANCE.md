# Streaming and rendering measurements

Initial acceptance run on Linux x86-64 with Zulu OpenJDK 8u442 and MuPDF 1.26.6. Compare the repository baseline 0aedb6e with 9363399. These observations describe one machine. The cold runs include JVM class loading after main starts. Heap is sampled every 2 ms through MemoryMXBean and excludes native graphics buffers. A sample may miss the true peak.

| Job | Baseline | Candidate |
| --- | ---: | ---: |
| 100,000 table rows, three fresh JVMs, elapsed ms | 1644 / 1624 / 1562 | 1590 / 1652 / 1556 |
| Median elapsed ms | 1624 | 1590 |
| Highest observed heap bytes | 24894232 | 25153032 |
| Mapper calls / physical pages | 100000 / 4167 | 100000 / 4167 |
| File bytes | 5714044 | 5714044 |
| Caller-owned OutputStream, 3,000 rows, warm median ms | 47 | 45 |
| Stream sampled heap bytes | 33140832 | 34046032 |
| Stream GC count / ms | 28 / 38 | 28 / 50 |

The run-to-run ranges overlap. Do not infer a speedup. ReportProfile uses a 96 MiB heap, 4 warmups and 9 measurements. Four blocked providers observed cancellation 5–14 microseconds after release on the candidate. Their roughly 100 ms blocking time remains under provider control.

## Reproduce

Compile the main and test Java sources and copy resources as described in the project guide. Run the following commands from the root with Java 8 on PATH. The optional reader harness uses Python and PyMuPDF. For baseline table runs put baseline classes first and append the current test classes so only the measurement driver comes from this revision.

```sh
java -Xms64m -Xmx64m -cp target/classes:target/test-classes io.github.docweavekit.pdf.RoadmapProfile table 100000
java -Xms96m -Xmx96m -cp target/classes:target/test-classes io.github.docweavekit.pdf.ReportProfile
python3 tools/roadmap_profile.py
```

## Shadow and source matrix

One JVM per row, 64 MiB heap. Each shadow case uses identical content, 6 pt corners and 132 pt starting width. Unique widths grow by 0.025 pt per item. The file names encode mode, item count and reuse. Render time includes rasterization of all pages at 72 dpi. Objects exclude the xref free entry. Masks count luminosity states. Calls count mapped components or table rows. The code case starts from a String with 100,000 source lines plus a final newline and uses no mapper.

```text
file ms heap_bytes bytes pages calls objects masks render_ms
target/HARD-1-repeat.pdf 69 5382232 2012 1 1 7 0 1.7
target/HARD-1-unique.pdf 80 5382232 2012 1 1 7 0 1.06
target/HARD-100-repeat.pdf 123 16777216 32462 6 100 17 0 9.77
target/HARD-100-unique.pdf 175 16642416 116056 6 100 116 0 10.53
target/HARD-1000-repeat.pdf 319 18144728 311752 56 1000 117 0 90.31
target/HARD-1000-unique.pdf 328 19949592 1157217 56 1000 1116 0 95.37
target/VECTOR-1-repeat.pdf 70 5717808 3599 1 1 8 1 1.3
target/VECTOR-1-unique.pdf 69 5717808 3599 1 1 8 1 1.28
target/VECTOR-100-repeat.pdf 162 16777216 34029 6 100 18 1 22.53
target/VECTOR-100-unique.pdf 136 17263552 274694 6 100 216 100 26.18
target/VECTOR-1000-repeat.pdf 281 18071600 313121 56 1000 118 1 221.84
target/VECTOR-1000-unique.pdf 416 19222640 2745717 56 1000 2116 1000 296.15
target/GAUSSIAN-1-repeat.pdf 127 6122584 4965 1 1 9 1 1.37
target/GAUSSIAN-1-unique.pdf 130 6122584 4965 1 1 9 1 1.37
target/GAUSSIAN-100-repeat.pdf 155 16771072 35395 6 100 19 1 23.27
target/GAUSSIAN-100-unique.pdf 470 16777216 414163 6 100 316 100 31.67
target/GAUSSIAN-1000-repeat.pdf 309 18499336 314489 56 1000 119 1 225.64
target/GAUSSIAN-1000-unique.pdf 3255 19643696 4186089 56 1000 3116 1000 330.86
target/table-100000-repeat.pdf 1572 24743504 5714044 4167 100000 8339 0 2009.72
target/code-100000-repeat.pdf 1816 39709664 6697401 1961 0 3928 0 3624.19
```

The 1,000 identical VECTOR cards share a single luminosity mask. With varying dimensions the same job uses 1,000 masks. The Gaussian cost rises sharply for distinct dimensions. Prefer VECTOR for variable layouts. Exact-size caching retains up to 128 IDs and keys, with pixel buffers released after form emission. Nine-slice reconstruction would also need to handle asymmetric overlapping corner regions and seams. It is deferred until a measured workload justifies it.

The writer keeps PDF object offsets, page IDs, used glyphs and navigation metadata to finalize cross-references. Table rows and code visual lines are scoped to the current fragment and pending lookahead. The source String and the longest tokenized line are still resident. Do not infer constant memory across arbitrary page, glyph or destination counts.

## Reader acceptance

Run the tests with the fonts pinned in [the visual harness](../tools/README.md), then run `python3 tools/check_components.py`. OpenJDK 8u442 and OpenJDK 21 both passed 2,526 checks. The two bilingual component guide examples compiled and executed on Java 8. Poppler and MuPDF rendered 27 pages across the six new PDFs. The enterprise fixture verifies ordered source IDs, page subtotals and links. No desktop Acrobat, Preview or print-device test was performed.

The original 0aedb6e pixel comparison remains intentionally strict. It reports changed pixels on 11 pages in annual-report, attachments, flow and layout after changes to decoration metrics and rounded panel rendering. Page sizes, text, annotation rectangles and links were unchanged on those comparisons. Keep the original baseline for review and inspect the generated differences before adopting a new reference. Do not treat this as a pixel-identical release.
