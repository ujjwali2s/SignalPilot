"""Package local build outputs from the repository root, excluding local state and signing material."""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
import hashlib
import shutil
import re

ROOT = Path(__file__).resolve().parents[1]
VERSION = re.search(r"versionName '([^']+)'", (ROOT/"app/build.gradle").read_text())[1]
OUT = ROOT / "build/deliverables" / VERSION

def archive(name, members):
    path = OUT / ("SignalPilot-" + name + ".zip")
    with ZipFile(path, "w", ZIP_DEFLATED) as z:
        for source, target in members:
            z.write(source, target)
    with ZipFile(path) as z:
        assert z.testzip() is None and len(z.namelist()) == len(set(z.namelist()))
    return path

def tree(root):
    for p in sorted((ROOT/root).rglob("*")):
        if p.is_file() and not p.is_symlink() and p.suffix not in (".pyc",".log",".jks",".keystore",".p12",".pem",".key") and "__pycache__" not in p.parts:
            yield p, p.relative_to(ROOT)

def package():
    OUT.mkdir(parents=True, exist_ok=True)
    outputs = []
    for variant in ("standard","advanced"):
        for kind, folder, ext in [("debug","apk","apk"), ("release","bundle","aab")]:
            parent = ROOT / "app/build/outputs" / folder
            parent = parent / variant / kind if kind=="debug" else parent / (variant+"Release")
            source = parent / f"app-{variant}-{kind}.{ext}"
            with ZipFile(source) as z:
                assert z.testzip() is None
                if kind=="release":
                    assert not any(n.endswith((".RSA",".DSA",".EC")) for n in z.namelist())
            suffix = "-unsigned" if kind=="release" else ""
            path = OUT / f"SignalPilot-{variant.title()}{suffix}.{ext}"
            shutil.copyfile(source,path)
            outputs.append(path)
    roots = [".github","gradle","devices","app/src","core/src","radio/src","tools","desktop/src-tauri/src","desktop/src-tauri/icons"]
    files = [item for r in roots for item in tree(r)]
    for pattern in ("*.md","LICENSE","*.gradle",".gitignore","gradle.properties","gradlew*","*/build.gradle",
                    "desktop/*.py","desktop/*.json","desktop/*.jsx","desktop/*.css","desktop/*.html","desktop/*.md",
                    "desktop/src-tauri/Cargo.*","desktop/src-tauri/build.rs","desktop/src-tauri/tauri.conf.json"):
        files.extend((p,p.relative_to(ROOT)) for p in sorted(ROOT.glob(pattern)) if p.is_file())
    outputs.append(archive("source", files))
    outputs.append(archive("SDK", [(ROOT/"core/build/libs/core.jar","core.jar"),
        (ROOT/"radio/build/outputs/aar/radio-release.aar","radio-release.aar"),(ROOT/"README.md","README.md"),(ROOT/"LICENSE","LICENSE")]))
    desktop = [(p,p.relative_to(ROOT/"desktop")) for p,_ in tree("desktop/dist")]
    desktop += [(ROOT/"desktop"/n,n) for n in ("serve.py","README.md")]
    desktop.append((ROOT/"LICENSE","LICENSE"))
    outputs.append(archive("Desktop-Web", desktop))
    native = ROOT/"desktop/src-tauri/target/release/signalpilot-desktop.exe"
    if native.exists():
        members = [(native,native.name),(ROOT/"desktop/README.md","README.md"),(ROOT/"LICENSE","LICENSE")]
        loader = native.with_name("WebView2Loader.dll")
        if loader.exists():
            members.append((loader,loader.name))
        outputs.append(archive("Windows", members))
    shutil.copyfile(ROOT/"RELEASE.md",OUT/"RELEASE.md")
    outputs.append(OUT/"RELEASE.md")
    (OUT/"SHA256SUMS.txt").write_text("".join(hashlib.sha256(p.read_bytes()).hexdigest()+"  "+p.name+"\n" for p in outputs),encoding="utf8")
    print(OUT)
    for p in outputs:
        print(p.name,p.stat().st_size)

if __name__ == "__main__":
    package()
