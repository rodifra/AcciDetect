"""Generates the website in three languages from template.html and the text files de.py, en.py, fr.py.

Run (from the project folder):  python website-src/build.py
Output: website/index.html (DE), website/en/index.html, website/fr/index.html

The generated files are committed so that Plesk can serve them without a build step.
Python standard library only.
"""
import hashlib
import importlib.util
import json
import re
import sys
from pathlib import Path

SRC = Path(__file__).resolve().parent
OUT = SRC.parent / "website"
LANGS = [("de", "", "Deutsch"), ("en", "en/", "English"), ("fr", "fr/", "Français")]


def load(code):
    spec = importlib.util.spec_from_file_location(code, SRC / f"{code}.py")
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod.T, mod.ACCI


def main():
    template = (SRC / "template.html").read_text(encoding="utf-8")
    keys = set(re.findall(r"\{\{(\w+)\}\}", template))
    generated = {"lang", "root", "lang_links", "acci_json", "asset_v"}
    asset_v = hashlib.sha256(b"".join((OUT / "assets" / n).read_bytes() for n in ("site.css", "site.js"))).hexdigest()[:10]
    reference = None
    ok = True
    for code, sub, name in LANGS:
        texts, acci = load(code)
        missing = keys - generated - texts.keys()
        unused = texts.keys() - keys
        if missing or unused:
            print(f"[{code}] missing: {sorted(missing)}  unused: {sorted(unused)}")
            ok = False
            continue
        if reference is None:
            reference = acci
        elif [r[0] for r in acci["rows"]] != [r[0] for r in reference["rows"]] or len(acci["steps"]) != len(reference["steps"]):
            print(f"[{code}] modules or levels differ from German")
            ok = False
            continue
        links = "".join(
            f'<a href="/{s}" hreflang="{c}" lang="{c}" title="{n}"{" aria-current=\"page\"" if c == code else ""}>{c.upper()}</a>'
            for c, s, n in LANGS)
        values = dict(texts, lang=code, root="../" if sub else "", lang_links=links, asset_v=asset_v,
                      acci_json=json.dumps(acci, ensure_ascii=False))
        html = re.sub(r"\{\{(\w+)\}\}", lambda m: values[m.group(1)], template)
        target = OUT / sub / "index.html"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(html, encoding="utf-8", newline="\n")
        print(f"[{code}] {target.relative_to(OUT.parent)}")
    # Map web app of the test tracking: one source (tools-tracker), on the website under /tracking/
    web = OUT.parent / "tools-tracker" / "src" / "main" / "resources" / "web"
    for name in ("index.html", "app.js", "style.css"):
        (OUT / "tracking" / name).write_bytes((web / name).read_bytes())
    print("[tracking] website/tracking/ updated")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
