# Website at accidetect.zagboom.ch

The website exists in German (`/`), English (`/en/`) and French (`/fr/`). Plesk at Metanet fetches the repo from GitHub and serves the `website/` folder under the subdomain. After every `git push` the site is updated automatically.

```
GitHub (public)  --push-->  webhook  -->  Plesk fetches the repo  -->  /accidetect.zagboom.ch/website  = document root
```

The other folders (core, app, docs) live on the server outside the document root and cannot be reached via the web.

## Changing texts

The pages in `website/` are generated; please do not edit them directly:

- `website-src/template.html`: structure and graphics, the same for all languages
- `website-src/de.py`, `en.py`, `fr.py`: all texts per language (the German and French files hold the website's German and French content and stay in those languages)
- `website/assets/site.css`, `site.js`: shared styling and script

After a change, run `python website-src/build.py` in the project folder. The script checks that all three languages have the same fields and copies the tracking map into `website/tracking/`. Then commit and push; Plesk does the rest.

## 1. GitHub repo

Done: `git@github.com:rodifra/AcciDetect.git`, public. Locally, pushes go over HTTPS (`https://github.com/rodifra/AcciDetect.git`); sign-in is handled by Git Credential Manager.

**Note, SHA-256:** the repo was created on GitHub in the new SHA-256 hash format. Older git versions cannot clone such repos. If Plesk reports an error such as "unsupported repository format" or "hash algorithm" when fetching, the server's git version is too old. There are two ways out:
- recreate the repo on GitHub in SHA-1 format and transfer the history, e.g. with `git fast-export | git fast-import`;
- ask Metanet whether a newer git version is available.

## 2. Plesk: create the subdomain

1. Log in to Plesk at Metanet: **Websites & Domains → zagboom.ch → Add Subdomain**.
2. Name `accidetect`, document root `accidetect.zagboom.ch/website`.
3. The DNS zone of zagboom.ch is at Metanet (`ns1/ns2.univers.metanet.ch`), so Plesk normally creates the DNS record for the subdomain itself.

## 3. Plesk: Git connection

1. Open **Git** in the subdomain, choose "Remote Git hosting" and enter `git@github.com:rodifra/AcciDetect.git`.
2. Plesk shows a **public SSH key**. Add it on GitHub in the repo under **Settings → Deploy keys → Add deploy key**. Read-only; do not tick "Allow write access".
3. Settings in Plesk:
   - **Deployment mode:** automatic
   - **Deployment path:** `accidetect.zagboom.ch`, the subdomain's folder. The repo's `website/` folder then ends up exactly in the document root.
   - **Branch:** `main`
4. **Webhook for automatic updates:** Plesk shows a webhook URL in the repository settings. Add it on GitHub under **Settings → Webhooks → Add webhook**, content type `application/json`, event "Just the push event".
5. Click **Pull now** or **Deploy** once.

## 4. HTTPS

**SSL/TLS Certificates → Let's Encrypt** for `accidetect.zagboom.ch`, and switch on "Redirect from HTTP to HTTPS".

## 5. Check

- `https://accidetect.zagboom.ch` shows the website.
- `https://accidetect.zagboom.ch/../README.md` and similar paths do **not** deliver project files.

## Notes

- **Privacy:** fonts are self-hosted in `website/fonts/` (SIL Open Font License); the website itself loads nothing from third parties. The privacy statement is on the website in the "Privacy" section.
- **Contact:** `accidetect@zagboom.ch` is shown on the website (Contribute, Privacy, footer). The address must exist at Metanet as a mailbox or forwarding.
- **Robots:** if the site should not yet appear in search engines, add `website/robots.txt` with `User-agent: *` / `Disallow: /`.

## Test tracking on the hosting (PHP)

The map web app runs at **https://accidetect.zagboom.ch/tracking/**. Its server is a PHP version of the Java tracker with the same interface, so no dedicated server is needed.

| Part | Location in the repo | public? |
|---|---|---|
| Map web app | `website/tracking/` (copied by `build.py` from `tools-tracker/.../web/`) | yes |
| Entry point | `website/tracking/api.php`, `.htaccess` (rewrites `api/v1/...`) | yes |
| Logic | `tracking-server/tracker.php` | no, outside the web folder |
| Admin token hash | `tracking-server/config.php` (only SHA-256, not the token) | no |
| Data | `tracking-data/` on the server, created on the first upload | no, not in the repo |

- **App:** the address `https://accidetect.zagboom.ch/tracking` is pre-filled. Each installation creates a random device ID of 32 characters; the ID is the key to the data of that device, so app and map need no token. Without parameters the map shows all pilots of the last 12 hours (`api/v1/live`); `tracking/?geraet=<ID>` adds the details of one device, as the link in the alarm SMS does.
- **Shared map:** every upload also updates a small summary per device in `tracking-data/live/<ID>.json` (display name, last position and state, recent events, track with at most 400 points). `api/v1/live` returns them under an alias derived from the ID, so the IDs stay secret.
- **Recordings:** after a flight the app uploads the compressed IGC file in parts of 1 MB to `api/v1/aufzeichnung`. They are stored in `tracking-data/aufzeichnungen/<ID>/<flight>.igc.gz`, are not reachable from the web and are deleted after 730 days. Uploads are refused when less than 2 GB of disk space is left. Estimate: about 3 MB per flight hour; check the space in Plesk under the subscription's statistics.
- **Limits:** without a token only IDs of 16–64 characters are accepted; at most 500 devices and 20 MB per device log. Logs are deleted after 30 days without new data.
- **Human check:** reading a log (the map) needs a cookie that the browser gets after solving a small proof-of-work task (`api/v1/challenge`, `api/v1/verify`, ALTCHA style, no third party). The signing key is created on first use as `tracking-data/.secret`. Uploads from the app need no check.
- **what3words (optional):** the SMS and the map always link to `what3words.com/<lat>,<lon>`, which shows the three words without any key. To have the words themselves in the SMS and on the map, store a what3words API key in `tracking-data/w3w.key` (one line, not in the repo). The tracker then answers `api/v1/w3w`.
- **Languages:** the map follows `?lang=de|fr|en` (set by the app and the website), otherwise the browser language.
- **Admin token:** only needed for the device list (`api/v1/geraete`) and for short device names (e.g. `tools-replay --device demo`). Stored locally in `tracking-token.txt` (not in the repo). New token: create the hash with
  `printf %s NEWTOKEN | sha256sum`, put it into `config.php`, commit and push.
- **Retention:** logs, archives and map summaries are deleted once a device has sent nothing for 30 days; recordings after 730 days (end of the test phase at the latest). Deletion on request: remove the device's files in `tracking-data/` and `tracking-data/aufzeichnungen/<ID>/` with the Plesk file manager.
- **Limits:** meant for a few test pilots. The map polls every 3 s; with many devices at the same time a web hosting plan gets tight.
- The Java tracker (`tools-tracker/`) remains available for local tests.
