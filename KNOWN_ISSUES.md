# Void Dimension — Known Issues & Review Notes

Findings from the code review during 1.1.0 prep (2026-07-30), grouped by status.
Numbers match the original review list so they stay traceable.

## ✅ Fixed in 1.1.0

1. **Overlapping monoliths cancelled each other's force-loaded chunks.** Minecraft's
   forced-chunk set has no reference counting. Fixed with `MonolithChunkLoader` (a
   per-level ref counter) plus each monolith recording its exact forced set in NBT.
2. **Fast-falling items tunnelled through the levitator net.** The capture window
   (~1.6 blocks) was smaller than an item's terminal fall step (~1.96/tick). Fixed
   with a plane-crossing test in `FieldItemHandler`, matching the player net.
3. **Reducing `Base Chunk Radius` in config leaked forced chunks.** Unforce recomputed
   the radius from live config. Fixed by replaying the recorded forced set on release.
4. **Multiplayer void spawns collided and drifted.** 1000-bucket UUID hash + live
   player-count dependence. Fixed with a full-UUID 4096×4096 grid, count-independent.
5. **Negative `ShardTier` crashed the levitator on load.** `loadAdditional` clamped
   only the upper bound. Fixed with `Math.max(0, …)`. (Only reachable via corrupt NBT.)

## 🔭 Backlog (revisit later)

7. **Rescue-catch false positive** — `LevitatorClientHandler.GROUND_SCAN_DEPTH = 24`
   vs a rescue depth up to 512: free-falling in a tall open room *under* a field snaps
   you up to the net. Fix: scale the air scan to the rescue depth, or only rescue when
   near/approaching the net.
8. **Rescue-catch false negative on slow relog** — the field must load and register
   before rescue can fire; a slow chunk-load lets you fall past `rescueDepth` first
   (the exact case rescue targets). Fix: server-side "was on a net at logout" memory.
9. **Near-edge launch collapses to a hop** — in `clampLaunchToField`, standing within
   `LAND_MARGIN` of the edge means no downscale keeps the landing inside, so it drops
   to ~0. Fix: aim back toward center or cap at the max in-field launch. (Sneak already
   bypasses the clamp.)
10. **Fast items can be left floating** — `VoidLevitatorBlockEntity`'s `retainAll`
    prune drops the ID without restoring `noGravity`. Self-resolves on despawn (~60s).
    Fix: restore gravity in the prune path.
12. **Particle density perf ceiling** — density is configurable to 50 but the spawn
    gates saturate around 4–9; high values mean heavy client particle load with
    several fields. Fix: cap the effective density or scale the top end gently.
13. **Static client state, 1–2 tick flicker** — `LevitatorClientHandler` keeps player
    state in statics; on dimension-change/respawn/reconnect they linger a tick or two
    before the staleness checks reset them. Always self-heals. Fix: reset on those
    client events.

## 🚫 Not fixing (by choice)

6. **1×1 obsidian arrival pad** — arrival is safe (block placed before transfer), but a
   nudge/mob/knockback can drop you into the fall (recoverable via void-death →
   overworld). Left as-is.
11. **Teleporter finale particle fires the whole channel** — `remainingUseDuration < 20`
    is always true (use duration is 15), so the END_ROD "finale" plays the entire time.
    Cosmetic. Left as-is.

## 📝 Notes (not bugs)

- **`ModEvents` death-redirect is effectively dead code.** The void `dimension_type`
  (`bed_works:false`, `respawn_anchor_works:false`) already prevents void respawn
  points, so vanilla sends void-deaths to the overworld. Only matters if beds are ever
  enabled in the void.
- **Augment level is lost when a monolith is broken** — the loot table drops a plain
  block with no NBT. (Chunk release on break is correct; only augment progress is
  discarded.)
- **Sneak freezes you on the levitator net** — vanilla's ledge-protection finds no real
  block under the client-simulated net and cancels movement. Fixable only with a mixin.
