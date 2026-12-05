# Dynamic Trees - Backport

Source: https://github.com/ExiledRadio/DynamicTreesBackport · CurseForge: https://www.curseforge.com/minecraft/mc-mods/dynamic-trees-backports

Compatibility between [Dynamic Trees](https://www.curseforge.com/minecraft/mc-mods/dynamictrees) (1.12.2, 0.9.x) and
the Backport family. The family's new trees become dynamic trees, shaped like their vanilla trees:

| Tree | Backport | Shape (vanilla placer) |
|---|---|---|
| Cherry | Trails & Tales | `CherryTrunkPlacer`: one to three branches; with one, the trunk stops and the crown leans off to one side |
| Mangrove, tall mangrove | Wild Update | `UpwardsBranchingTrunkPlacer` on a raised trunk, prop roots (`MangroveRootPlacer`) arching into mud or water |
| Azalea | Caves & Cliffs | `BendingTrunkPlacer`: oak logs bending at the top, azalea leaves, one in four flowering, rooted dirt below |
| Pale oak | Tricky Trials | `DarkOakTrunkPlacer`: a thick trunk leaning near the top, limbs hanging from the crown; grows from one sapling or acorn |
| Poplar (red, orange, yellow) | Game Drops | 26.x `poplar_trunk_placer`: a tall trunk with short branches four from the top |
| Huge crimson and warped fungi | Nether Update | `Shapes.fungus` plan (vanilla's stem heights, ribs under the cap), tapering DT stem on `RootyNylium`, wart-block hat grown by `FungusKit` (hanging cells, after modern DT's `NetherFungusLeafCell`) with shroomlights and weeping vines (`Decorators`); own seeds; the sapling grows only with bone meal; `megacrimson`/`megawarped` species thicken to radius 24 (6% of generated, or a bone-mealed 2x2) |

Each tree exists only when its backport is installed. Each tree has a seed (`dtbackport:<tree>seed`); a
placed sapling (the propagule, the azalea bush) becomes Dynamic Trees' sapling of the tree at once. Generated trees grow where the backport puts its static ones: its biome
decoration asks Backport Core's `DynamicTrees.grow` first. Leaves keep their backport's particles and tint.

A creaking pale oak is a dynamic tree with the heart in its trunk: a pale oak branch block that is Tricky Trials'
creaking heart (`CreakingHearts`), placed in a grown trunk on worldgen pale oaks (one in eighteen, about vanilla's
hearts per area). It wakes at night, spawns and tethers its creaking, and glows with Tricky Trials' glow switch.
Felled, it drops as vanilla's heart breaks (itself with Silk Touch, otherwise resin, plus experience) and its creaking
crumbles. Hit, its creaking grows resin on the tree near the heart (Tricky Trials 1.3.0's `CreakingHeartHost` and
`ResinBark`): whole logs, and the thick trunk's side shells, where `CreakingHearts.bark` tells Tricky Trials how far
the bark is set in (24 - radius px) so the clump is drawn flat on it.

Requires Dynamic Trees 0.9.27+ (Forge 14.23.5.2859+) and Backport Core 1.7.0+; the backports' tree hooks are in
Trails & Tales 1.0.5, Wild Update 1.1.4, Caves & Cliffs 1.1.6, Tricky Trials 1.2.0 (1.3.0 for resin from the creaking),
Game Drops 1.0.2 and Nether Update 1.3.0.

## How the shapes work

`Shapes` lays out each vanilla trunk placer's logs as a `Plan` (same draws, same order), with short twigs where the
foliage placer would put leaves. Worldgen places the plan whole as a JoCode. A growing tree's signals follow the plan
for its root (seeded by world seed and position), one block a growth pulse, and stop at its tips.

## Testing

Dynamic Trees cannot run in the 2847 dev environment. `gradlew checkJar reobfCheckJar -Pcheck` builds
`check/SpeciesCheck`; with `dtb-check.txt` in a Forge 2860 server's folder (see `E:\MincraftModding\testservers\dtrees`)
it grows every species from its sapling and generates one, writes `dtb-check-result.txt` and `dtb-trees.txt`, and
`tools/render_trees.py` draws the trees. The fungi have their own check (`check/FungusCheck`, plan `dtb-fungi.txt`, in
the Nether; rig `G:\VBPTest\dtfungi`). Rebuild without `-Pcheck` for release.
