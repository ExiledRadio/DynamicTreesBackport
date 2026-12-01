# Architecture

A map of this repository. Dynamic Trees - Backport (modid `dtbackport`) is a Dynamic Trees add-on: the backports'
trees become Dynamic Trees species, grown in their vanilla shapes. The [README](README.md) says what it does; this
file only says where things are.

Code: `src/main/java/com/exiledradio/dtbackport/`, one flat package. Entry point: `DynamicTreesBackport` (the `@Mod`
class). No config file of its own; it reads Backport Core's `CoreConfig`.

## Layout

The family's standard classes mostly do not exist here:

| Class | Here |
|---|---|
| `ModConfig` | none; `CactusTextures` reads `CoreConfig.textures` and `CoreConfig.lookAndFeel` |
| `Content` | none; `Trees` registers every tree's blocks and species, each only when its backport is installed |
| `ClientSetup` | `ClientSetup`: branch and seed models, leaves tints |
| `Owners` | none |
| `NetworkHandler` | none |
| `LookAndFeel` | none |

Other client classes: `RootModels` (root models without ambient occlusion), `HeartTopModels` (creaking heart
branch faces), `CactusTextures` (resource pack fitting the 1.14 cactus to Dynamic Trees' cactus).

Shared tree machinery:

| Class | What it is |
|---|---|
| `Trees` | every backport tree, its blocks and species; fixed leaves block numbers per type |
| `BackportFamily`, `BackportSpecies` | the Dynamic Trees family and species of a backport tree |
| `BackportLeaves`, `BackportLeavesProperties`, `VanillaFoliageKit` | leaves with the backport's look, drops, tint and particles, in the vanilla foliage shape |
| `Shapes`, `Plan`, `Foliage` | vanilla trunk and foliage placers laid out as a log plan (same draws, same order) |
| `Branches`, `Canopy` | branch blocks keeping vanilla's leaf-decay and trunk-replace rules |
| `GrowthStages` | how grown a generated tree is, drawn from world seed and position |
| `Decorators` | vanilla tree decorators on the dynamic trees (mangrove vines and propagules, pale moss) |
| `VegetationRoots` | surface roots laid through ground plants |

## Features

| Classes | What it is | Backport (version) |
|---|---|---|
| `Shapes.cherry` | dynamic cherry (`CherryTrunkPlacer`) | Trails & Tales (1.20) |
| `Shapes.mangrove`, `MangroveRoots`, `MangroveRootBlock`, `MangroveRootSupport`, `MangroveSurfaceRoot`, `WetSapling`, `SeededPropagules` | dynamic mangrove and tall mangrove, prop and surface roots, underwater propagules | Wild Update (1.19) |
| `Shapes.azalea` | dynamic azalea (`BendingTrunkPlacer`) | Caves & Cliffs (1.17-1.18) |
| `Shapes.paleOak`, `CreakingHearts`, `HeartTopModels` | dynamic pale oak and the creaking heart in its trunk | Tricky Trials (1.21) |
| `Shapes.poplar` | dynamic red, orange and yellow poplar (`poplar_trunk_placer`) | Game Drops (26.x) |
| `BeeNestTrees`, `SaplingNests` | bee nests on dynamic cherries and mangroves; sapling-grown oak and birch nests | Buzzy Bees (1.15.2) |
| `DynamicTreeLitter` | leaf litter under Dynamic Trees' oaks, birches and dark oaks | Tricky Trials (1.21.5) |
| `CactusTextures` | 1.14 cactus textures on Dynamic Trees' cactus | Core modern textures (1.14) |

Versions are from the README, the class comments and the family cards in
[docs/curseforge/DESCRIPTION.md](docs/curseforge/DESCRIPTION.md).

## What comes from Backport Core

Checked against imports of `com.exiledradio.backportcore`:

- `compat.DynamicTrees`: the backports' decoration calls Core's `DynamicTrees.grow` with a `dtbackport:<tree>`
  species name; this mod registers the species and never calls `grow` itself outside `src/check`. `Decorators`
  looks up Core 1.5.0's `DynamicTrees.growing()` by reflection (false on an older Core).
- `waterlog.Waterloggable`, `waterlog.Waterlogging`: `MangroveRootBlock`, `MangroveSurfaceRoot` and `WetSapling`
  hold water; species, branches and roots place and test water through `Waterlogging`.
- `CoreConfig`: `CactusTextures` follows the modern textures and newer look settings.

See [Core's API](https://github.com/ExiledRadio/BackportCore/blob/main/docs/API.md).

## Moving into Core 1.6.0

- None of Q1-Q3 (model library, coremod helpers, wood sets/boats/`BiomeWeights`/composting) touch this repo.

## Coremod

None.

## Self-tests

No `-Pselftest`. Dynamic Trees needs Forge 2859+, so it never loads in this 2847 dev environment; the checks run on a
real Forge 2860 server (`E:\MincraftModding\testservers\dtrees`).

`src/check/java/com/exiledradio/dtbackport/check/` holds three check mods, added to the source set only with
`-Pcheck` and excluded from `jar` and `devJar`:

| Mod | Input file | What it checks |
|---|---|---|
| `SpeciesCheck` | `dtb-check.txt` | grows every species from its sapling and generates one through `DynamicTrees.grow`; `dtb-check-result.txt`, `dtb-trees.txt` |
| `SoilCheck` | `dtb-soil-check.txt` | grounds a species refuses at worldgen where the backport's vanilla rule accepts them |
| `GhostCheck` | `dtb-ghost.txt` | client copy of generated chunks against the server's, via a fake player |

```
gradlew checkJar reobfCheckJar -Pcheck
```

Put the check jar and the mod in the server's `mods/`, the input file in the server folder. Rebuild without
`-Pcheck` for release, and build last: `reobfJar` always reruns, but any run task afterwards rewrites `build/libs`.
`tools/render_trees.py` draws `dtb-trees.txt`.

## tools/

| Script | What it does |
|---|---|
| `render_trees.py` | renders `SpeciesCheck`'s `dtb-trees.txt` as isometric PNGs, one per tree |
| `mangrove_root_textures.py` | see-through variants and previews of the growing mangrove root's textures; `install <n>` writes one into the mod |
| `icon/dtb_icons.py` | icon candidates in the family frame, rendered with headless Edge |

## docs/

Plain Markdown on purpose: hand-written plans, API notes, patch notes and checklists, read on GitHub and in the
editor and diffed with the code, nothing generated.

- [docs/FUNGI_PLAN.md](docs/FUNGI_PLAN.md): plan for dynamic crimson and warped fungi (F0-F6) and smaller items
  from modern Dynamic Trees (T1-T5).
- [docs/curseforge/DESCRIPTION.md](docs/curseforge/DESCRIPTION.md): the CurseForge page.
- [docs/curseforge/CHANGELOG.md](docs/curseforge/CHANGELOG.md): release changelog, current to 1.1.1.
- [CHANGELOG.md](CHANGELOG.md): older developer changelog, last entry 1.0.3.
