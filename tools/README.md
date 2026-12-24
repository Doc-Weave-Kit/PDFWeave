# PDF regression and profiling

The optional visual job uses a full Git checkout, Java 8 or later on PATH, Python 3 and PyMuPDF 1.26.6. It adds no runtime dependencies. Set PDFWEAVE_TTF to DejaVuSans.ttf and PDFWEAVE_TTC to NotoSansCJK-Regular.ttc. Use PDFWEAVE_FACE=2 for simplified Chinese. The job verifies the exact font hashes listed in [visual_regression.py](visual_regression.py). Use the same font files on each platform.

Run the following from the repository root on each host.

```sh
python3 tools/check_reports.py
```

This compiles and runs the trusted baseline 8ca0afd and the working tree separately. The optional --base argument selects a different trusted local commit. Eleven reports are checked for page dimensions, extracted text, links, annotation rectangles and pixels. VisualCases compares the six P0 scenarios against explicit layout, and ReportOptions verifies debug pagination and links. Inspect target/visual-diffs for before/after images, pixel differences and JSON on failure. To compare existing runs directly, use python3 tools/visual_regression.py REFERENCE_DIRECTORY CANDIDATE_DIRECTORY.

After Maven test compilation, run the following command. On Windows, use a semicolon between classpath entries.

```sh
java -Xms96m -Xmx96m -cp target/classes:target/test-classes io.github.docweavekit.pdf.ReportProfile
```

The profile warms up four times and reports the median of nine runs of a 20-section report with 150 rows per section. It samples heap usage every 2 ms, reads JVM collection counters and times four jobs stopped while waiting inside a row mapper. The delay imposed by the mapper is recorded separately. Neither a sampling run nor a single host establishes a performance guarantee.
