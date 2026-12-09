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


## Play Console declarations
- **No Accessibility service, no draw-over-apps permission.** Nexa opens as the phone's digital assistant (VoiceInteractionService). Screen text comes from Android's own assist data when the user holds home, so none of the high-risk permissions Play reviews most strictly are used.
- **Foreground service:** dataSync only (keeps a task running while the user uses other apps). Provide a short demo video. Android 15 limits dataSync services to about 6 hours.
- **Voice interaction / assistant role:** user-selected in Android settings. Describe the feature and show the picker in a demo video.
- **Microphone permission:** voice input and Hey Nexa; audio is handled by Android speech recognition, not stored by Nexa.
- **AI-generated content policy:** each reply has a flag icon that opens an email report to the developer. Describe it in the form.
- **Data safety:** declare Audio (processed by the device speech service, not collected), Web addresses sent to VirusTotal when link safety is on, and App activity sent to the user's chosen AI provider. Nothing is collected by the developer.
- **Content rating:** AI chat that can generate user-directed content; answer the questionnaire accordingly.
- **Target audience:** 13 and over. Do not opt into Families.
- **Trademarks:** check that the name "Nexa" and the logo are not already registered in your category before publishing.
- **Play Protect warnings on test installs:** the CI APK is signed with a debug key and not from Play, so Android may warn about an unknown developer. Removing Accessibility and overlay access removes the main heuristics that flag assistant apps. A release signing key and Play internal testing remove the warning completely.
