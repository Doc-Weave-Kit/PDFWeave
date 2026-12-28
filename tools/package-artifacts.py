from pathlib import Path
import xml.etree.ElementTree as ET
import zipfile, hashlib, shutil, os

out = Path("target/artifacts")
out.mkdir(parents=True, exist_ok=True)
for stale in out.glob("*-standalone-sources.zip"):
    stale.unlink()
sources = os.environ.get("BUILD_SOURCES", "").lower() == "true"
def read(p):
    return ET.parse(p / "pom.xml").getroot()
def field(x, k):
    return x.findtext("{*}" + k)
root = read(Path("."))
modules = [Path(m.text) for m in root.findall("{*}modules/{*}module")] or [Path(".")]
projects = {}
for p in modules:
    x = read(p)
    parent = x.find("{*}parent")
    group = field(x,"groupId") or (field(parent,"groupId") if parent is not None else None)
    name = field(x,"artifactId")
    projects[(group,name)] = (p,x)
def closure(key, seen):
    if key in seen:
        return
    seen.add(key)
    p,x = projects[key]
    for d in x.findall("{*}dependencies/{*}dependency"):
        if field(d,"scope") in ("test","system","import"):
            continue
        dep = (field(d,"groupId"),field(d,"artifactId"))
        if dep in projects:
            closure(dep,seen)

for key,(p,x) in projects.items():
    if field(x,"packaging") == "pom":
        continue
    name = key[1]
    parent = x.find("{*}parent")
    version = field(x,"version") or field(parent,"version")
    jar = p / "target" / (name + "-" + version + ".jar")
    shutil.copy2(jar,out / jar.name)
    if not sources:
        continue
    seen = set()
    closure(key,seen)
    entries = {}
    for dep in sorted(seen):
        base = projects[dep][0]
        for kind in ("java","resources"):
            source = base / "src/main" / kind
            for f in sorted(source.rglob("*")):
                if not f.is_file() or (kind == "java" and f.suffix != ".java"):
                    continue
                path = f.relative_to(source).as_posix() if kind == "java" else "resources/" + f.relative_to(source).as_posix()
                if path in entries:
                    raise RuntimeError("Duplicate source/resource path: " + path)
                entries[path] = f
    if not any(n.endswith(".java") for n in entries):
        raise RuntimeError("No Java sources for " + name)
    for notice in ("LICENSE","NOTICE"):
        if Path(notice).is_file():
            entries[notice] = Path(notice)
    archive = out / (name + "-standalone-sources.zip")
    with zipfile.ZipFile(archive,"w",zipfile.ZIP_DEFLATED) as z:
        for path,f in sorted(entries.items()):
            z.write(f,path)
    with zipfile.ZipFile(archive) as z:
        if z.testzip() is not None:
            raise RuntimeError("Corrupt archive " + str(archive))
with (out / "SHA256SUMS").open("w",encoding="ascii") as sums:
    for f in sorted(out.iterdir()):
        if f.suffix in (".jar",".zip"):
            sums.write(hashlib.sha256(f.read_bytes()).hexdigest()+"  "+f.name+"\n")
