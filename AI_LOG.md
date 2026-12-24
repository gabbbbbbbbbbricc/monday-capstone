# AI Use Log

Tool: Claude Code (Anthropic), in the Claude desktop app.

The entries marked *written later* describe work done before this repository existed. They
were written down on 20 December 2026 from the working conversation and project notes.
From then on there is a new entry for every working session.

## 14 December 2026 (written later)

- **Tool and model:** Claude Code; the model was not written down at the time.
- **Purpose:** redesign an earlier sticky notes app into Monday.
- **Prompt (summary):** a dark, quiet ocean look with sea animals, and clearly separate areas
  for different parts of life.
- **Result:** the new design, and reading deadlines from a Moodle calendar link.

## 16 December 2026 (written later)

- **Tool and model:** Claude Code, Claude Opus 5.5
- **Purpose:** improve notes, the calendar, reminders and sketches after using the app.
- **Prompt (summary):** a list of problems, among them that the time field accepts 43:78, that
  search should ignore capital letters and word order, and that pinned notes should be editable.
- **Result:** all of these were changed, and finished tasks now stay visible on Today for 7 days.
- **Where the AI was wrong:** the time field only checked its limits while typing at the end.
  Typing in the middle gave impossible times such as 43:12 and 12:78. I found this by using the
  app. Fix: every edit inside the field is now checked against the limits (`MaskField.editInside`).
- **How it was checked:** a test that types into the middle of the field, plus the app's
  automated window checks.

## 16 and 17 December 2026 (written later)

- **Tool and model:** Claude Code, Claude Opus 5.5
- **Purpose:** text size for selected words, pictures between the lines of a note, turning
  animals in sketches.
- **Prompt (summary):** make only the selected text bigger, let pictures stand between the text
  or be pinned at the top and get smaller while scrolling, and make the animals rotate.
- **Where the AI was wrong (1):** its first way of putting a picture into the text made the
  picture disappear without any error. Fix: a picture is a marker line that is drawn as the
  picture (`NoteModel`).
- **Where the AI was wrong (2):** a pinned picture could jump between big and small, because
  making it smaller left room for the whole text and reset the scrolling. Fix: it only gets
  smaller when the text is long enough.
- **How it was checked:** 108 automated window checks and screenshots.

## 20 December 2026

- **Tool and model:** Claude Code, Claude Opus 5.5
- **Purpose:** compare Monday with the capstone brief and start this repository.
- **Prompt (summary):** read the project criteria on Moodle, say what has to be done, then begin.
- **Result:** a list of missing requirements (database, login, encryption, backup, installer),
  this repository, the README and this log.
- **Risk found and avoided:** a plain copy of the app would have opened my everyday notes and
  changed my everyday shortcuts. The capstone copy now uses its own data folder and its own
  shortcut names.
- **How it was checked:** the copy compiles, and the automated window checks were run on it with
  a temporary data folder.

## 20 December 2026, second session

- **Tool and model:** Claude Code, Claude Opus 5.5
- **Purpose:** the database, creating an account, login, lockout and logout.
- **Prompt (summary):** the teacher approved Monday as the topic; start building the project by
  the criteria and explain the steps simply.
- **Result:** SQLite with `users` and `login_lock`, salted PBKDF2 hashes (`PasswordUtil`), the
  login rules (`AuthService`), the login window, and a Log out button that closes everything.
- **Where the AI was wrong:** the login card was stretched over the whole window; this was seen on
  a screenshot and fixed. One of its tests also counted a reminder window as an open note and
  reported a failure that was not there; the test was corrected.
- **How it was checked:** tests for every login rule, including a restart during the lockout, a
  clock that was set back and an SQL injection attempt as the username; a run through the real
  windows; and the 108 earlier window checks.

## 20 December 2026, third session

- **Tool and model:** Claude Code, Claude Opus 5.5
- **Purpose:** moving tasks, notes, pictures and settings into the database, encrypted.
- **Prompt (summary):** change the app thoroughly, connect my email so the password can be
  recovered, and try it with my real Moodle.
- **Result:** `Crypto` (AES-GCM), one DAO class per kind of data, and `AppStore`, which saves
  everything in one transaction. The old text file is gone.
- **Not done on purpose:** recovery by email. The key comes from the password, so an email could
  not bring the data back; keeping a copy of the key would make the encryption pointless.
- **Where the AI was wrong:** it stored pictures without the file ending that notes use to find
  them, so pictures would have disappeared from the text; and it created tables that accepted a
  task without an id, because SQLite allows NULL in a text primary key. The first was found by
  reading the code, the second by a test. Both were fixed.
- **How it was checked:** tests that save everything and load it again, look for readable text in
  the database file, break a save half-way, change encrypted data, and use the wrong key; then the
  login test and the 108 window checks.

## 20 December 2026, fourth session

- **Tool and model:** Claude Code, Claude Opus 5.5
- **Purpose:** the task table with filters, the report, and clear messages for wrong input.
- **Prompt (summary):** the teacher allows fewer than 10 days of commits; continue, and put
  everything into the repository.
- **Result:** the Task table page (`TaskTableView`, `TaskDialog`) and `ReportDao` with a JOIN and
  a GROUP BY query.
- **Where the AI was wrong:** in the first version the Save button was cut off as soon as an error
  message appeared, and the style sheet used a colour that the new window did not know. Seen on
  screenshots and in the program's output, then fixed.
- **How it was checked:** a test that adds, edits, moves, filters, sorts, ticks, deletes and
  restores tasks through the real buttons, tries an empty title and 31 February, and logs in
  again; then all earlier tests.

## 21 December 2026

- **Tool and model:** Claude Code, Claude Opus 5.5
- **Purpose:** backup and restore.
- **Prompt (summary):** make the backup and restore, then upload to GitHub.
- **Result:** `Backup` (SQLite `backup to` and `restore from`) and a Backup section in Settings.
- **Risk found and avoided:** saving the data in memory after a restore would have written the old
  data over the backup at once. After a restore Monday therefore goes to the login without saving.
  Files that are not Monday backups are checked read-only first, so a wrong choice changes nothing.
- **How it was checked:** a test through the real app with a folder whose name has spaces and
  Russian letters: backup, encrypted text not readable in the file, a text file, a missing file and
  an empty database refused, Cancel, restore, login with the old password, data of the backup back;
  then all earlier tests.

- **Later the same day:** bringing in the data of the everyday Monday (`OldMondayFolder`). Tried on
  a copy of my real data: all 33 notes, sketches and lists came over unchanged, and the real
  folder was checked to be unchanged. The AI's own test was wrong at first (it read the copy
  before the window toolkit was running, so 5 sketches were missing from its count); the import
  itself was right.

- **Later the same day:** a Focus page with its own timer (the lengths are saved encrypted in the
  settings table), Study and Home lists, an Area column in the task table (one more JOIN, with the
  stickers table), stretching pictures in notes, the current text size shown on the Size button,
  and a click on the transparency bar jumping right there. My idea; the AI wrote the code. Its own
  test was wrong twice: it waited for the screen from inside the screen's own thread, so the test
  froze, and it sent the mouse clicks with the wrong kind of coordinates, so the bar seemed to land
  at 25% instead of 40%. The app was right both times; the tests were fixed.

- **Later the same day:** four areas for task lists (My, Home, Study, Moodle) instead of two, the order
  of tasks in a list, the Maven Wrapper and the installer. The database changes the old yes/no
  `study` column into `area` by itself, also for old backups. The AI first tried to start the
  packaged `.exe` on my computer to test it, but Windows Smart App Control blocks unsigned programs
  here, so it has to be tested on another computer. In one test the AI named a variable `java`,
  which hid the `java.time` package, so the test did not compile; it was fixed.

- **2026-12-21, spaces and several calendars:** my idea after using the app: my own spaces (tabs at
  the top and folders in the sidebar) instead of four fixed areas, several calendar links with names,
  short course names with the full name on a click, asking before removing tasks that vanished from
  Moodle, more task orders and clearer filters in the task table. The AI wrote the code and the
  database update: the stickers table is copied into a new one with a `space_id` foreign key,
  because SQLite cannot add a foreign key to a column. **Where the AI was wrong:** in its first test
  for this update, its handmade old table row had one value too many, then a stray number at the
  start, so the test crashed twice before it really tested anything. It also first thought a failing
  note test was a bug of the new code; printing what the editor held showed the note was saved,
  just a little later than the test looked, and the same test passed when run again.

- **2026-12-21, accounts and tab order:** my idea: more than one account, a picture for each, the
  account in place of the Log out button, and dragging the tabs. The AI wrote it. While testing, it
  noticed that after a picture was saved the Java process did not end when Monday was closed: the
  JDK's picture writer (ImageIO) leaves window-toolkit threads running. Monday now ends the program
  itself after saving. **Where the AI was wrong:** its first idea for the picture was a JavaFX module
  (javafx.swing) that the project does not have; it changed to the same ImageIO code the project
  already uses instead of downloading a new library.

- **2026-12-21, final polish:** my request: tests inside the project, changing the password, exporting the
  report, a light-look screenshot, and wiping the key from memory. The AI wrote 30 JUnit tests, the
  password change (all encrypted columns are encrypted again in one transaction) and the CSV export.
  It made a test that breaks the change halfway on purpose, to show that the old password then still
  opens everything. **Where the AI was wrong:** its first screen test for the password change looked for
  a task's text among the labels on the screen and did not find it, although the data was fine; it
  then checked the data itself. It also first sent my own installer script to Windows without the
  path, which Windows here refuses, and forgot to set JAVA_HOME and WIX_HOME the second time.

- **2026-12-24, pin:** my request: pinning a sticker made it the small desktop widget, where nothing can
  be changed. Now the pin keeps the full sticker window above all other windows, so I can still edit it,
  and the small widget only comes from the widget button. The AI changed the code and wrote a screen
  test for it (17 checks); a sticker that was pinned in an older version comes back as a pinned window.
