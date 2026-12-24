# Changelog

## 1.1.0

### Animations

- Every movement of the Wither is new, from the claws to the crash after it loses its flight. The body now starts a blow and the arm follows. Before, single parts turned on their own.
- The heads look at their target while the body does something else. Skulls leave from the open mouth, and the head kicks back a little.
- Whoever is grabbed hangs in the closed fist. They used to float beside it.
- Movements run into each other instead of jumping from one pose to the next.
- Damage is the same and reach nearly so. Claws, leap and poison come 0.15 seconds later than before.

### Rotting ground

- The ground around the Wither no longer turns in rings. The rot starts under the statue and creeps outward in veins for about a minute, first a few patches, then everything between them. Plants wither, poppies turn into wither roses, leaves get thin.
- `arenaRadius` is still how far it goes, and the ground outside stays as it is.

### Ghouls

- New: on the ground, with two heads left, the Wither digs its hands into the earth and pulls three ghouls out of the soul sand around you. If there is no soul sand near you, the spot rots first. They run on all fours, leap and claw, and fall apart when the Wither dies.
- They have 40 health and hit for 8. It doesn't call new ones while one of them is still up. All of it can be changed or turned off in the config (`ghouls`, `ghoulHealth`, `ghoulDamage`, `ghoulCooldown`).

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
