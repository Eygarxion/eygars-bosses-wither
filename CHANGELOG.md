# Changelog

## 1.0.1

- The game now refuses to start with a clear message when the old combined *Return to New Bosses* mod is installed next to this one, instead of crashing during loading.
- Client-side effect state of Withers that are gone is now dropped every tick, and everything is cleared when leaving a world. Before, it piled up over a long session and could be picked up by a new entity with the same id.
- Two config tooltips with a percent sign are escaped properly.
- Notes for complex mechanics are back in the code as short comments.
- The synced boss data is now defined from inside the boss class, so NeoForge no longer prints defineId warnings at startup.
- Java package and author renamed to com.eygarxion / Eygarxion.

## 1.0.0

- First standalone release, split out of *Return to New Bosses*.
