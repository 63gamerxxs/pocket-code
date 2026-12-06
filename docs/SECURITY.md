# Nexa pre-launch audit

Checked against the "20 things before launching" list and the legal checklist. Last reviewed 2026-12-05.

| Item | Status |
|---|---|
| No secrets in code or git history | Nothing hard-coded. Keys are entered by the user. Run the GitHub secret scan before publishing. |
| Secrets encrypted at rest | Provider keys and connector tokens use Android Keystore AES-GCM (`Crypto.kt`). |
| HTTPS only | Cleartext is allowed only for 127.0.0.1 and localhost (the in-app engine and the sign-in return page). |
| Local engine reachable only from the phone | FreeLLMAPI binds to loopback; the sign-in return server binds to 127.0.0.1 and closes after one request. |
| SQL injection | The app builds no SQL. The bundled engine uses parameterized queries (better-sqlite3). |
| Input validation | Connector addresses must parse as https URLs. Attachments are size and type limited. |
| Rendered content | Replies are rendered as text, never as HTML. Links are opened by the system. |
| Dependencies | `native.yml` runs a dependency scan step; review it before each release. |
| Analytics, cookies, ads | None. Fonts are bundled. The only third-party requests are the ones the user triggers (AI provider, connector, GitHub for skills, connector icons from the service's own domain). |
| Children (COPPA) | The welcome gate and Terms state 13+. |
| Licenses | FreeLLMAPI, nodejs-mobile and Geist are open source. Keep their notices in the store listing. No stock images. |
| Privacy policy | `docs/privacy.html` and `Legal.kt`. Replace `63gamerxd@gmail.com` before publishing. |
| Payments, accounts, email | None. |

Still to do by the publisher: signing secrets, Pages for `/docs`, contact email, store screenshots, Data safety form (answers are in `store/listing.md`).
