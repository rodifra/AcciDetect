# Website auf accidetect.zagboom.ch

Die Website gibt es auf Deutsch (`/`), Englisch (`/en/`) und Französisch (`/fr/`). Plesk bei Metanet holt das Repo von GitHub und stellt den Ordner `website/` unter der Subdomain bereit. Nach jedem `git push` ist die Seite automatisch aktuell.

```
GitHub (privat)  --push-->  Webhook  -->  Plesk holt das Repo  -->  /accidetect.zagboom.ch/website  = Document Root
```

Die übrigen Ordner (Kern, App, Doku) liegen auf dem Server ausserhalb des Document Root und sind nicht über das Web erreichbar.

## Texte ändern

Die Seiten in `website/` werden erzeugt, bitte nicht direkt bearbeiten:

- `website-src/template.html`: Aufbau und Grafik, für alle Sprachen gleich
- `website-src/de.py`, `en.py`, `fr.py`: alle Texte je Sprache
- `website/assets/site.css`, `site.js`: gemeinsames Aussehen und Skript

Nach einer Änderung im Projektordner `python website-src/build.py` ausführen. Das Skript prüft, dass alle drei Sprachen dieselben Felder haben. Danach committen und pushen; Plesk übernimmt den Rest.

## 1. GitHub-Repo

Erledigt: `git@github.com:rodifra/AcciDetect.git`, privat. Lokal wird über HTTPS gepusht (`https://github.com/rodifra/AcciDetect.git`), die Anmeldung läuft über den Git Credential Manager.

**Achtung, SHA-256:** Das Repo wurde auf GitHub im neuen Hash-Format SHA-256 angelegt. Ältere git-Versionen können solche Repos nicht klonen. Falls Plesk beim Abrufen einen Fehler wie «unsupported repository format» oder «hash algorithm» meldet, ist die git-Version des Servers zu alt. Dann gibt es zwei Wege:
- das Repo auf GitHub im Format SHA-1 neu anlegen und die Historie übertragen, z. B. mit `git fast-export | git fast-import`;
- Metanet fragen, ob eine neuere git-Version verfügbar ist.

## 2. Plesk: Subdomain anlegen

1. Bei Metanet in Plesk anmelden: **Websites & Domains → zagboom.ch → Subdomain hinzufügen**.
2. Name `accidetect`, Document Root `accidetect.zagboom.ch/website`.
3. Die DNS-Zone von zagboom.ch liegt bei Metanet (`ns1/ns2.univers.metanet.ch`). Plesk legt den DNS-Eintrag für die Subdomain darum normalerweise selbst an.

## 3. Plesk: Git-Anbindung

1. In der Subdomain **Git** öffnen, «Remote-Git-Hosting» wählen und `git@github.com:rodifra/AcciDetect.git` eintragen.
2. Plesk zeigt einen **öffentlichen SSH-Schlüssel**. Diesen auf GitHub im Repo unter **Settings → Deploy keys → Add deploy key** eintragen. Nur Lesen, «Allow write access» nicht anhaken.
3. In Plesk einstellen:
   - **Bereitstellungsmodus:** Automatisch
   - **Bereitstellungspfad:** `accidetect.zagboom.ch`, der Ordner der Subdomain. Der Ordner `website/` des Repos landet dann genau im Document Root.
   - **Branch:** `main`
4. **Webhook für automatische Aktualisierung:** Plesk zeigt in den Repository-Einstellungen eine Webhook-URL. Diese auf GitHub unter **Settings → Webhooks → Add webhook** eintragen, Content type `application/json`, Ereignis «Just the push event».
5. Einmal **Jetzt abrufen** bzw. **Bereitstellen** klicken.

## 4. HTTPS

**SSL/TLS-Zertifikate → Let's Encrypt** für `accidetect.zagboom.ch` ausstellen und «HTTP auf HTTPS umleiten» einschalten.

## 5. Prüfen

- `https://accidetect.zagboom.ch` zeigt die Website.
- `https://accidetect.zagboom.ch/../README.md` und ähnliche Pfade liefern **keine** Projektdateien.

## Hinweise

- **Datenschutz:** Schriften liegen selbst gehostet in `website/fonts/` (SIL Open Font License), die Seite lädt nichts von Dritten. Die Datenschutzerklärung steht auf der Website im Abschnitt «Datenschutz».
- **Kontakt:** `accidetect@zagboom.ch` steht auf der Website (Mitmachen, Datenschutz, Fusszeile). Die Adresse muss bei Metanet als Postfach oder Weiterleitung existieren.
- **Robots:** Soll die Seite noch nicht in Suchmaschinen erscheinen, `website/robots.txt` mit `User-agent: *` / `Disallow: /` ergänzen.

## Test-Tracking auf dem Hosting (PHP)

Die Karten-Webapp läuft unter **https://accidetect.zagboom.ch/tracking/**. Der Server dazu ist eine
PHP-Version des Java-Trackers mit derselben Schnittstelle, damit kein eigener Server nötig ist.

| Teil | Ort im Repo | öffentlich? |
|---|---|---|
| Karten-Webapp | `website/tracking/` (wird von `build.py` aus `tools-tracker/.../web/` kopiert) | ja |
| Einstieg | `website/tracking/api.php`, `.htaccess` (leitet `api/v1/...` um) | ja |
| Logik | `tracking-server/tracker.php` | nein, ausserhalb des Web-Verzeichnisses |
| Token-Hash | `tracking-server/config.php` (nur SHA-256, nicht der Token) | nein |
| Daten | `tracking-daten/` auf dem Server, wird beim ersten Upload angelegt | nein, nicht im Repo |

- **App:** Server-Adresse `https://accidetect.zagboom.ch/tracking` und den Token eintragen.
- **Token:** liegt lokal in `tracking-token.txt` (nicht im Repo). Neuer Token: Hash mit
  `printf %s NEUERTOKEN | sha256sum` erzeugen, in `config.php` eintragen, committen und pushen.
- **Aufbewahrung:** Logs und Archive werden gelöscht, wenn ein Gerät 30 Tage nichts gesendet hat.
- **Grenzen:** Für einige Testpiloten gedacht. Die Karte fragt alle 3 s nach; bei vielen Geräten
  gleichzeitig wird ein Webhosting knapp.
- Der Java-Tracker (`tools-tracker/`) bleibt für lokale Tests bestehen.
