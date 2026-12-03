# InfiniteParkour

Endless, procedurally generated parkour. Every player gets a private lane in a void world, and the course is
built a few jumps ahead as they go.

- `/parkour join`, `leave`, `restart` and `top` (alias `/pk`).
- Rewards at checkpoints; reward items that don't fit are kept and handed out later.
- The player's game mode, flight and scoreboard are restored when they leave, and other commands are blocked
  during a run (`allowed-commands`).
- Every jump the generator makes is reachable: `./gradlew :parkour:courseCheck` walks a million jumps to prove it.

All messages in `config.yml` use MiniMessage.

| Permission | Default | Description |
| --- | --- | --- |
| `parkour.play` | everyone | Play and view the leaderboard. |
| `parkour.bypass` | op | Use every command during a run. |
