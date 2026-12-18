# Tuning Nexa without training

Edit `native-app/app/src/main/java/com/nexaai/app/Coding.kt`, raise `VERSION`, add a line below. Built-in skills refresh on the next launch.

| Version | Change |
|---|---|
| 2 | Engineering standard, language notes, 9 built-in skills, Lesson notes, better files_edit errors |

Ideas queue (do next, one at a time):
- Collect real failures from use (wrong edits, loops, ignored rules), then add one rule per failure.
- Per-project NEXA.md template from /init with run, test and style commands.
- Ask the person to rate a reply; save low-rated patterns as Lessons.
- A small eval list of 20 coding tasks to run by hand after each change.
