# JIT Observatory Documentation

This directory contains project documentation migrated from the JIT-Observe Notion workspace and organized as version-controlled Markdown.

## JVM and HotSpot LogCompilation

- [`<task>` — compilation task](jvm/log-compilation/task.md)
- [`<task_queued>` — queued compilation request](jvm/log-compilation/task-queued.md)

These references describe the semantics of the corresponding HotSpot `-XX:+LogCompilation` XML records, including event relationships, attributes, timing, and compatibility considerations.

## Project tracking

- [Notion task export](project/tasks.md) — snapshot of the 23 records in the Notion **JIT-Observe Tasks** database, with links to their GitHub Issues.

GitHub Issues remain the active task tracker: [Snoke19/jit-observ/issues](https://github.com/Snoke19/jit-observ/issues).

## Source and maintenance

The JVM reference pages were migrated from the Notion pages linked in each document. Preserve the source links when updating them. Since HotSpot's diagnostic log format is implementation- and version-dependent, verify claims against the relevant OpenJDK source and real logs for every JDK version the project intends to support.
