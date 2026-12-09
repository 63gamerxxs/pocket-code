# Google Play listing for Nexa

**App name:** Nexa: AI Chat
**Short description (80):** A private AI chat app with a built-in free model gateway. Your chats stay on your phone.
**Full description:**
Nexa is a clean, fast AI assistant for Android.

• Built-in FreeLLMAPI gateway: add free provider keys and Nexa picks a working model for you
• Your chats, notes and keys stay on your phone. No account, no ads, no tracking
• Connectors: let Nexa use your apps, with a prompt before each action
• Skills: add instruction packs from Discover or GitHub
• Attach files and photos, type with your voice, pick the model and effort for each chat
• Make it yours: themes, accent and background colours, background image with blur, adjustable corner roundness

Nexa needs an internet connection and at least one provider key (free keys are available from several providers).

**Category:** Productivity. **Tags:** AI, chat, assistant.
**Privacy policy URL:** https://63gamerxxs.github.io/pocket-code/privacy.html (after GitHub Pages is on)
**Terms URL (optional):** https://63gamerxxs.github.io/pocket-code/terms.html

## Data safety form (answers)
- Data collected by the developer: none. Data is not shared with the developer.
- Data sent off the device: chat text and attachments go to the AI provider the user configures; this is user-initiated and described in the policy. Declare "App activity / messages" and "Files" as shared with third parties for app functionality, not collected, optional.
- Encrypted in transit: yes (HTTPS), except traffic to 127.0.0.1 inside the phone.
- Users can request deletion: yes, Settings, Delete all data.
- Ads: none. Account creation: none.

## Content rating
Answer the IARC questionnaire honestly: AI chat that can produce user-generated content; no violence/sexual content by design.

## Assets you must supply
Phone screenshots (at least 2), a 512×512 icon (the launcher icon works), and a 1024×500 feature graphic.

## Before you publish
1. Replace 63gamerxd@gmail.com in docs/privacy.html and Legal.kt with your real email.
2. Personal developer accounts created after Nov 2023 must run a closed test with 12+ testers for 14 days before applying for production.
3. Declare AI-generated content and fill the Data safety form with the answers above.


## Play Console declarations (required for the permissions Nexa uses)
- **Accessibility API declaration:** Nexa is an AI assistant, not an accessibility tool for disabilities. Google reviews this closely and often rejects non-accessibility use. Core purpose to state: optional screen text for the floating assistant, and Back-button long press to open it. The in-app prominent disclosure and consent screen is built (Tools, Assistant, Screen reading). Record a short demo video showing the disclosure, the setting being turned on, and the feature. If the declaration is refused, ship a build without NexaAccess (and the Back-hold feature) or without the service in the manifest.
- **Display over other apps (SYSTEM_ALERT_WINDOW):** floating assistant button and panel. Explain it is user-enabled and off by default.
- **Foreground services:** dataSync (keeps a task running while you use other apps) and microphone (Hey Nexa wake phrase, only when the user turns it on). Provide a demo video of each. Note that Android 15 limits dataSync services to about 6 hours.
- **Voice interaction / assistant role:** the app can be picked as the default digital assistant by the user.
- **Microphone permission:** voice input and Hey Nexa; audio is handled by Android speech recognition, not stored by Nexa.
- **AI-generated content policy:** the app has an in-app way to report a reply (flag icon under each reply, opens an email to the developer). Describe it in the form.
- **Data safety:** also declare Audio (processed by the device speech service, not collected), Web addresses sent to VirusTotal when the user turns on link safety, and App activity sent to the user's chosen AI provider. Nothing is collected by the developer.
- **Content rating:** AI chat that can generate unmoderated user content; answer the questionnaire accordingly.
- **Target audience:** 13 and over. Do not opt into Families.
- **Trademarks:** check that the name "Nexa" and the logo are not already registered in your category before you publish; "Nexa" is a common name used by other products.
