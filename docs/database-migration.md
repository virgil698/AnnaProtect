# Database Migration

AnnaProtect includes an in-place migration from its active SQLite database to a new embedded DuckDB database while retaining source history. Changing `database-type` by itself does not migrate any data.

> **Note:** The built-in migration supports only SQLite to DuckDB. Other backend combinations remain available through the optional Patreon migration extension.

## Overview

The built-in migration moves the active SQLite database to DuckDB. The active backend is always the source, and the command argument selects the destination.

## Command Usage

| Command | Parameters | Description |
| --- | --- | --- |
| `/co migrate-db` | `duckdb` | Migrate the active SQLite database to DuckDB |

The command must be run from the server console. The active database must be SQLite, and `plugins/AnnaProtect/database.duckdb` must not exist.

For example:

```text
co migrate-db duckdb
```

## Before You Start

1. Make a normal backup of the source database and `config.yml`.
2. Leave `database-type` set to the source backend and keep `database-lock: true`.
3. Leave `database-type: sqlite` selected and verify that `database.duckdb` does not exist.
4. Verify that the target volume has enough storage for both a staging copy and the finished DuckDB file.
5. Run the migration during a quiet maintenance period, with no purge, rollback, reload, or other database operation in progress.

Prepare the target as follows:

| Target | Preparation |
| --- | --- |
| SQLite | The active `plugins/AnnaProtect/database.db` remains unchanged throughout the migration. |
| DuckDB | `plugins/AnnaProtect/database.duckdb` must be a new database file. The migration writes a sibling `.migrating` file and publishes the final file only after verification succeeds. |

Embedded SQLite and DuckDB use the fixed `co_` table prefix.

## During Migration

AnnaProtect pauses database persistence, waits for active database work to finish, and copies data in bounded batches. The console reports each non-empty table after its rows have been copied and verified, then rebuilds the DuckDB spatial index before activation.

New events logged while migration is running remain in the in-memory consumer queue. After successful activation, they are written to the target; if migration fails and the source is restored, persistence resumes there instead. Queued events are not stored for recovery after a process restart, and database-backed commands may report that the database is busy. Large migrations can take hours and use significant CPU, memory, disk, and network bandwidth, so keep server activity low and do not stop or restart the server until the command reports success or failure.

Do not run `/co reload`, start a purge or rollback, or otherwise change database configuration while migration is running. AnnaProtect rejects these conflicting operations, but they should not be used as part of the migration procedure.

## Data Integrity

The migration copies all logical AnnaProtect history and reference data, including rollback state and entity tracking. It preserves copied row IDs.

AnnaProtect compares every copied data row before activation, initializes DuckDB row-ID sequences after the largest source ID, and rebuilds its spatial index. Database-lock metadata is initialized separately.

Source history rows are not deleted, replaced, or modified.

## After a Successful Migration

1. AnnaProtect atomically changes `database-type` in `config.yml` to `duckdb` before queued writes resume. If the legacy `use-mysql` option exists, it is updated to `false` at the same time. Comments and unrelated settings are preserved.
2. The running server immediately begins persisting queued and new events to the target. Keep the server in maintenance mode until the restart check below succeeds.
3. Review the completion message and server log, then test `/co status` and a representative lookup.
4. Restart once and verify that AnnaProtect reconnects to the same target and can still read old and new records. No manual database selector edit is required.
5. Resume normal activity and test a newly logged change.
6. Keep the source backup until the migrated database has been verified. Archive or remove it only when you are satisfied that the migration is complete.

## Failure and Recovery

The command does not resume a partial migration. A failed or interrupted attempt leaves the source database intact and can leave `database.duckdb.migrating`; remove only that staging file before retrying. If activation fails after the verified DuckDB file is published, keep both databases until you have reviewed the server log, then remove only the failed DuckDB target before retrying. Never clean or replace the SQLite source database as part of retrying.

If target activation or the atomic `config.yml` update fails after verification, CoreProtect restores the source when possible and does not resume writes on the target. The selector is changed only after the target has initialized successfully, so an interruption before that change restarts on the source, while an interruption after it restarts on the verified target. If neither the target nor source can be initialized, persistence is halted to avoid writing to an unknown database state. Correct the connection or configuration problem and restart the server; any events still queued only in memory cannot survive that restart.

## Troubleshooting

### Migration Does Not Start

* Confirm that the command is being run from the console with `database-type: sqlite`.
* Keep `database-lock` enabled and wait for any purge, rollback, reload, or previous migration to finish.
* Check that the target namespace contains no CoreProtect data. DuckDB must use a new database file.

### Connection or Schema Failure

* Verify that the DuckDB native library can run on the host and that the target volume has sufficient storage.

### Verification Failure or Interruption

* Review the server log for the table and row reported by the failure.
* Keep the source database and backup intact.
* Remove only the failed `.migrating` file or failed DuckDB target after reviewing the log, then retry during a quieter maintenance period.

### Automatic Configuration Update Fails

Check that `plugins/AnnaProtect/config.yml` is a regular, writable file on a filesystem that supports atomic replacement. AnnaProtect reports the migration as failed and restores the source before persistence resumes. The verified target still contains the copied data, so clean only that failed target before retrying; do not manually select it or delete the source.

## Getting Help

If a migration fails, keep both databases intact and review the complete error and surrounding server log. When asking for help, include your AnnaProtect version, the complete migration error, and the relevant log excerpt.
