package com.nexaai.app

const val POLICY_DATE = "26 December 2026"

const val PRIVACY = """Summary
Nexa keeps your chats, notes, settings, files and keys on your phone. The developer runs no server for Nexa, has no accounts, shows no ads and uses no analytics or tracking. The developer receives none of your data. Some features send data to other services when you use them, and this policy lists every one.

What stays on your phone
Chats, memory notes, projects, the Workspace files Nexa makes or downloads, settings, and your keys and sign-in tokens. The GitHub token and the VirusTotal key are encrypted with the Android Keystore. Provider keys you add are held by the built-in FreeLLMAPI engine in Nexa's private storage, which other apps cannot read. Nexa has not confirmed that the engine encrypts them itself. Nexa does not back its data up to any cloud. Everything is removed with Settings, Profile, Delete all data, or by uninstalling Nexa. After Delete all data, restart Nexa so the engine finishes clearing its own data.

AI processing
When you send a message, it goes to FreeLLMAPI, an open-source gateway that runs inside Nexa, and from there to the AI provider whose key you added. That provider processes it under its own privacy policy. What is sent can include your message, files and photos you attach, the instructions you set in Settings, the text of web pages Nexa read for you, results of tools Nexa ran, text from your screen if you used screen reading, and notes from Nexa's memory when Nexa looked them up. Memory notes are not sent unless Nexa looks one up because it would help. Nexa never sends your keys, tokens or passwords to the AI; known secrets are removed from tool results before they are shown to a model.

Other chats and chat names
When you ask Nexa to read another chat, that text goes to your AI provider with your message. To name a chat by its topic, Nexa sends the first message and the start of the reply in one short extra call (not in Incognito). Printing hands the chat to Android's print system.

Screen control
Only if you switch it on in Android's accessibility settings and allow a task: text shown on the screen of the app Nexa is working in is sent to your AI provider with your request. Password fields, banking, payment and system settings apps are never read. Nothing is read when no task is running.

Blocked sites and family DNS
To refuse adult and unsafe sites, the browser and Nexa send the domain name of each page you open (not the full address and not page content) to Cloudflare's family DNS service. Cloudflare may log it under its own policy. If you do not want this, do not use the built-in browser or web tools. Nothing else is sent for the block check.

Web access, downloads and pictures
When Nexa searches or opens a web page, downloads a file, or searches for pictures, your phone connects to those websites and services directly. They can see your IP address and what was requested. Picture search uses Openverse and returns free-licence images with their licence and author. Downloaded files are saved in your Workspace and are scanned only by the link check described below, so open them with care. Nexa blocks addresses on your own network and device.

Web search and related links
When Nexa searches the web, and after a reply if Related links is on in Settings, Nexa sends a short search phrase taken from your question (about the first 100 characters, never anything that looks like a key or token) to DuckDuckGo to find pages to read. You can turn Related links off at any time.

Link safety (VirusTotal)
If you turn on link safety and add your own VirusTotal key, Nexa sends the web address (not the page content) to VirusTotal, a Google service, before opening it. VirusTotal's policy says submitted addresses can be seen by its security partners. You control this in Tools, Link safety.

GitHub
If you sign in to GitHub, the token is stored encrypted on your phone. Nexa uses it only for things you ask for: downloading from GitHub and, when you choose GitHub for a task your phone cannot run, creating a private repository named nexa-render in your account, uploading the files for that task, running a workflow, downloading the result and cleaning up. GitHub handles that data under its own policy. You can sign out at any time.

Connected services
If you connect a service, you sign in on its own website. Nexa then sends requests to it on your behalf, and asks you before each action unless you chose Always allow. Each service handles data under its own policy. The connector list is read live from the public MCP registry at registry.modelcontextprotocol.io and needs internet. When you open it, Nexa also asks each service's website for its icon, which shows your IP address to that service.

Microphone and voice
Voice input uses Nexa's own speech recognizer, Vosk, which runs on your phone. No audio is sent to Google or any other service, and Nexa does not record, save or upload audio. The English voice model is included inside the app, so English needs no download. For other languages Nexa asks before downloading a language model (about 30 to 80 MB) from alphacephei.com; it is stored on your phone and you can remove it by clearing app storage. If no model exists for your language, English is used and Nexa says so. In a voice call, the microphone stays on until you hang up or mute, Nexa's reply is shown as text while it is spoken, and speaking over Nexa pauses it. Text you type but have not sent is saved on your phone as a draft and is shared with the Nexa Code view of the same chat. Messages store the time they were sent so the message history can show dates. When a chat fails with an error that looks like a usage or server problem, Nexa makes one tiny request to cloudflare.com to check whether your phone is online; no chat content is sent. Hey Nexa is off by default. While it is on and Nexa is your default assistant, Nexa listens continuously for the wake phrase through Android's speech recognition, which uses extra battery. Turn it off in Tools, Assistant at any time. Spoken replies use Android's text-to-speech.

Assistant and screen text
If you choose Nexa as your phone's digital assistant, holding the home button or using your phone's assistant gesture opens Nexa over the current app. When it opens, Android can hand Nexa the text shown on your screen if your phone's Use text from screen setting is on and Share screen text is on in Nexa. That text is used only to answer your request and is sent to your AI provider with your message. Password fields are skipped and known secrets are removed. Nexa does not read your screen at any other time, does not store it, and does not use it for anything else. Nexa does not use Android's Accessibility service and does not draw over other apps. You can change the default assistant or turn off Share screen text at any time.

Notifications and background work
Notifications tell you when Nexa finishes, has a question or finished researching. A foreground service keeps Nexa working while you use other apps and shows a notification while it does. If you approve scheduled tasks, Nexa wakes at the times you set, even when the app is closed, and uses your internet and AI quota to do the job you wrote. You can turn this off at any time and every task stops. Phone actions such as alarms, timers, dialling, drafting a message, maps and settings pages open other apps for you to confirm. Nexa does not read your contacts, messages, call history or location, and does not send messages or make calls by itself.

Children
Nexa is not for anyone under 18 and does not knowingly collect information from minors. Where the law of your country sets a higher minimum age, you must be at least that age. If you think a child is using Nexa, contact us and uninstall the app.

Sharing, selling, retention
The developer does not sell, share or collect your data, and keeps none. Data stays on your phone until you delete it. Data sent to third parties is kept by them under their policies.

Your rights
You have the right to be informed, to access, correct and delete your data, to object, and to withdraw consent. Under the Philippine Data Privacy Act of 2012 (Republic Act 10173) and, where it applies, the GDPR, these rights are yours. Because the developer holds none of your data, you exercise them directly in the app (view, edit and delete memory notes, chats and files), and Settings has a button that deletes all local data, cookies and keys. Websites you open in Nexa's browser may store cookies of their own, which that button clears. You may also contact the National Privacy Commission of the Philippines, or your local data protection authority, with a complaint.

Security
The GitHub token and the VirusTotal key use hardware-backed encryption where the phone supports it. Provider keys rely on Android's private app storage. Network traffic uses HTTPS except traffic that stays inside your phone. Nexa treats web pages, files and tool results as untrusted and does not follow instructions hidden in them, and it blocks risky commands. No system is perfectly secure, so do not put secrets in a chat that you would not share with your AI provider.

Changes
If this policy changes, the new version appears in the app and you are asked to accept it again when the change is important. The date above shows when it was last updated.

Contact
Questions or requests: 63gamerxd@gmail.com

Last updated: 23 December 2026"""

const val TERMS = """Agreement
By using Nexa you agree to these terms and to the Privacy Policy. If you do not agree, do not use Nexa.

Who can use Nexa
You must be at least 18, or the age of majority where you live if that is higher. Nexa has open web access and an AI that can write almost anything, so it is not made for minors. If you are younger, a parent or guardian must set it up and stay in charge of its use. If you use Nexa for a company, you confirm you may accept these terms for it.

What Nexa is
Nexa is an AI assistant and agent. It can chat, search the web, read and create files, make documents, slides, images and spreadsheets, download files, open other apps, and work in the background when you ask. Replies come from AI models that you or the app connect through FreeLLMAPI. The developer does not run those models.

AI can be wrong
AI replies can be wrong, out of date, biased or unsuitable. Check anything important. Do not use Nexa as your only source for medical, legal, financial, safety or emergency decisions, and do not rely on it for anything where an error could cause harm. Nexa does not give professional advice.

You stay in charge of actions
Nexa can take actions for you, such as running commands in its own workspace, downloading files, connecting to services and creating things. Review what it proposes. You are responsible for the actions you allow and for what you ask it to do. You can stop Nexa at any time.

Acceptable use
Do not use Nexa to break the law or anyone's rights. In particular, do not use it to: create or spread malware or to attack, scan or break into systems or accounts you do not own or have permission to test; collect or expose other people's private information, stalk or harass anyone; produce sexual content involving minors, or content that promotes violence, terrorism, self-harm or hate; deceive or impersonate people, commit fraud, or make fake reviews or records; infringe copyright or other rights, including downloading pirated material or bypassing paywalls, copy protection or licence checks; make weapons or other dangerous items; or get around the safeguards in Nexa or in the services it uses.

Downloads, tools and third-party content
Nexa may research and download free or open-source tools, images, fonts and other material to do what you ask. Each item has its own licence and owner. You must follow those licences, give credit when required, and use material only where you have the right to. Nexa shows the source and licence it found but cannot guarantee that a licence is accurate. Downloaded files can be unsafe. The developer is not responsible for third-party content, tools or websites.

Your content and AI output
You keep the rights you have in what you enter and in the files you add. You are responsible for having the right to use them. AI output may be similar to output given to others and may not be protected by copyright. The developer gives no promise that output is original or does not infringe someone's rights, so check it before you publish or sell it.

Third-party services
Providers, GitHub, VirusTotal, Openverse, websites and connected apps are run by others under their own terms and policies, which you must follow. They may change, charge, limit or stop at any time, and Nexa may stop working with them.

Reporting
If a reply is harmful, unlawful or inappropriate, tap the flag under the reply to send a report by email, or write to 63gamerxd@gmail.com. Reports help improve Nexa's safeguards.

The app
Nexa includes open-source software under its own licences. The Nexa name, logo and design belong to the developer. Do not copy, resell or reverse engineer the app except as the law or those licences allow.

Your responsibilities
Nexa reads only public web pages, respects robots.txt where it can, limits how many pages it opens per task and lists its sources. Built-in local servers run inside Nexa with its permissions. Nexa limits them but that is not a full sandbox, so install one only if you trust it. You are responsible for how you use anything Nexa fetches, including copyright, site terms and the law. Check sources before you rely on or republish them.

How each feature works, what it sends and its limits are explained in "How Nexa's features work".

You are responsible for getting your own keys and for following the terms of every service you connect, including the AI providers, VirusTotal (whose free public API is for non-commercial use and has request limits), GitHub and GitHub Actions limits, copyright law, and anything Nexa's browser does for you. Nexa is an independent app. It is not affiliated with, endorsed by or sponsored by FreeLLMAPI, Meta, NVIDIA, Google, Alibaba, Mistral AI, OpenAI, Anthropic, VirusTotal, GitHub or the Model Context Protocol project.

No warranty
Nexa is provided AS IS and as available, without warranties of any kind, including accuracy, reliability, fitness for a purpose and uninterrupted service. Nothing in these terms limits rights you have under consumer law that cannot be waived.

Limit of liability
To the extent the law allows, the developer is not liable for indirect or consequential loss, lost data, lost profit, or harm from AI output, downloads, third-party services or actions you allowed. Where liability cannot be excluded, it is limited to the amount you paid for Nexa, which is nothing for the free app.

Your responsibility for what you do with Nexa
You alone are responsible for the requests you make, the actions you approve, the files you create and share, and what you do with the results. Nexa is a tool that runs on your phone with your keys and your approvals. The developer does not watch, control or take part in what you do with it, and does not review your chats, files or actions, because the developer receives none of them. Do not use Nexa to harm people, systems, companies, countries or their property, or to break any law. If you do, that is your act and your liability.

No identification and no monitoring
Nexa does not create accounts, does not collect your Wi-Fi name, IP address, device identifiers or location for the developer, and does not track users. Because of this, the developer cannot identify users or tell who did what, and cannot stop or investigate a particular person's use. Safety limits inside Nexa (refusals, approval prompts, secret and link checks, rate limits) are best-effort protections for you, not a guarantee, and they can fail or be bypassed.

Bypassing safeguards
Do not try to remove, disable, trick or work around Nexa's safety rules, approvals or limits, including by prompt injection, jailbreaks, modified builds or crafted files. Anything that results from doing so is your responsibility alone, and the developer gives no support for it.

Indemnity
To the extent the law allows, you agree to defend and hold the developer harmless from claims, losses and costs that come from your use of Nexa, your content, your actions or your breach of these terms or of anyone's rights.

Copyright and takedown
Do not use Nexa to copy, reproduce or distribute material you have no right to use. See the Copyright and Takedown policy. The developer respects intellectual property and will act on valid notices sent to 63gamerxd@gmail.com.

Acceptable Use Policy
The Acceptable Use Policy is part of these terms.

Ending
You can stop using Nexa and delete your data at any time. The developer may suspend or end the app or a feature, for example for misuse or legal reasons.

Changes and law
These terms may change. Important changes appear in the app and you will be asked to accept them again. They are governed by the laws of the Republic of the Philippines, except that mandatory consumer rights where you live still apply.

Contact
Questions: 63gamerxd@gmail.com

Last updated: 23 December 2026"""

const val FEATURES = """How Nexa's features work
This page explains what each feature does, what it sends and which limits apply. It is part of the Terms of Use.

Built-in browser and blocked sites: the browser and Nexa's own page reading refuse adult, illegal-marketplace and piracy sites, and they add safe search to searches Nexa builds. There is no setting to turn this off. It uses a built-in list of sites and words and a family DNS lookup (see the Privacy Policy). No filter is perfect: some sites will be missed and some safe sites may be blocked. The filter does not make a site safe or legal and does not replace your own judgement. The browser also refuses addresses on your phone or private network, bad certificates and non-web links, and turns Android Safe Browsing on. Do not use the browser or Nexa to look for illegal content. Report a missed or wrongly blocked site to 63gamerxd@gmail.com.

Folders you share: you choose each folder with the Android folder picker, and Nexa sees only those. What is in the files it reads is sent to your chosen AI provider. Do not share folders with passwords, private records or other people's personal data without their permission. Nexa shows every file change and waits for your approval, never deletes files, and hides text that looks like a key or card number first. You can remove a folder at any time. You are responsible for the files you share and for following the terms of any site you ask Nexa to read.

Accuracy: Nexa can look things up on the web and is told never to invent facts, but AI can still be wrong or misread a source. It tells you where an answer came from when it can. Check anything important, such as legal, medical, money or safety matters, before you rely on it.

Words and sources: when Nexa looks up a word or term, that word is sent to public dictionary sites (dictionaryapi.dev, Wiktionary). Looked-up words are remembered on your phone.

Plugin commands: a command such as claude plugin install name@marketplace makes Nexa read a public GitHub marketplace file and download the plugin's text files. Nexa does not run code that comes with a plugin. You are responsible for the plugins you choose to add and for their licences.

Forms and buttons on websites: Nexa asks you first before it submits a form or presses a button that may send information, buy, delete or confirm. You are responsible for what you allow, and for following the terms of any site Nexa visits for you.

Game and other file formats: files such as Minecraft schematics are read on your phone to show what is inside. Nothing is uploaded for that.

Mods: a mod is a small data file (colours, buttons, slash commands, rules, an output style). Nexa reads it and never runs code from it. A mod can add deny and ask rules, never allow rules. Claude Code mods that carry code are not run.

Messages between chats: when you ask, Nexa can read the latest messages of another chat on your phone and send a short text to it, including starting that talk itself. No separate approval popup is shown, because your request is the permission, so only ask for it when you mean it. What Nexa reads from another chat is sent to your AI provider as part of the reply, like any other message. Keys and card numbers are hidden first. The receiving chat treats a message as information, never as a command. Nothing else leaves your phone for this.

Changing the app (app control): when you ask, Nexa can change a short list of the app's own settings (language, effort, model, memory, chime, haptics, style), open a new chat or make a project. You are asked to allow each change. Safety, keys, shared folders, connectors and legal settings cannot be changed this way. Screen control is a separate opt-in, described next.

Screen control (optional): if you switch on Nexa screen control in Android's accessibility settings, then when you ask in a chat and allow it for that task, Nexa can open apps, read the text shown on the screen, tap, type and scroll. The text it reads goes to your AI provider so it can decide the next step. Password fields are never read or typed into. Nexa never uses banking, payment, wallet, password-manager or system settings apps, or its own buttons, and it asks again before sending, paying, posting or deleting. It works only while the phone is on and unlocked, and a task stops when you press Stop. You are responsible for what you ask it to do and for the apps you use it in; follow the rules of those apps. Switch it off in Android settings at any time. Keep working: when you allow a task you can set a time limit of 1, 4 or 8 hours in place of the step limit. You name the task and the apps; Nexa may use only those apps, and stops by itself when time ends, when it repeats itself or the screen stops changing, or when it leaves those apps. While it works it posts progress notices, and a "needs you" notice when it asks. If nobody answers a question about sending, paying or deleting within 10 minutes, that step is skipped, and three skipped steps end the task. A scheduled task can use the screen only if you turn that on for that task, name its apps and a time limit, and approve it; its approval covers exactly that text. Besides tapping, typing and scrolling, it can swipe, drag, hold and tap at a spot, for example to move items or play a game you ask it to play, only in the apps you approved. Nexa can also draw a glowing box, circle or arrow on top of your screen to show where to look or press. Those marks never touch anything, disappear by themselves and are drawn only while screen control is switched on. Games that involve money, bets or purchases are blocked like payment apps.

Nexa Code terminal: a Nexa Code chat shows a plain terminal. Type /exit to return. The same safety rules and approvals apply. Nexa Code only works inside Nexa's own workspace and the folders you shared.

Chat names: after the first reply, Nexa makes one short extra call to your AI provider to name the chat by its topic. It sends the first message and the start of the reply. Not done in Incognito. You can rename any chat.

Quick answers and commands: simple questions about the app (such as which plugins you have) and commands such as /status are answered on your phone without any AI call.

Print and search: printing uses Android's own print dialog, which may send the chat to a printer or print service you choose. Search and outline in a chat stay on your phone.

Skill downloads: when you install a skill from GitHub, Nexa may download the repository as an archive in memory, keeps only its SKILL.md files, and never runs anything in it. Archives are untrusted.

Vibration: the app uses short vibrations for touch feedback. Turn them off with the haptics setting.

Helper agents (swarm): with /swarm, Nexa can split a big task across up to 300 helper agents. Nexa warns you and asks first when a swarm has more than 24 helpers. Nexa chooses how many and what each does, unless you ask for a number or for specific roles. Each helper makes its own calls to the AI provider, so a swarm uses your free usage much faster. Helpers work only inside Nexa's workspace, follow the same safety rules and approvals as Nexa, and never speak to you directly. The lead agent checks their work, but you remain responsible for checking the result before you rely on it.

Goals: when you set a goal with /goal, Nexa makes one extra short call to the AI provider after each turn to check if the goal is met. It stops after 6 turns or when you press Stop.

Usage limit: when the AI providers report that the free usage is used up, Nexa saves the time it resets on your phone and pauses sending, voice dictation, voice calls and scheduled tasks until then. Closing the app does not lift it. Nexa checks your connection first, so being offline is not treated as a full limit.

Nexa Code and git: in a Nexa Code chat, Nexa can run git on folders in its own workspace. Reading status, changes and history needs no approval. Committing asks first. Pushing, pulling, cloning, restoring files and switching branches always ask first. Push goes only to github.com and uses the GitHub sign-in you gave Nexa. The token is never shown to the AI or written to logs. Clone works only from public addresses on github.com, gitlab.com, codeberg.org and bitbucket.org, into a new empty folder, and Nexa never runs anything it downloads. Git is provided by the Eclipse JGit library (Eclipse Distribution License 1.0).

Providers that need no key: Nexa can turn on AI providers that work without an API key. Your messages go to those providers when they are used. Their own terms and privacy policies apply, and free services can change or stop at any time.

Terminal look: a mod can change how the Nexa Code terminal looks (prompt, colours, header, text size). It is data only and never runs code.

Last updated: 23 December 2026"""

const val CONSUMER = """Who these terms are for
This page adds to the Terms of Use for people using Nexa as a consumer, meaning for personal, non-business use. If a law in your country gives consumers rights that cannot be waived, those rights stay in force and nothing here limits them.

Free service
Nexa is free to download and use. There is nothing to buy in the app today. If paid features are added later, the price, what you get and how to cancel will be shown clearly before you pay, and you will be asked to agree first.

Availability and limits
Nexa relies on free AI models reached through FreeLLMAPI. Each model has daily limits, so replies can stop for a while. When that happens Nexa tells you when the limits reset. Models can change or disappear without notice, and Nexa does not promise that any model or feature will always be there.

AI-generated content
Replies, documents, slides, images, charts and other output from Nexa are produced by AI. If you share AI output with others, in particular images or text that could be mistaken for a real person, photo or statement, tell them it was made with AI. Do not use Nexa to make content that deceives people about who made it or whether it is real.

Automated decisions
Nexa does not make decisions that have legal or similarly significant effects on you, such as credit, employment, insurance or benefits. Do not use it for that.

Age
You must be at least 18, or the age of majority where you live if that is higher. Nexa is not made for minors.

Your data and choices
Your chats, files and settings are saved on your phone. You can export or delete them in Settings at any time. Messages you send are processed by the AI provider you choose, so that part leaves your phone. See the Privacy Policy for what leaves your phone and why.

Safety
Nexa is not an emergency service and cannot call for help. In an emergency, contact your local emergency number. Nexa can be wrong about health, legal, money and safety topics. For these, speak to a qualified person.

Complaints and disputes
If something is wrong, write to 63gamerxd@gmail.com and describe the problem. We will reply as soon as we can. You may also contact your local consumer protection authority. Nothing in these terms stops you from going to court in the country where you live where the law gives you that right, or from using any mandatory dispute scheme your country provides.

Changes
If these consumer terms change in a way that matters to you, the app shows the new version and asks you to accept it again.

Contact
Questions: 63gamerxd@gmail.com

Last updated: 23 December 2026"""

const val AUP = """What this covers
This Acceptable Use Policy is part of the Terms of Use. It applies to everything you do with Nexa, including what you ask, what you approve and what you share.

You may not use Nexa to
Create, run or spread malware, ransomware, spyware or exploits, or to attack, scan, overload, break into or damage any system, network, account or service you do not own or have written permission to test.
Harm or threaten people, or to stalk, harass, dox, defraud, scam, impersonate or deceive anyone, including with fake reviews, fake identities or fake records.
Make weapons, explosives, dangerous substances, or give detailed help to hurt people.
Produce sexual content involving minors, or content that sexualises or endangers children, in any form.
Take part in hate, violence, terrorism or the harassment of any group.
Collect or expose other people's private data without a lawful reason.
Get around usage limits, rate limits or the rules of a provider, for example by running many helpers or chats to take more free usage than a provider allows.
Break copyright, trademark, licence or other rights, including copying paid or protected works, removing licences or credits, or passing off others' work as yours.
Get around the limits, safety rules or terms of AI providers, websites and services you connect.
Look for, view or spread adult, illegal-marketplace or pirated content through Nexa's browser or web tools, or try to get around its site blocking.
Use screen control or other automation to break the rules of another app or service, to spam, mass-message or scrape in bulk, or to act for someone who has not agreed.
Attempt to bypass, disable or trick Nexa's own safeguards.

What Nexa does
Nexa will refuse or stop requests that clearly fall into these groups. It asks before actions that change things outside its own workspace. It keeps no copy of your activity for the developer, so it cannot report on or identify users.

If you break this policy
It is your responsibility, not the developer's. The developer may end or change the app, a feature or a release at any time. Serious misuse may be reported to the proper authorities if the law requires it and the developer has the information to do so, which is normally not the case.

Report a problem
Write to 63gamerxd@gmail.com.

Last updated: 23 December 2026"""

const val COPYRIGHT = """Our approach
Nexa is built to help you make original work and to learn from sources without copying them. The developer respects the rights of creators and expects you to do the same.

What Nexa will not do
Nexa will not reproduce full books, articles, song lyrics, paid courses, paid software or other protected works. It summarises, explains and quotes only short parts with credit. It will not help remove licences, watermarks, copy protection or credits, and it will not help pass others' work off as yours.

Where material comes from
Pictures, fonts, tools, code and text that Nexa finds are shown with their source and licence where one is known. Check the licence before you publish or sell anything. Free to look at is not the same as free to reuse.

Your content and AI output
You are responsible for having the right to use what you add. AI output can resemble existing work by chance. Check it before you publish it, and do not claim it is guaranteed to be free of anyone's rights.

Open-source and licences
When Nexa uses open-source code or assets, follow their licence terms: keep the notices, give credit and share changes where the licence asks for it.

Reporting a copyright problem (takedown)
If you believe something made available through Nexa infringes your rights, write to 63gamerxd@gmail.com with: your name and contact details; what work is yours and where it is; where the problem appears; a statement that you act in good faith and that the information is accurate; and your signature. The developer holds no copy of user chats or files, so the notice will be answered with what can be done, for example removing a listed source, fixing a credit or stopping a feature, and repeat misuse may lead to ending the feature. This follows the spirit of the Philippine Intellectual Property Code (Republic Act 8293) and, where it applies, the US DMCA.

Counter-notice
If a notice was sent by mistake, reply with the details and the developer will review it.

Last updated: 23 December 2026"""

const val CREDITS = """Nexa runs on open-source software
Nexa is built with the work of many people. Thank you to everyone who makes this software and shares it.

FreeLLMAPI
The AI gateway inside Nexa is FreeLLMAPI by tashfeenahmed (github.com/tashfeenahmed/freellmapi), used under its MIT licence. It connects Nexa to free models from several AI providers. Nexa is not made by, or endorsed by, FreeLLMAPI or any provider.

AI model providers
Replies come from models offered by the providers whose free tiers FreeLLMAPI uses. Each provider and model keeps its own name, terms and licence. Provider names are trademarks of their owners and are used only to say where a model comes from.

Node.js and nodejs-mobile
The gateway runs on Node.js through nodejs-mobile, both under the MIT licence.

Cloudflare family DNS
Used to check domain names against adult and unsafe lists. A service of Cloudflare, Inc. under its own terms.

Fonts
the app uses Plus Jakarta Sans, copyright the Plus Jakarta Sans Project Authors (https://github.com/tokotype/PlusJakartaSans), under the SIL Open Font License 1.1.

Android, Kotlin and Jetpack Compose
The app is written in Kotlin with Jetpack Compose and AndroidX libraries, under the Apache License 2.0.

OkHttp
Live Camera uses the phone camera only while its screen is open and only when you allow it. A still frame goes to the model you chose when you tap Look, or every few seconds while Auto is on. Nexa does not record video. Do not point it at people who have not agreed, and do not use it to identify people. Audio files you add are turned into text on the phone and the file is not uploaded. Locked chats use your phone screen lock; Nexa never sees your PIN or fingerprint.\n\nOffline speech recognition uses Vosk by Alpha Cephei and JNA, under the Apache License 2.0, and so is the included English model (vosk-model-small-en-us-0.15); downloaded language models carry their own licences, listed at alphacephei.com/vosk/models.

Web requests use OkHttp by Square, under the Apache License 2.0.

Lucide icons
Icons are based on Lucide, under the ISC licence.

Openverse
Picture search uses Openverse. Each picture has its own creator and licence, which Nexa shows when it uses one.

Licence texts
The MIT, ISC and Apache 2.0 licence texts are published with each project at its repository. Contact 63gamerxd@gmail.com for a copy.

Built with Llama
Some models reachable through the providers are Llama models from Meta. Built with Llama. Llama is licensed under the applicable Meta Llama Community License. Copyright (c) Meta Platforms, Inc.

Open-weight models and providers
Supported models and providers include NVIDIA NIM, Google Gemini, Qwen, Mistral, OpenAI-compatible services and others, as offered through FreeLLMAPI. Each is a trademark and service of its owner. Nexa is an independent client and is not affiliated with, endorsed by or sponsored by any of them. VirusTotal, GitHub and the Model Context Protocol are also named only to say what Nexa connects to.

FreeLLMAPI licence (MIT)
MIT License. Copyright (c) 2026 Tashfeen Ahmed. Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions: The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software. THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

Eclipse JGit and SLF4J
Git inside Nexa Code is provided by Eclipse JGit, under the Eclipse Distribution License 1.0 (BSD-3-Clause). Logging calls use SLF4J, under the MIT licence.

Plus Jakarta Sans
The app font is Plus Jakarta Sans, copyright the Plus Jakarta Sans Project Authors, under the SIL Open Font License 1.1.

Skills and plugins you add
Skills, plugins and tools you install from GitHub or a marketplace belong to their authors and have their own licences. Check them before use.

Full licence texts
The full licence text of each component is available from the project pages above."""


const val RDP = """Why this page exists
Nexa runs on your phone and saves your data there. No app can promise perfect security. If you find a way to break that, to get around the safeguards, or to read something you should not be able to, we want to hear about it first so it can be fixed before it hurts anyone.

How to report
Write to 63gamerxd@gmail.com with a short title, what you found, the steps to repeat it, the app version and the phone model. Do not include other people's personal data. Do not send provider keys, tokens or passwords.

What we ask of you
Give a reasonable time to fix the problem before you tell anyone else. Test only on your own phone and your own accounts. Do not access, change or delete data that is not yours, do not disrupt other people, and do not use social engineering or physical attacks.

What you can expect from us
We will read your report, tell you if we can repeat it, and keep you updated while it is fixed. We will not take legal action against research that follows this page. This is a small independent project and does not run a paid bounty, but we are glad to credit you with your permission.

Out of scope
Problems in the AI providers, GitHub, or other services Nexa connects to. Report those to the service itself. Reports that only say the AI said something wrong are not security problems; use the thumbs feedback or write to the address above.

Last updated: 23 December 2026"""
