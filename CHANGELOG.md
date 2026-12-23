# Changelog

## 1.0.2

- The statue can no longer be taken back while the Wither is being born (by hand, piston, explosion or water), and it can't summon a second one.
- A Wither saved just after losing its first head no longer comes back flying and invulnerable.
- Spectators and creative players are no longer pushed or grabbed.
- `maxHealth` above 1024 now works. The game capped it silently before. A boss saved with such a setting comes back with the health it had, not refilled.
- The Nether Star follows `doMobLoot` and wither roses left by skulls follow `mobGriefing`.
- Hitbox state from the previous world is no longer picked up after switching worlds.
- Grabbing a rider takes them off the mount.
- The laser stays visible when the Wither itself is out of view.
- Heads, laser and arms move at the same speed at any frame rate. On a slow client the drawn laser fell behind the real one.
- The wither rose a skull leaves is placed after its explosion, not before it. The explosion used to break the rose at once. Chance and `mobGriefing` rule are unchanged.
- A Wither renamed with a name tag keeps the custom boss bar and shows its name on it.

## 1.0.1

- The game now refuses to start with a clear message when the old combined *Return to New Bosses* mod is installed next to this one, instead of crashing during loading.
- Client-side effect state of Withers that are gone is now dropped every tick, and everything is cleared when leaving a world. Before, it piled up over a long session and could be picked up by a new entity with the same id.
- Two config tooltips with a percent sign are escaped properly.
- Notes for complex mechanics are back in the code as short comments.
- The synced boss data is now defined from inside the boss class, so NeoForge no longer prints defineId warnings at startup.
- Java package and author renamed to com.eygarxion / Eygarxion.

## 1.0.0

- First standalone release, split out of *Return to New Bosses*.
