# OasisJobs

Jobs that pay money and level up: miner, woodcutter, digger, farmer, hunter, fisher, enchanter and smelter.

- Join up to `max-jobs` jobs with `/jobs`. Leaving keeps your level.
- Pay grows with the job level. Levels, pay and XP curves are set in `config.yml`.
- No pay for blocks a player placed, mobs from spawners, spawn eggs or commands (`blocked-spawn-reasons`),
  or AFK fishing (`fishing-max-idle-seconds`).
- `/jobs top <job>` and `/jobs stats [player]` show the leaderboard and progress.

Requires Vault (or VaultUnlocked) and an economy plugin.

| Permission | Default | Description |
| --- | --- | --- |
| `oasisjobs.use` | everyone | Use jobs. |
| `oasisjobs.admin` | op | Reload the config. |
