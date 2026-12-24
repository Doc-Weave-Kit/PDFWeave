"""One cold JVM per measurement. Requires test classes and optional PyMuPDF."""
import itertools
import os
from pathlib import Path
import subprocess
import time
import pymupdf

classpath = os.getenv("PDFWEAVE_CP", os.pathsep.join(["target/classes", "target/test-classes"]))
print("file ms heap_bytes bytes pages calls objects masks render_ms", flush=True)
cases = list(itertools.product(["HARD", "VECTOR", "GAUSSIAN"], ["1", "100", "1000"], ["repeat", "unique"]))
for case in cases + [("table", "100000"), ("code", "100000")]:
    output = subprocess.check_output(["java", "-Xms64m", "-Xmx64m", "-cp", classpath,
        "io.github.docweavekit.pdf.RoadmapProfile", *case], text=True).strip()
    path = Path(output.split()[0])
    with pymupdf.open(path) as doc:
        started = time.perf_counter()
        for page in doc:
            page.get_pixmap(matrix=pymupdf.Matrix(1, 1))
        elapsed = round(1000 * (time.perf_counter() - started), 2)
        masks = sum("/Luminosity" in doc.xref_object(i) for i in range(1, doc.xref_length()))
        print(output, doc.xref_length()-1, masks, elapsed, flush=True)
