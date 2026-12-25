# Village Terrain Gentle

A Fabric mod for **Minecraft Java 1.20.1**. It keeps village pieces at the positions selected by world generation and reshapes the terrain around rigid village buildings before those pieces are placed.

## Behaviour

- Does **not** move villages, change structure spacing, change biome eligibility, or alter jigsaw placement.
- Detects structures in Minecraft's `#minecraft:village` structure tag.
- Processes rigid jigsaw pieces (normally houses, farms and similar buildings).
- Leaves `TERRAIN_MATCHING` pieces alone, so paths and roads can continue following the terrain.
- Uses one block below each building piece's bounding-box floor as its local ground target. Terrain below that level is filled; natural terrain above it is cut.
- Blends the adjusted ground back into the existing terrain with a smoothstep curve. The blend radius starts at 10 blocks, grows with the height difference, and is capped at 64 blocks.
- Only edits recognised natural terrain. Each column is checked before editing; a tree, structure block, or other non-natural obstruction causes that column to be skipped rather than partially changed.
- Skips water columns to avoid creating artificial islands.
- Skips individual columns with a vertical change greater than 96 blocks as a safety limit.

This is terrain shaping, not a guarantee that every possible village template can be made perfectly level. Unusual templates, non-natural obstructions, water, or very large height differences can cause individual columns to be skipped. The first version focuses on ordinary land-based village buildings.

## Install

1. Build the mod with **Java 17** and **Gradle 8.6 or newer**.
2. Put `build/libs/village-terrain-gentle-1.0.0.jar` in the Fabric 1.20.1 instance's `mods` folder.
3. Keep Fabric Loader installed. This mod does not require Fabric API; it uses Fabric Loader and Mixin only.

## World notes

- This affects **newly generated chunks only**. It does not retrofit villages in chunks that have already been generated. Back up your world and test in an unexplored area or a fresh test world.
- For the first test, temporarily disable other structure-terrain shaping mods. Two terrain shapers can both try to modify the same foundation and produce unwanted results.
- The mod uses the vanilla `#minecraft:village` structure tag. Modded village structures are included only when their structure is added to that tag.
- The first version deliberately skips water columns and tiny rigid pieces. It is focused on ordinary building foundations rather than docks, bridges, roads, or decorative posts.

## Build

Open this folder as a Gradle project in IntelliJ IDEA, or run `gradle build` from this folder with Gradle 8.6+ and Java 17 selected. The compiled mod is written to `build/libs/`.

## Implementation notes

The mixin injects at the start of `StructureStart.place`, after a village's pieces have been assembled but before those pieces are placed into the world. It uses the current chunk's write bounds, so terrain edits are clipped to the active generation region. The structure placement method and the vanilla village structure tag are part of the 1.20.1 Yarn API.
