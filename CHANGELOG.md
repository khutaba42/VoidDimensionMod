# Changelog

## 1.1.0

The big one — a whole new way to survive and get around the void, a fully
reworked monolith, and a stack of fixes.

### New
- **Void Levitator** — a safety net stretched over the endless void. Fall onto
  it and it catches you; stand and walk it like solid ground; hold **jump** to
  charge, then release to **launch** yourself across your build. Launches are
  clamped so you don't overshoot the edge (sneak while releasing to go
  uncapped). Widen the field with Amethyst Shards.
- **Monolith augmentation** — feed a Void Monolith **Amethyst Shards** to grow
  the area it keeps loaded. **Sneak + right-click** with an empty hand to step
  it back down and get the shard back, and **breaking** either block now returns
  every shard you invested.
- **In-game config screen** (Mods → Void Dimension → Config) — particles,
  levitator launch feel, monolith settings, and the force-area outline.
- **Force-area outline** — right-click a monolith to see exactly which chunks it
  is holding loaded. Duration is configurable, or set it to always-on.
- New advancement: **Crystal Resonance**.

### Changed
- **Void Monolith redesign** — from a plain cube into a tapered **obelisk** with
  a glowing blue void-crystal texture and a brighter crown, orbited by three
  synced motes.
- **Amethyst Shards** are now the upgrade item for both the monolith and the
  levitator (previously echo shards).

### Fixed
- Overlapping monoliths no longer cancel each other's force-loaded chunks.
- Force-loaded chunks no longer leak when the config radius is changed.
- Fast-falling items no longer drop straight through the levitator net.
- Players no longer fall into the void after relogging on the net.
- Multiplayer void spawns no longer land players on top of each other.
- Removed a couple of dead config options and hardened save loading against a
  rare crash.

Built for Minecraft 1.21.1 (NeoForge).

## 1.0.0

- Initial release: the Void Dimension, the Void Teleporter, the Void Monolith,
  a custom biome, dimension rules, and config options.
