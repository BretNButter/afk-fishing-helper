# AFK Fishing Helper

A RuneLite plugin that greys the screen while you are fishing — the
[AFK Crab Helper](https://github.com/1504681/afk-crab-helper) idea, for
fishing instead of the Gemstone Crab — and estimates how long until you
need to do something about it.

Display-only: it never clicks, moves, or interacts with the game.

## What it does

- **Grey distraction overlay** — a translucent grey wash covers the whole
  canvas while you are fishing (after the activation delay), and clears
  when you stop. Colour and opacity are configurable; grey (128,128,128)
  at 180 is the default.
- **Estimated time remaining** - measured live from your current
  session and recent trips, not a fixed table:
  - **Time to Full Inventory** — free slots divided by a generalised
    catch rate averaged over the current trip plus your last few
    completed trips, so a new trip gets an estimate immediately
    instead of waiting for its own sample. Banking (depositing a
    load of fish) starts a fresh trip, so the inventory and barrel
    baselines recalculate from the new haul.
    A carried **fish barrel** or worn **fish sack barrel** adds up to
    28 more slots while open (the barrel fills first, then the
    inventory). Barrel fill is estimated from catches, since the
    barrel's contents aren't readable — a plain fish sack stores
    nothing on its own. Toggle this off under "Count fish barrel
    capacity" for inventory-only estimates.
  - **Time to Next Level** — XP to the next level divided by your
    session XP/hr, using the official XP table.
  - **Time to XP Goal** (default) — session XP still needed to reach
    your configured goal, divided by XP/hr. The XP clock keeps running
    across trips, so banking does not reset your goal.
  - **All Estimates** — full-inventory and next-level estimates together.
- **Secondary line** — catches, fish/hr, XP/hr, elapsed session time, and
  free inventory slots.
- **Low-inventory flash** - the text flashes when you drop to a
  configurable number of free slots (2 by default), so you notice before
  you are full.
- **Full-screen flash** - the whole screen can flash for 2 seconds
  (opacity 75 by default) when the fishing spot you are at disappears
  or moves away, and again when your inventory (and open fish barrel)
  fills. Both flashes are **off by default**; enable them individually
  in Alerts. Duration, color and opacity are configurable.
- **No text** - turn off "Show overlay text" for no text at all: just
  the grey wash (and flashes, if enabled).

> Unlike the crab, fishing has no fixed lifetime, so there is nothing
> exact to count down. The estimate starts as "measuring..." and stabilises
> after a few catches. If you are *dropping* what you catch (Barbarian
> fishing, aerial fishing, ...) the inventory never fills, so the
> full-inventory estimate says "dropping (n/a)" - use Next Level or XP
> Goal instead.

## How detection works

Fishing is detected from the player targeting a fishing spot NPC -
no animation checks. The spot is tracked so a despawn or move away
can flash the screen. Catch messages (`You catch ...`, which arrive
as SPAM chat) classify the activity by fish caught, with location
overrides for Tempoross, raids and drift-net fishing. The session
resets after 5 minutes without a catch (configurable); banking
starts a fresh trip.

## Activities and fish

The **Activities** section turns the overlay on or off per method:
Barbarian, aerial, drift net, harpoon, rod/fly, nets, pots,
karambwan, leechfin, crystal harpoon, lantern harpooning and other.
**Minigames and bosses** (Tempoross, Fishing Trawler) and **raids**
(Camdozaal, Neypotzli) are off by default - combat, cannons, party
timers, and raid fish are ineligible for the fish barrel. The **Fish**
section turns it off for individual fish (leaping salmon, shark,
anglerfish, minnow, etc.), overriding the activity setting. Catching
a disabled activity or fish does not pollute the rate calculations.

## Building / running

You need Java 11+ (Temurin recommended) and IntelliJ IDEA Community
Edition, or just a JDK + Gradle wrapper.

```sh
# Windows
gradlew.bat run

# Linux / macOS
./gradlew run
```

This launches a development RuneLite client with this plugin loaded.
Enable **AFK Fishing Helper** in the plugin panel and fish — the overlay
appears after the activation delay.

Run the unit tests for the estimation maths with:

```sh
gradlew.bat test   # or ./gradlew test
```

## Publishing to the Plugin Hub

1. Push this repo to a **public** GitHub repository.
2. Fork [runelite/plugin-hub](https://github.com/runelite/plugin-hub),
   add a file under `plugins/` named `afk-fishing-helper` containing:
   ```
   repository=https://github.com/<you>/afk-fishing-helper.git
   commit=<40-character hash of your latest commit>
   ```
3. Open a pull request. `runelite-plugin.properties` already sets
   `build=standard` (no custom dependencies, so review is fast).

## Layout

```
src/main/java/com/afkfishinghelper/
  AfkFishingHelperPlugin.java    detection, session counters, ETA logic
  AfkFishingHelperOverlay.java   grey full-canvas overlay + centred text
  AfkFishingHelperConfig.java    plugin settings panel
  EtaMath.java                   pure estimation maths (unit-tested)
src/test/java/com/afkfishinghelper/
  AfkFishingHelperPluginTest.java  dev-client launcher (gradlew run)
  EtaMathTest.java
```

## Credits

Detection/animation approach follows RuneLite's built-in Fishing plugin;
the grey full-screen overlay and activation/hide-delay pattern follow
[AFK Crab Helper](https://github.com/1504681/afk-crab-helper) by
1504681.

## License

BSD 2-Clause License — see [LICENSE](LICENSE).
