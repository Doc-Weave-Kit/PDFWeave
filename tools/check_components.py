"""Reader checks after Checks.main. Requires Poppler and PyMuPDF outside the Java library."""
from pathlib import Path
import json
import re
import subprocess
import pymupdf as fitz

folder = Path("target")
for name in ("panel-comparison", "decorations", "cards", "code", "enterprise", "navigation"):
    path = folder / (name + ".pdf")
    text = subprocess.check_output(["pdftotext", "-layout", str(path), "-"], text=True)
    poppler = subprocess.run(["pdftoppm", "-scale-to", "400", str(path)],
                             stdout=subprocess.DEVNULL, stderr=subprocess.PIPE, check=True)
    assert not poppler.stderr, poppler.stderr
    with fitz.open(path) as doc:
        assert not doc.is_repaired
        for page in doc:
            assert page.get_pixmap().width > 0
        if name == "panel-comparison":
            assert len(doc) == 8 and text.count("Activity by hour") == 8
        if name == "navigation":
            assert doc.get_toc() == [[1, "Overview", 2], [2, "Details", 3]]
            assert sorted(link["page"] for link in doc[0].get_links()) == [1, 1, 2, 2]
            assert re.search(r"Overview\s+2\s+Details\s+3\s+Pages\s+4", text)
        if name == "code":
            assert text.count("public class Account {") == 2
            assert text.count("int total = 100;") == 2
        if name == "enterprise":
            found = [int(v) for v in re.findall(r"(?:East|West)\s+(\d+)\s+\d+", text)]
            assert found == list(range(1, 71)), found
            assert sum(map(int, re.findall(r"Subtotal\s+(\d+)", text))) == sum(found)
            assert all(link["page"] == 1 for link in doc[0].get_links())
            assert len(doc[0].get_links()) == 4
            assert json.loads((folder / "enterprise.json").read_text())["truncated"]
        print(name, len(doc), "pages passed")
warnings = fitz.TOOLS.mupdf_warnings()
if warnings:
    raise RuntimeError(warnings)
