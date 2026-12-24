"""Compare two directories produced by Checks. Run from the repository root."""
import argparse
import hashlib
import json
import os
import platform
from pathlib import Path

import pymupdf as pdf

FONTS = {
    "PDFWEAVE_TTF": "57f73e11f51999432bf7ab22ce55b6f945d5eca1bf824404cfa9ec2e3718c84e",
    "PDFWEAVE_TTC": "b76b0433203017ca80401b2ee0dd69350349871c4b19d504c34dbdd80541690a",
}
REPORTS = "annual-report attachments branches canvas flow fonts images layout ledger mixed svg-modes".split()


def describe(page):
    return {
        "dimensions": list(page.rect),
        "text": page.get_text(),
        "links": [(link["kind"], list(link["from"]), link.get("uri"), link.get("page"))
                  for link in page.get_links()],
        "annotations": [(a.type[0], list(a.rect)) for a in page.annots()],
    }


def compare(before, after, out, failures):
    with pdf.open(before) as ref, pdf.open(after) as new:
        if len(ref) != len(new):
            failures.append(f"{after.name} page counts {len(ref)} / {len(new)}")
        for i, (a, b) in enumerate(zip(ref, new), 1):
            old, fresh = describe(a), describe(b)
            x, y = a.get_pixmap(), b.get_pixmap()
            if old == fresh and x.samples == y.samples:
                continue
            stem = out / f"{after.stem}-{i}"
            failures.append(str(stem))
            x.save(str(stem) + "-expected.png")
            y.save(str(stem) + "-actual.png")
            if (x.width, x.height) == (y.width, y.height):
                data = bytes(abs(q-r) for q, r in zip(x.samples, y.samples))
                pdf.Pixmap(pdf.csRGB, x.width, x.height, data, False).save(str(stem)+"-delta.png")
            stem.with_suffix(".json").write_text(
                json.dumps({"expected": old, "actual": fresh}, ensure_ascii=False, indent=2), encoding="utf8")
        return len(ref)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("reference", type=Path)
    parser.add_argument("candidate", type=Path, nargs="?", default=Path("target/examples"))
    parser.add_argument("--out", type=Path, default=Path("target/visual-diffs"))
    args = parser.parse_args()
    if pdf.VersionBind != "1.26.6" or os.getenv("PDFWEAVE_FACE") != "2":
        parser.error("Use PyMuPDF 1.26.6 and PDFWEAVE_FACE=2")
    for var, digest in FONTS.items():
        path = Path(os.getenv(var, ""))
        if not path.is_file() or hashlib.sha256(path.read_bytes()).hexdigest() != digest:
            parser.error(f"Set {var} to the pinned font with SHA-256 {digest}")
    if args.reference.resolve() == args.candidate.resolve():
        parser.error("Generate the reference and candidate separately")
    args.out.mkdir(exist_ok=True, parents=True)
    failures = []
    pages = 0
    for name in REPORTS:
        pages += compare(args.reference / (name+".pdf"), args.candidate / (name+".pdf"), args.out, failures)
    fixtures = compare(args.candidate/"expected.pdf", args.candidate/"computed.pdf", args.out, failures)
    with pdf.open(args.candidate/"options.pdf") as clean, pdf.open(args.candidate/"options-debug.pdf") as marked:
        if len(clean) != len(marked) or any(a.rect != b.rect or describe(a)["links"] != describe(b)["links"]
                                            for a, b in zip(clean, marked)):
            failures.append("Debug overlay changed pagination or links")
    if failures:
        raise SystemExit("\n".join(failures))
    print(platform.system(), pdf.VersionBind, pages, "reference pages and", fixtures, "fixture pages matched")


if __name__ == "__main__":
    main()
