# Nexa UX audit

Written from reading the code. No screenshots of the running app exist. Nothing was run on a device.

## Seven laws
1. **Hick.** Home has few choices. Settings home lists 8 rows in 3 groups. Start screen shows 4 starters. Pass.
2. **Fitts.** Targets are 48 dp in rows, buttons and chips (chips 40 dp min, widened by equal weights). Small icon buttons in chat rows still need checking on a device.
3. **Jakob.** Chat list, drawer, composer follow common chat apps. Pass.
4. **Miller.** Settings pages split into groups of 2 to 7 rows. Discover shows 30 items per page. Pass.
5. **Proximity and similarity.** One spacing scale (4, 8, 12, 16, 24, 32). One accent. Same card radius. Chat bubbles and some older dialogs still use fixed dp values.
6. **Feedback.** Haptics, press scale, toasts for add, import and install. Self-check reports each step. Some long tool runs only show a step label.
7. **Error prevention.** Disabled Continue explains itself. Deletes ask first. Plan mode blocks changes until approval. Claimed files block other chats.

## Squint test
Hierarchy by size and weight: title, body, muted caption. One accent. Risk: muted text on surface in light theme may be near 4.5 to 1. Check on a device.

## Delete test
Candidates to remove: duplicate entry points to skills (Discover, Skills page, chat install). Rounded icon tiles on Discover rows. Not removed yet.

## Open
Contrast check, 320 dp width check, TalkBack labels on icon buttons, text scaling to 200 percent.
