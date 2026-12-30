# Changelog

## 0.1.1
- **Limits**: when an anchor is refused, the item count in your hand is right at once; it showed one too few before.
- **AFK Anchor**: the statue no longer keeps burning after lightning, burning arrows or fireballs, and potions and
  beacons no longer leave an effect on it that never runs out.

## 0.1.0
- **Chunk Anchors** in three sizes (1 x 1, 3 x 3, 5 x 5 chunks) keep chunks loaded and ticking without spawning mobs;
  a map picks the chunks.
- **AFK Anchor**: a statue of its owner that counts as a player for mob spawning, despawning and chunk loading;
  invulnerable, ignored by monsters, not in the player list, awake for a set time (8 hours at first, up to forever).
  Its name and skin can be changed, its name tag shows when you look at it; asleep it sits on its anchor.
- **Overview Scroll**: every anchor on the server with its owner's face and its name, with Teleport and Edit.
- Anchors keep a name given in an anvil; an AFK Anchor's becomes its statue's name.
- Limits per player and switches for the scroll in `config/afkanchors.json`.
