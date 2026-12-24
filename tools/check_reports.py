"""Build the trusted Git baseline and working tree in temporary directories."""
import argparse
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
BASE = "8ca0afd4babab754f50ec2477cb4538382321c73"


def run(*args, cwd=ROOT):
    subprocess.run([str(x) for x in args], cwd=cwd, check=True)


def build(folder):
    classes = folder / "target/test-classes"
    classes.mkdir(parents=True)
    resources = folder / "src/main/resources"
    if resources.is_dir():
        shutil.copytree(resources, classes, dirs_exist_ok=True)
    sources = sorted(path.relative_to(folder) for path in (folder/"src").rglob("*.java"))
    run("javac", "-encoding", "UTF-8", "-d", "target/test-classes", *sources, cwd=folder)
    run("java", "-Djava.awt.headless=true", "-cp", "target/test-classes",
        "io.github.docweavekit.pdf.Checks", cwd=folder)
    return folder / "target/examples"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", default=BASE, help="Trusted local commit to compile and run")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory() as temp:
        before, after = Path(temp)/"before", Path(temp)/"after"
        archive = Path(temp)/"base.zip"
        run("git", "archive", "--format=zip", "--output", archive, "--end-of-options",
            args.base, "src", "examples")
        with zipfile.ZipFile(archive) as data:
            data.extractall(before)
        for name in ("src", "examples"):
            shutil.copytree(ROOT / name, after / name)
        run(sys.executable, ROOT/"tools/visual_regression.py", build(before), build(after))


if __name__ == "__main__":
    main()
