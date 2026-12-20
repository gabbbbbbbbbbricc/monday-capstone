# Monday

A calm desktop planner for tasks, notes and sketches, with a dark ocean look.
Capstone project for Java Programming Language, EC LA, Fall 2026.

> **Status: in progress.** Monday existed as a personal project before this repository.
> The first commit is its state on 20 December 2026, and the capstone requirements are
> being built on top of it. The table below shows what works today and what is still planned.

## Features

| Feature | Status |
|---|---|
| Task lists with deadlines, priorities and repeating tasks | works |
| Notes with formatting and pictures, sketches | works |
| Search over all lists and notes | works |
| Progress page with statistics | works |
| Reminders and desktop widgets | works |
| Study tasks from a Moodle calendar link | built, not yet confirmed with the real Moodle |
| Account, login, lockout (30 s after 5 wrong tries) and logout | works |
| SQLite database | accounts are in it; tasks and notes are planned |
| Encrypted titles and notes (AES-GCM) | planned |
| Task table (`TableView`) with filter and report | planned |
| Backup and restore | planned |
| Windows installer | planned |

## Technology

Java 25, JavaFX 25 (FXML), Maven. SQLite through JDBC.

## Build and run from source

You need JDK 25 and Maven.

```
mvn javafx:run
```

Data is kept in `.monday-capstone` in the user's home folder. Accounts are in
the SQLite file `monday.db`. Tasks and notes are still in a plain, unencrypted text file until
they move into the database.

## Table design

`users` and `login_lock` exist; the other tables are planned.

| Table | Columns | Encrypted |
|---|---|---|
| `users` | id, username, password_hash, key_salt | password is stored only as a salted PBKDF2 hash |
| `login_lock` | id, failed_attempts, locked_until | |
| `task_lists` | id, user_id, name, area (study or life) | |
| `tasks` | id, list_id, title, due_at, important, done, completed_at | title |
| `notes` | id, user_id, title, body | title, body |

`tasks.list_id` points to `task_lists.id`; the task table joins the two to show each task
with the name of its list.

## Code structure

| Package | Contents |
|---|---|
| `model` | the data classes: lists, tasks, notes, statistics |
| `db` | the SQLite database and all SQL |
| `security` | password hashing and the login rules |
| `storage` | saving and loading tasks and notes (to be replaced by `db`) |
| `sync` | reading the Moodle calendar |
| `ui` | windows, controllers, FXML and styles |

## Use of AI

This project is written with an AI coding assistant. See [AI_LOG.md](AI_LOG.md).
