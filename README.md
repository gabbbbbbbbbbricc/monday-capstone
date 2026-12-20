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
| SQLite database with related tables | planned |
| Account, login, lockout and logout | planned |
| Encrypted titles and notes (AES-GCM) | planned |
| Task table (`TableView`) with filter and report | planned |
| Backup and restore | planned |
| Windows installer | planned |

## Technology

Java 25, JavaFX 25 (FXML), Maven. SQLite through JDBC is planned.

## Build and run from source

You need JDK 25 and Maven.

```
mvn javafx:run
```

Data is kept in `.monday-capstone` in the user's home folder. Until the database is added,
it is a plain, unencrypted text file.

## Planned table design

| Table | Columns | Encrypted |
|---|---|---|
| `users` | id, username, password_hash, key_salt | password is stored only as a salted PBKDF2 hash |
| `task_lists` | id, user_id, name, area (study or life) | |
| `tasks` | id, list_id, title, due_at, important, done, completed_at | title |
| `notes` | id, user_id, title, body | title, body |

`tasks.list_id` points to `task_lists.id`; the task table joins the two to show each task
with the name of its list.

## Code structure

| Package | Contents |
|---|---|
| `model` | the data classes: lists, tasks, notes, statistics |
| `storage` | saving and loading (to be replaced by the database layer) |
| `sync` | reading the Moodle calendar |
| `ui` | windows, controllers, FXML and styles |

## Use of AI

This project is written with an AI coding assistant. See [AI_LOG.md](AI_LOG.md).
