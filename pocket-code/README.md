# Pocket Code backend

One file, no dependencies. Needs Node 18 or newer (Termux: `pkg install nodejs`).

## Set up in Termux

```
mkdir -p ~/pocket-code/public && cd ~/pocket-code
# put server.js, package.json and env.example here, and index.html in public/
cp env.example .env
node server.js
```

Open `http://127.0.0.1:8080` in Chrome. The app already points at `/v1`, so your FreeLLMAPI models work with no setup in Settings.
If you used an older version of the app, set Settings, API, Address to `/v1` once.

To test it: `npm test`

## What it does

| Route | What it is for |
| --- | --- |
| `/` | the app (`public/index.html`) |
| `/v1/*` | goes to FreeLLMAPI, streaming works, the key stays on the server |
| `POST /api/agent` | agent loop with tools `list_files`, `read_file`, `write_file`, `edit_file`, `run`. Sends events as a stream: `tool`, `tool_result`, `text`, `done`, `error` |
| `GET /api/files?project=&path=` | list a folder |
| `GET/PUT/DELETE /api/file?project=&path=` | read, write, delete a file |
| `POST /api/run` | run a command in a project folder |
| `POST /api/render` | publish `{name, html}` or `{project, path}` to GitHub Pages |
| `GET/PUT /api/state` | save and load chats and settings |
| `GET/POST /api/connectors`, `DELETE /api/connectors/<id>`, `POST /api/connectors/test`, `GET /api/connectors/search?q=` | connectors (MCP servers) and the MCP registry search |
| `GET /api/config`, `/api/health` | status |

Each project gets its own folder in `data/projects/<id>`. Agents cannot leave it, including through links.

## Safety

- It listens on `127.0.0.1` only, so only your phone can reach it.
- Commands are off until you set `ALLOW_EXEC=1`. Turn it on only if you trust the models you use: an agent can then run anything Termux can.
- To listen on another address, you must set `POCKET_TOKEN`. Put the same value in the app under Settings, API, Key.
- `GITHUB_TOKEN` and the other keys are removed from the environment of any command an agent runs.

## Connected to the app

Chats and settings are saved through `/api/state`. Chats in a project use `/api/agent`, which needs the address `/v1` in Settings, API. The Render on GitHub button on html code blocks calls `/api/render`.

If the app shows "Failed to fetch", the address is probably `http://127.0.0.1:3001/v1`. Chrome blocks that from a page on port 8080. Use `/v1`. If FreeLLMAPI needs a key, put it in `.env` as `FREELLM_KEY`, or in Settings, API, Key when `POCKET_TOKEN` is not set.

## Skills

Skills are folders with a `SKILL.md` (the same format Claude uses). In the app, open Find agents, Discover:
- **From GitHub**: search by keyword, paste `owner/repo` or a GitHub link, or tap `anthropics/skills`. Install downloads the whole skill folder to `data/skills/`.
- **Write your own skill**: saved as a real `SKILL.md` on the server.
- Installed skills are listed to the AI in every agent chat. It calls the `use_skill` tool when a task matches, which returns the instructions and copies the skill's files to `.skills/<id>/` in the project. Chatting with a skill's own agent loads it up front.
- GitHub search allows about 10 requests a minute without a token. `GITHUB_TOKEN` raises that.
- Plugins that ship a `plugin.js` (JavaScript tools) run when `ALLOW_PLUGIN_JS=1` or `ALLOW_EXEC=1`. `ALLOW_PLUGIN_JS=1` does not let agents run shell commands. The Android app turns it on. Only install plugins you trust: their code runs inside the app.
- A skill can include scripts. Agents can only run them when `ALLOW_EXEC=1`. Install skills you trust.
- Skills work through the agent, so Settings, API, Address must be `/v1` and "Let AIs use files and cloud jobs" must be on.
- The built-in list (Frontend Design and so on) is a set of ready-made personas, not downloaded skills.

## Cloud jobs on GitHub Actions

Runs a script on GitHub's computers (video, images, PDFs, audio, data, anything a
script can make) and brings the result files back into the project and the chat.

1. Put `GITHUB_TOKEN` in `.env` and restart (token options below).
2. A project can have:
   - `cloud.sh`: a shell script. Write results into `$OUTDIR` (flat files, max 50 MB each).
     The runner has Node 20, Python 3, ffmpeg and Google Chrome. Playwright is not preinstalled: `npm i playwright` or `pip install playwright` inside `cloud.sh` if you need it.
   - or just an `index.html` that animates itself: it is recorded to `video.mp4`.
   - or `render.sh`, the same as `cloud.sh`.
3. The AIs in the app do this themselves with their `cloud_run` and `cloud_status`
   tools. By hand: `POST /api/cloud {"project":"NAME"}`, then
   `GET /api/cloud/status?project=NAME&wait=60`.
4. Results are saved in `data/projects/NAME/outputs/` and shown in the chat.

Keys for other services: add them on github.com in the render repo under Settings,
Secrets and variables, Actions, New repository secret (for example `ELEVENLABS_API_KEY`).
Inside `cloud.sh` they are ordinary environment variables: `$ELEVENLABS_API_KEY`.
Never put keys in project files; the repo copy of your project is plain text.

Tokens:
- Classic: tick `repo` and `workflow`. The server creates the private repo itself.
- Fine-grained: create a private repo yourself, set `GITHUB_RENDER_REPO=yourname/thatrepo`,
  select only that repo, and give Contents, Workflows and Actions read and write
  (Metadata read is added automatically).

Jobs take a few minutes and use your free Actions minutes (about 2000 a month on a
free account). Files over 5 MB, or projects over 60 files or 25 MB, are refused.
Anything a job's script does has your secrets and write access to the render repo,
so only run scripts you or your AIs wrote.

## Connectors (MCP servers)

Open Find agents, Connectors. Three parts:
- **Ready to use**: Context7 and DeepWiki (remote, no key, work right away), plus Memory, Sequential Thinking and Project files (local, started with `npx`, so they need `pkg install nodejs` and `ALLOW_EXEC=1`).
- **Discover (MCP registry)**: Browse or search the official MCP registry and tap Add. Remote servers are used by address. Local ones are started with `npx` or `uvx`. If a server needs keys, you are asked for them. Keys are stored on the server in `data/connectors.json` and are never sent back to the app.
- **Add by address**: any remote MCP server that speaks Streamable HTTP (the `/mcp` style). The old `/sse` style is not supported.

Turn a connector **On** and the AI gets its tools in project chats, agent chats, and any chat while a connector is on. The lightning button tests a connector and lists its tools. At most 40 connector tools are offered at once, because every tool costs tokens on every message.

## If the AI does not answer

1. Settings, API, **Send test message** shows the real error from the model.
2. "refused the key": put `POCKET_TOKEN` from `.env` in Settings, API, Key. The app also asks for it when the server answers 401.
3. Start FreeLLMAPI first and check `curl http://127.0.0.1:3001/v1/models`.
4. Unknown model names fall back to `auto` automatically.


## What is new in this version

- **Tools button (top right):** one button opens a floating window with Files, Incognito, Skills & plugins and Connectors. It closes with the X, by tapping outside, or when you pick one.
- **Skills & plugins:** Discover tab to download from GitHub (skills and Claude Code plugins), Installed tab for what you have. Saved in `pocket-code/skills` and `pocket-code/plugins`.
- **Models:** the list now comes from your FreeLLMAPI (`/v1/models`). Settings > Models has a Refresh button.
- **Effort:** one global setting, shared by the chat button and Settings.
- **Photos and files:** images go to the model as pictures (last 2 messages). Text and code files are read. PDFs and Office files cannot be read yet. If the model cannot see images you get a note instead of a freeze.
- **Tokens left:** read from FreeLLMAPI, read-only. Its usage endpoint is not documented, so this is best effort. If it shows "?", set `FREELLM_DASHBOARD_TOKEN` in `.env` and restart. Settings > Usage shows what was checked.
- A model that does not answer for 2 minutes now stops with a message instead of hanging the chat.

## Files and code in chat

- Files the AI creates (code, pages, documents) show up as cards with Download and Share buttons. Tap a card to preview it.
- Code blocks have a **Code** label, Copy and Maximize. Tap the code to see it full screen, tap Minimize to leave.
- The AI can use **bold**, *italic*, ==highlight==, ~~strike~~, quotes, numbered lists and links.
- Share opens your phone's share sheet. If your browser cannot share files, it downloads instead.

## Marketplace (Discover)

Open the Skills & plugins or Connectors window. Discover lists **Plugins**, **Connectors** and **Skills** with All / Plugins / Connectors / Skills tabs, search, a category filter and an Add menu. The maximize button (next to the X) makes the window a full page; tap it again to get the movable window back.

- Plugins: Anthropic's official plugin catalog on GitHub, with badges from claude.com/marketplace/plugins. Install downloads the plugin to `plugins/`.
- Skills: skillsmp.com when `SKILLSMP_API_KEY` is in `.env`, otherwise the skills in `anthropics/skills`.
- Connectors: read from claude.com/marketplace/connectors-plugins. Those are Claude's own connectors, so Add looks for a matching MCP server in the registry below the list.
- The server fetches these sites (browsers cannot) and keeps a 6 hour copy in `data/market-cache.json`, which is used when you are offline.
- Routes: `GET /api/market/plugins|skills|connectors?q=&page=`, `POST /api/market/plugin-install`, `POST /api/market/skill-install`.

## Keep it running in Termux
Run `sh start.sh` instead of `node server.js`. It holds a wake lock and restarts the server if it stops.
Also set Termux battery usage to Unrestricted in Android settings, and keep Termux's notification on.
Keys (FreeLLMAPI, GitHub, SkillsMP) can be entered in the app: Settings, Keys.
Set RUN_ON_GITHUB=1 (Settings, Keys) to run the agent's commands on GitHub Actions instead of the phone.
