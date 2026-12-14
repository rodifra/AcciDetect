"""Erzeugt die Website in drei Sprachen aus template.html und den Textdateien de.py, en.py, fr.py.

Aufruf (aus dem Projektordner):  python website-src/build.py
Ausgabe: website/index.html (DE), website/en/index.html, website/fr/index.html

Die erzeugten Dateien werden mit eingecheckt, damit Plesk sie ohne Build ausliefern kann.
Nur Python-Standardbibliothek.
"""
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
    generated = {"lang", "root", "lang_links", "acci_json"}
    reference = None
    ok = True
    for code, sub, name in LANGS:
        texts, acci = load(code)
        missing = keys - generated - texts.keys()
        unused = texts.keys() - keys
        if missing or unused:
            print(f"[{code}] fehlt: {sorted(missing)}  unbenutzt: {sorted(unused)}")
            ok = False
            continue
        if reference is None:
            reference = acci
        elif [r[0] for r in acci["rows"]] != [r[0] for r in reference["rows"]] or len(acci["steps"]) != len(reference["steps"]):
            print(f"[{code}] Bausteine oder Stufen weichen von Deutsch ab")
            ok = False
            continue
        links = "".join(
            f'<a href="/{s}" hreflang="{c}" lang="{c}" title="{n}"{" aria-current=\"page\"" if c == code else ""}>{c.upper()}</a>'
            for c, s, n in LANGS)
        values = dict(texts, lang=code, root="../" if sub else "", lang_links=links,
                      acci_json=json.dumps(acci, ensure_ascii=False))
        html = re.sub(r"\{\{(\w+)\}\}", lambda m: values[m.group(1)], template)
        target = OUT / sub / "index.html"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(html, encoding="utf-8", newline="\n")
        print(f"[{code}] {target.relative_to(OUT.parent)}")
    # Karten-Webapp des Test-Trackings: eine Quelle (tools-tracker), auf der Website unter /tracking/
    web = OUT.parent / "tools-tracker" / "src" / "main" / "resources" / "web"
    for name in ("index.html", "app.js", "style.css"):
        (OUT / "tracking" / name).write_bytes((web / name).read_bytes())
    print("[tracking] website/tracking/ aktualisiert")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
