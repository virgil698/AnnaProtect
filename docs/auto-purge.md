# Automatic Purging

Automatic purging removes old NekoProtect data on a daily schedule, helping keep database growth under control without requiring manual `/co purge` runs.

> **Note:** Automatic purging is not enabled by default.

## Configuration

To enable automatic purging, set `auto-purge` in `config.yml` to the amount of data you want to keep:

```yaml
auto-purge: 180d
```

This example keeps the most recent 180 days of NekoProtect data and automatically removes older data.

Supported values use the same style as NekoProtect command times, such as `7d`, `12w`, `6mo`, or compound values such as `1mo2w`. The minimum automatic purge value is `1d`. Set `auto-purge: false` to disable automatic purging.

The generated configuration also includes batch controls:

```yaml
auto-purge-time: 00:00
auto-purge-batch-size: 5000
auto-purge-batch-delay: 50
```

`auto-purge-batch-size` limits the rows affected by one statement. `auto-purge-batch-delay` is the pause in milliseconds between full batches. Larger batches finish sooner; smaller batches and longer pauses reduce competition with live logging and lookups.

## Schedule

Automatic purging runs once per day using your server's local time. By default, it runs at midnight.

To change the daily runtime, set `auto-purge-time: 03:30` in `config.yml`.<br>
Use 24-hour `HH:mm` server time.

After changing `auto-purge` or `auto-purge-time`, use `/co reload` or restart the server. Changes apply to the next scheduled run.

When automatic purging is enabled, NekoProtect logs when cleanup starts and how many rows were removed when it completes.

## How It Works

Automatic purging runs outside the server thread. SQLite, MySQL, and DuckDB remove old rows incrementally in configurable batches with short pauses between database work. ClickHouse uses its columnar retention path, dropping fully covered monthly partitions for an unfiltered time purge and synchronously removing rows from any partially covered partition.

Automatic purging does not rebuild SQLite, optimize MySQL, or run a ClickHouse `OPTIMIZE FINAL`. DuckDB performs a checkpoint after cleanup. Deleting rows helps control future growth, but it may not immediately reduce the database file or table size on disk.

Only one automatic purge can run at a time. If the server shuts down, a manual purge starts, a database migration or conversion starts, or the consumer is manually paused, the automatic purge stops safely and can continue during the next scheduled run.

## Important Notes

* **Not enabled by default:** Set `auto-purge` in `config.yml` to enable automatic purging
* **Background cleanup:** Automatic purging is designed to run while the server remains usable

## Existing Databases

If enabling automatic purging on a new database, no additional action is required.

If enabling automatic purging on an existing database, it is recommended to run a manual purge first using the same time value:

```text
/co purge t:180d
```

For MySQL, add `#optimize` if you want to reclaim disk space during the initial manual purge:

```text
/co purge t:180d #optimize
```

This lets the manual purge reduce the existing database size, while automatic purging helps keep the database from growing beyond the configured retention period afterward.

ClickHouse normally reclaims complete old partitions without `#optimize`. A manual ClickHouse purge accepts `#optimize`, but it runs the expensive `OPTIMIZE TABLE ... FINAL` operation and is generally unnecessary. DuckDB checkpoints automatically after a manual or automatic purge; `#optimize` has no additional effect for DuckDB.

## Status

Use `/co status` to see how many rows have been automatically purged since the last server restart.

## Troubleshooting

**Automatic purging won't start:**

* Verify `auto-purge` is set to a valid value of at least `1d`
* Verify `auto-purge-time` uses 24-hour `HH:mm` format
* Check the server console for automatic purge scheduling messages
