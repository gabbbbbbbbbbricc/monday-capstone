# Monday

A calm desktop planner for tasks, notes and sketches, with a dark ocean look.
Capstone project for Java Programming Language, EC LA, Fall 2026.

Monday keeps study, home and work in one calm window: task lists with deadlines, a priorities
matrix, a focus timer, notes and sketches, and deadlines read from Moodle calendars by itself.
Everything stays on your own computer in an SQLite database, and the private parts are encrypted
with a key that only your password can make.

> **Version 1.0.0.** Monday existed as a personal project before this repository. The first commit
> is its state on 20 December 2026; the capstone requirements were built on top of it.
>
> **Download:** the Windows installer is on the [Releases page](https://github.com/gabbbbbbbbbbricc/monday-capstone/releases).
> Java does not have to be installed.

## Features

| Feature | Status |
|---|---|
| Task lists with deadlines, priorities and repeating tasks | works |
| Notes with formatting and pictures, sketches | works |
| Search over all lists and notes | works |
| Progress page with statistics | works |
| Reminders, desktop widgets and pinned stickers (stay above other windows and can still be edited) | works |
| Deadlines from several calendar links (Moodle, courses, work), each with its own name and space, checked every hour | built, not yet confirmed with the real Moodle |
| Long course names shortened (`JAVA101-25F Java Programming (Section 2)` → `Java Programming`); a click shows the full name, and lists can be renamed | works |
| When a task disappears from a calendar, Monday asks before removing it | works |
| Account, login, lockout (30 s after 5 wrong tries) and logout | works |
| Change the password: everything is encrypted again with the new key, all or nothing | works |
| SQLite database with related tables | works |
| Encrypted titles, notes, pictures and settings (AES-GCM) | works |
| Task table (`TableView`) with filters, adding, editing and deleting | works |
| Report by list: open, overdue and finished tasks, export to CSV (Excel) | works |
| Dark ("Night sea") and light ("Morning sea") look | works |
| Backup and restore (Settings, Backup) | works |
| Focus page: a timer of its own, focus and break lengths chosen by the user | works |
| Spaces of your own (for example Study, Home, Work): tabs at the top, a folder per space in the sidebar with its lists, notes and sketches, Move to another space, and a Space filter in the task table | works |
| More than one account, each with its own data, settings and round picture; Log out is in the account menu | works |
| Drag the space tabs into the order you like | works |
| Order of tasks in a list: nearest deadline, newest or oldest first, A to Z, Z to A, urgent or important first | works |
| Pictures in notes can be stretched in width and height by their corner | works |
| Empty pages explain what goes there and have a button for the first step; About Monday (account menu) shows the version and where the data is kept | works |
| The window fits small laptop screens with large Windows scaling | works |
| Windows installer (jpackage, WiX 3.14) | works; tested on 23 December 2026 on another laptop without Java |

## Screenshots

| Today | Priorities |
|---|---|
| ![Today](docs/screenshots/02-today.png) | ![Priorities](docs/screenshots/04-priorities.png) |
| **Task table with filters and report** | **Calendars from Moodle** |
| ![Task table](docs/screenshots/06-task-table.png) | ![Calendars](docs/screenshots/09-calendars.png) |
| **Focus timer** | **Creating the account** |
| ![Focus](docs/screenshots/07-focus.png) | ![Create account](docs/screenshots/01-create-account.png) |
| **Light look** | **Changing the password** |
| ![Light look](docs/screenshots/13-light.png) | ![Password](docs/screenshots/12-password.png) |

## Documents

- [User guide (PDF)](docs/Monday-User-Guide.pdf): installing, every page of the app, calendars, backup, and
  why a forgotten password cannot be recovered. Its source is [docs/guide/guide.html](docs/guide/guide.html).
- [Slides (PDF, 10 slides)](docs/Monday-Slides.pdf), made from [docs/slides/slides.html](docs/slides/slides.html).
- [AI log](AI_LOG.md): how AI was used, with the places where it was wrong.

## Technology

Java 25, JavaFX 25 (FXML), Maven. SQLite through JDBC.

## Build and run from source

You need JDK 25. Maven itself is not needed: the Maven Wrapper (`mvnw.cmd`) downloads the right
version the first time.

```
mvnw.cmd javafx:run
```

Data is kept in `.monday-capstone` in the user's home folder. Everything is in
one SQLite file, `monday.db`.

## Table design

| Table | Main columns | Encrypted |
|---|---|---|
| `users` | id, username, password_hash, key_salt | the password is stored only as a salted PBKDF2 hash |
| `login_lock` | id, failed_attempts, locked_until | |
| `stickers` | id, user_id, space_id, calendar_id, type, title, note_text, note_rich, colours and window settings | title, note_text, note_rich |
| `spaces` | id, user_id, position, name, color | |
| `calendars` | id, user_id, space_id, name, url | url (the secret calendar link) |
| `task_lists` | id, sticker_id, name, full_name | |
| `tasks` | id, list_id, title, due_at, important, urgent, done, completed_at | title |
| `pictures` | name, user_id, content | content |
| `history` | id, user_id, completed_at, list_name | |
| `settings` | user_id, name, value | value |

A sticker is a note, a sketch or a task list, and it belongs to a space (`stickers.space_id`); a list
made from a calendar also points to it (`stickers.calendar_id`). `tasks.list_id` points to `task_lists.id`,
`task_lists.sticker_id` to `stickers.id`, and `stickers.user_id` to `users.id`. Deleting a
sticker deletes its list and tasks (`ON DELETE CASCADE`). A space that still holds stickers cannot be deleted by
mistake: Monday first moves them to another space. The task table joins `tasks`, `task_lists`,
`stickers` and `spaces` to show each task with its list and space, and the report counts the tasks of each list (`ReportDao`).

Names of task lists, dates and usernames are readable in the file; titles and notes are not.

## Encryption

At login the password is turned into two different things, each with its own random salt: a hash
to check the password, and the AES key. The key is never stored; it is kept in memory until
logout. This is why nobody can recover a forgotten password or the data behind it.

## Backup and restore

Settings → Backup makes one `.db` file with SQLite's `backup to` command. It is an exact copy, so
titles, notes and pictures stay encrypted in it. Restoring asks first, keeps the current data as
`monday-before-restore.db` in the data folder, replaces the database with `restore from`, and goes
back to the login: the password is the one the account had when the backup was made. Files that are
not Monday backups are refused before anything is changed.

Settings → Backup → Bring in the everyday Monday reads the plain file of the earlier version
(`~/.monday`) without changing it, and adds its notes, sketches, task lists and pictures. Doing it
twice adds nothing the second time.

## Build the Windows installer

You need JDK 25 (it contains `jpackage`) and [WiX Toolset 3.14](https://github.com/wixtoolset/wix3/releases/tag/wix3141rtm).
Set `JAVA_HOME` to the JDK and `WIX_HOME` to the WiX folder (or put WiX on the `PATH`), then run:

```
build-installer.cmd
```

It runs `mvnw.cmd clean package dependency:copy-dependencies -DoutputDirectory=target\libs` and then
`jpackage` with `--win-shortcut --win-menu --win-dir-chooser`, the icon and version 1.0.0. The result
is `target\installer\Monday-1.0.0.exe`. It brings its own Java, so the computer it is installed on
does not need one. The start class is `kg.ecla.monday.Launcher`: Java does not start a class that
extends `Application` from the class path, so `Launcher` starts `MainApp` for it.

## Tests

```
mvnw.cmd test
```

JUnit 5 tests in `src/test` check the parts where a mistake would hurt most: the password hash, AES-GCM
(a wrong key or a changed byte is refused), the login rules and the 30 second lock (also after a
restart), saving and loading through the DAOs (secrets are not readable in the file, accounts don't see
each other's data, the JOIN of the task table), the update of an old database to spaces, changing the
password (also that nothing changes when it fails halfway), the task orders, reading Moodle calendars
and the CSV report. The screens were also tested by hand and with scripted clicks.

## Code structure

| Package | Contents |
|---|---|
| `model` | the data classes: lists, tasks, notes, statistics |
| `db` | the SQLite database and all SQL |
| `security` | password hashing, the login rules and encryption |
| `storage` | the data folder, shortcuts, the CSV report, and keeping Monday from running twice |
| `sync` | reading the Moodle calendar |
| `ui` | windows, controllers, FXML and styles |

## Use of AI

This project is written with an AI coding assistant. See [AI_LOG.md](AI_LOG.md).
