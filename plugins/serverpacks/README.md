# ServerPacks

Sends every resource pack listed in `config.yml` to players when they join, in order.

```yaml
required: true
prompt: "This server uses custom textures and sounds."
packs:
  - url: https://example.com/pack.zip
    sha1: 0123456789abcdef0123456789abcdef01234567
```

Entries with an invalid URL or a hash that isn't 40 hex characters are skipped with a warning.
`/serverpacks reload` (permission `serverpacks.admin`) reloads the list and resends it to everyone online.
