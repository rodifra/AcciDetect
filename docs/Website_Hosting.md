# Website auf accidetect.zagboom.ch

Die Website besteht aus einer einzigen Datei, `website/index.html`. Plesk bei Metanet holt das Repo von GitHub und stellt den Ordner `website/` unter der Subdomain bereit. Nach jedem `git push` ist die Seite automatisch aktuell.

```
GitHub (privat)  --push-->  Webhook  -->  Plesk holt das Repo  -->  /accidetect.zagboom.ch/website  = Document Root
```

Die übrigen Ordner (Kern, App, Doku) liegen auf dem Server ausserhalb des Document Root und sind nicht über das Web erreichbar.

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

- **Datenschutz:** Die Seite lädt Schriften von Google Fonts. Dabei geht die IP-Adresse der Besucher an Google. Für das Schweizer Datenschutzgesetz ist das meist vertretbar, sauberer sind aber selbst gehostete Schriften (zwei `.woff2`-Dateien in `website/`). Das lässt sich auf Wunsch umstellen.
- **Impressum:** Für eine nicht-kommerzielle Seite in der Schweiz besteht keine Impressumspflicht wie in Deutschland. Eine Kontaktmöglichkeit, z. B. eine E-Mail-Adresse, ist trotzdem sinnvoll für «Mitarbeit willkommen».
- **Robots:** Soll die Seite noch nicht in Suchmaschinen erscheinen, `website/robots.txt` mit `User-agent: *` / `Disallow: /` ergänzen.
