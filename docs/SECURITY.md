# Nexa pre-launch audit

Checked against the "20 things before launching" list and the legal checklist. Last reviewed 2027-01-02.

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
| Children (COPPA) | `Legal.kt` states 18+ in Terms, Privacy and Usage Policy; this line previously said 13+, which was stale and has been corrected to match. |
| Licenses | FreeLLMAPI, nodejs-mobile, Geist and Vosk (Apache 2.0, bundled English model) are open source. Notices collected in `native-app/THIRD_PARTY_NOTICES.md`; keep them in the store listing too. No stock images. |
| Privacy policy | `native-app`'s `Legal.kt` is the real, current in-app text (Privacy, Terms, Consumer Terms, AUP, Responsible Disclosure, Copyright, Features, Credits). The repo-root `docs/privacy.html`/`docs/terms.html` and `pocket-code/public/privacy.html`/`terms.html` are stale leftovers from an earlier web build and are not shown anywhere in the native app; remove or clearly mark them before publishing so nobody mistakes them for the real policy. `63gamerxd@gmail.com` is the address actually wired into the app's feedback/report/thumbs buttons and Legal.kt's contact line, so it is live, not a placeholder — keep it current. |
| Payments, accounts, email | None. |
| Emergency stop for Full Device Control | The composer's send button turns into a Stop button (`square` icon) whenever Nexa is busy, including mid screen-control session, and calls `AppState.stop()` immediately. A risky on-screen action also self-halts after 3 skipped prompts with nobody answering (`Screen.kt: noteSkip`). No separate "Emergency Stop" label exists, but the control is always visible and one tap away during any run. |
| Real-brand / trademark reproduction | The system prompt has no rule yet against precisely reproducing a real product's trademarked design (logo, bottle shape, packaging) in a generated 3D model or image; added one. |

Still to do by the publisher: signing secrets, Pages for `/docs`, contact email, store screenshots, Data safety form (answers are in `store/listing.md`), and deciding whether to delete the stale `docs/*.html`/`pocket-code/public/*.html` pages.
