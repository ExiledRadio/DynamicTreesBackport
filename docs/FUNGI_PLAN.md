# Dynamic crimson and warped fungi: plan

On 2026-12-01 the user asked for Dynamic Trees - Backport (DTB) to grow the Nether's huge fungi as Dynamic Trees, the way modern Dynamic Trees 1.21.1 does. Today:
- DTB has no fungus code.
- Nether Update Backport (NUB) places static huge fungi: `fungus/HugeFungus.java`, from `biome/NetherDecorator.java:171,179` and the bone meal path in `fungus/BlockNetherPlant.java:119`.

## The target

**Vanilla first.** The shape follows vanilla 1.16's `HugeFungusFeature`, as DTB's other trees follow vanilla's trunk placers:
- a stem 4-13 tall, or 8-26 for the planted "mega" variant with a 3x3 stem;
- a cap of wart blocks and shroomlights hanging down from the top;
- weeping vines under crimson caps.

Modern Dynamic Trees (`release/1.21.1`) is the reference for how a fungus behaves as a Dynamic Tree:
- **Growth:** `NetherFungusLogic`. The stem goes straight up, and side signals keep only 2 energy (3 for mega), so the cap stays tight.
- **Leaves:** `NetherFungusLeafCell` keeps the cap hanging.
- **Features:** a wart-block leaves type, plus shroomlight and weeping-vine post-generation features.
- **Rules:** nylium is the soil, the fungus item is the sapling, and saplings don't grow on their own.

Their sources are in `common/src/main/{java,resources}` on `release/1.21.1`: `NetherFungusFamily`, `NetherFungusSpecies`, `NetherFungusLogic`, `NetherFungusLeafCell`, and `trees/dynamictrees/{families,species}/crimson|warped|mega_crimson`.

**What Dynamic Trees 1.12 already allows:**
- it doesn't block the Nether (its dimension blacklist is only dim 7);
- `GroundFinder` has a below-ground mode;
- `DirtHelper` has `netherlike` and `funguslike` soil types;
- `BlockTrunkShell` can make trunks thicker than one block.

**Not confirmed yet** (F0 settles these):
- whether DT 1.12's leaves properties can set a light requirement of 0 and turn off flammability;
- whether its rooty block can look like nylium.

## Phases

### F0. Spike (answer the unknowns first)
- A throwaway crimson species on a G:\VBPTest rig with DT 0.9.29 and NUB. Grow one from a command on crimson nylium in the Nether.
- Answer:
  - does growth tick in the Nether;
  - can leaves work with no light and no burning;
  - what the rooty block looks like on nylium;
  - does Core's `DynamicTrees.grow` find our species there.
- Write the answers here before any real work. If the rooty block can't look like nylium, the fallback is a DTB rooty nylium block (crimson and warped) that copies nylium's model and drops nylium.

**F0 answers (2026-12-01, rig `G:\VBPTest\dtfungi`: Forge 2860, Dynamic Trees 0.9.29, Core 1.5.1, NUB 1.2.1, check `check/FungusCheck`, plan `dtb-fungi.txt`):**
- **Growth in the Nether: yes.** The Nether uses Dynamic Trees' default biome database (its blacklist holds only dim 7), so rooty blocks tick and grow there: an oak in the Nether grew at rate 0.8 (a branch per few pulses). Its leaves did not grow: the Nether has no sky light (0), and Dynamic Trees' leaves want 13.
- **Wart leaves with no light and no burning: yes.** `LeavesProperties` takes a light requirement of 0 and flammability and fire spread 0. Our `WartLeaves` also skips the light check, takes the wart block's material, hardness, sound and drop, and is a solid opaque cube.
- **Rooty block on nylium: no.** Dynamic Trees' rooty dirt copies only grass- and ground-material dirt-like soils (nylium is rock), falls back to dirt and decays to dirt. So DTB has its own `rootycrimsonnylium` / `rootywarpednylium`: Dynamic Trees' roots model over the nylium, decaying to that nylium. It drops netherrack, as vanilla nylium does without silk touch.
- **Core's `DynamicTrees.grow` in the Nether: yes.** Add-on species only need Dynamic Trees active in the dimension. `grow(world, pos, rand, "dtbackport:crimson")` returns true in dim -1.

**Design changes these led to (F1-F3 as built):**
- **The fungus grows whole, at once, as vanilla's does.** It is not grown step by step through `NetherFungusLogic`. `HugeFungusPlacer` is NUB's `HugeFungus` draw for draw, so a dynamic fungus is block for block the static one from the same random. A forest therefore keeps its fungi and everything placed after them. Once standing, it does not grow, rot or drop seeds: felling, rooty soil and the wart hat are what make it dynamic.
- **Nylium only, never netherrack.** Vanilla's `validBaseState` is the nylium, and allowing netherrack would add fungi.
- **A thick (3x3) generated fungus stays static** (6% in vanilla). It is placed from the same draws with NUB's blocks. The mega question is still open.
- **No DT seed item.** The NUB fungus is what you plant, and bone meal (40%, vanilla) grows it through `HugeFungus.grow`. A bone-mealed fungus is told from a generated one by its random: `ItemDye` hands over `world.rand`.
- **No stripping.** Dynamic Trees 1.12 has no stripped branches, so felled stems drop NUB's stems, which strip as usual.
- **A cut-off hat stays.** A wart block with no stem through its hat becomes the plain wart block, as vanilla's hats never decay.

### F1. Families, species and blocks (DTB)
- **Families:** `dtbackport:crimson` and `dtbackport:warped`. Fireproof stems drop NUB's stems, and stripping gives NUB's stripped stems. Use NUB's stem and hyphae blocks as the primitive logs, and take them from NUB by name, as the mangrove takes Wild Update's.
- **Leaves:** a wart leaves type per fungus (nether wart block, warped wart block): no light requirement, not flammable, never decays into nothing. Drops follow vanilla: breaking a wart block gives the block.
- **Seeds:** the fungus item is the seed. Planting needs the matching nylium, and bone meal grows it as vanilla does: crimson on crimson nylium only, warped on warped.
- **Mega variant:** the 3x3 stem that vanilla's planted fungi can't make. Vanilla's "planted" huge fungi are always 1 wide, so the mega one is worldgen-only, with weight 1:4 like modern DT. The user decides in F1 whether we keep it at all: vanilla has no 3x3 fungus.

### F2. Growth and shape (DTB)
- Port `NetherFungusLogic`'s rules onto DTB's plan approach (`Shapes`), so a grown fungus matches vanilla's `HugeFungusFeature` silhouette:
  - stem height from vanilla's ranges;
  - the cap radius stepping down;
  - the hanging skirt from vanilla's `placeHatBlock`;
  - wart blocks with vanilla's decoration chance;
  - shroomlights about 5% of cap blocks, as vanilla (modern DT uses 30%, up to 4).
- **Post-generation:** weeping vines under crimson caps (vanilla's chance), placed with NUB's vine blocks.
- **Felling:** the stem fells like any DT tree. Wart blocks and shroomlights fall with it and drop as vanilla. Weeping vines break when their support goes.

### F3. Soil (DTB)
- Nylium (NUB's crimson and warped) as soil, through the F0 answer: either DT's rooty block mimicking nylium, or DTB's own rooty nylium blocks.
- Netherrack allowed at worldgen only, as modern DT does.
- Rooty nylium reverts to nylium when the tree is gone.

### F4. Worldgen and bone meal (NUB)
- `NetherDecorator`: in crimson and warped forests, call `DynamicTrees.grow(world, pos, rand, "dtbackport:crimson" / "dtbackport:warped")`. Fall back to `HugeFungus` when it returns false: DT not installed, DTB missing, or the spot refused.
- `BlockNetherPlant` bone meal: the same, so a planted fungus grows dynamic.
- Keep vanilla's counts and placement, so forests don't get denser or thinner. Compare fungus counts per region before and after.
- With DT installed and DTB missing, nothing changes.
- Lighting: shroomlights must light up after growth. Check the 1.12 light-resend trap (memory `feedback_112_server_light_never_resent`).

### F5. Compat and edge cases
- BoP's Nether biomes and NUB's BoP Nether support: dynamic fungi only where NUB already places huge fungi.
- Fluidlogged API: nothing to waterlog. Lava doesn't burn stems or caps.
- Saves: existing static fungi stay as they are; only new growth is dynamic.
- Dynamic Trees' own config: respect its dimension blacklist and its "replace vanilla trees" switches.

### F6. Tests and release
- **Self-tests (`-Pselftest=all`):**
  - grow each species on its nylium;
  - refuse the wrong nylium;
  - bone meal grows it;
  - felling drops stems, wart blocks and shroomlights;
  - the rooty block reverts when the tree is gone;
  - the NUB fallback works without DTB.
- **Screenshots:** a crimson and a warped forest from the same seed, before and after, with shaders per the family rule. Grown fungi side by side with vanilla's shape.
- **Versions:** DTB minor bump (1.2.0), NUB patch bump, and Core only if `grow` needs changes. Changelog lines in each. DTB's CurseForge description gets a fungi line.

### F1-F6 results (2026-12-01)
- **Branches** (not pushed, not merged):
  - DTB `claude/dtb-fungi` (worktree `Workspaces/DynamicTreesBackport-fungi`), 1.2.0.
  - NUB `claude/nu-dynamic-fungi` (worktree `Workspaces/release/NetherUpdateBackport-dtfungi`), 1.2.2, cut from `release-1128` at a028cef (1.2.1). `release-1128` has since moved to 1.3.0 (Core 1.6.0), so rebase before merging.
- **FungusCheck** (`fungi 100`, `growth`): 92 pass, 0 fail.
  - The dynamic fungus equals NUB's static one block for block and draw for draw: 100/100 per wood, 6 of them thick and static.
  - A second fungus on the same spot: 25/25.
  - Wrong nylium refused with no draw. Planted: 40/40 dynamic and none thick. Bone meal through NUB's hook: 12/12 dynamic.
  - Felling takes the hat, shroomlights and vines, and the hat drops as wart blocks. A cut-off hat becomes plain wart blocks. The soil goes back to nylium. Shroomlights are lit 15. The hat has flammability 0.
- **F4 counts** (`survey`, seed 8675309, five areas; stem columns standing on nylium):
  - DTB + NUB 1.2.2 against NUB 1.2.1's static fungi: identical in every area (749, 388, 184, 42, 145).
  - NUB 1.2.2 without DTB (Dynamic Trees installed): also identical.
  - Two causes had to go before the counts matched:
    - Vanilla's checks for a wart block (vine features, mob spawning) and for nylium under a second fungus on the same spot. NUB's `FungusContent.wart` and `HugeFungus.onNylium` now accept a block whose pick block is the wart block or the nylium.
    - A stem broken by something in its way now goes on as static stem blocks, as vanilla's does.
- **F5, by code, not run in game:**
  - BoP's nether biomes in NUB's BOTH mode get no NUB forest decoration, so no fungi there, dynamic or not.
  - Fluidlogged API: no block of the fungus holds water.
  - Existing static fungi stay static. Only new growth is dynamic.
  - Dynamic Trees' dimension blacklist and `worldGen` off make Core's `grow` answer no, and NUB places the static fungus.
- **Screenshots (Complementary r5.7.1, the family preset):** `Releases/DynamicTrees-Backport-screenshots/fungi/`, with a crimson and a warped forest before (NUB 1.2.1, static) and after (DTB 1.2.0 + NUB 1.2.2), plus `fungi-before-after-sheet.jpg`.
  - The rig is `G:\VBPTest\dtfungi-shots`: a server and a client copied from showcase-ccdtb, with ShotProbe on port 25786 taking a `cmd` request. Same seed and camera tour for both worlds.
  - The pairs match block for block; only DT's roots on the nylium differ.
  - The crimson framing is weak (dark, the fungi far back), so it needs a better spot before anything is published.
  - Don't send `/forge setdim` over RCON: it runs off the server thread and crashed the server. Send it through the client's chat (ShotProbe `cmd`).
- **Mega (3x3) dynamic fungus: built (user, 2026-12-04: "Make them dynamic").** These are vanilla's thick generated fungi, about 6%, worldgen only and never from bone meal, placed draw for draw as before. Only their stem blocks change.
  - Each stem block is `dtbackport:<wood>megabranch`: a `FungusBranch` with `mega` set, whole, on rooty nylium under the center.
  - Dynamic Trees walks every adjacent tree part, so `FungusBranch.analyse` now walks a 1-wide stem only up and down (two fungi whose stems touch stay two trees), and a mega stem also sideways into the same family's mega blocks.
  - The mega walk keeps its own visited set, because the 3x3 joins in loops, and the family's walk depth is 1024.
  - Two thick fungi whose stems touch would join; that's rare and accepted.

## F7. Redesign: fungi built the Dynamic Trees way (2026-12-04)

The user play-tested 0f8dafa and rejected the fungi as built:
- the thick stem drew as the missing texture (fixed in a182f35);
- there were no saplings;
- they "don't look anything like dynamic trees".

They want what the other DTB trees have: a vanilla silhouette built from Dynamic Trees parts. Worldgen parity with NUB's static stems is dropped as a goal. Vanilla-first now means a fungus should read as vanilla's huge fungus.

**Design (as cherry, azalea and poplar):**
- **Families and species** go through `Trees.Def` and `BackportSpecies`, like every other DTB tree, so they share plan growth, seeds, growth stages, tidy and soil code.
  - Families: `dtbackport:crimson`, `dtbackport:warped`.
  - Log: NUB's stem. Leaves: the wart block, kept as `WartLeaves` (solid, no light, no fire, drops the wart block).
  - Soil: the wood's nylium, through `RootyNylium`.
- **Seed and sapling:**
  - Seed: `dtbackport:crimsonseed` / `warpedseed`, drawn from NUB's fungus item as the other seeds are from their saplings.
  - NUB's fungus is the sapling: with Dynamic Trees' `replaceVanillaSapling` on, a placed fungus becomes the dynamic sapling, as the other backport saplings do.
  - Dirt bucket trades, as the others.
  - As in modern DT, the sapling doesn't grow on its own; bone meal grows it. Once a tree, it grows on random ticks like every DT tree.
- **Shape (`Shapes.fungus`):** vanilla's proportions as a plan.
  - A straight stem of vanilla's height: 4-13, doubled one time in twelve.
  - Short ribs under the cap: 1-3 blocks out in the four directions, from the top 2-3 stem blocks. Hats are 2 out, 3 for tall ones.
  - Wart leaves grow round the ribs with a hanging cell kit, as modern DT's `NetherFungusLeafCell`: the cap closes over the top, and its skirt hangs 1-3 below the ribs.
  - The stem tapers as DT's do, thin when young and whole at the base when grown, using the family's tapering as for azalea and poplar.
- **Decoration** as post-generation and post-growth features, at vanilla's rates:
  - Shroomlights: about 5% of cap blocks, at least one in a grown cap.
  - Weeping vines under crimson caps.
- **Worldgen:** NUB's forest placement still calls Core's `grow` at the same spots, so there is still one fungus per vanilla attempt in the same places. The fungus generates from its plan at DTB's growth stages: most grown, some young.
- **Felling, soil and lava:** unchanged from F1-F3.

**Choices for the user before building:**
1. **The thick variant:** drop it, or keep it as a DT thick trunk. A thick trunk widens to about 3 across as it grows, like the pale oak's. It would generate at vanilla's 6% and also grow from four fungi in a 2x2.
2. **The cap:** grown by DT's leaf kit (the DT look, varies tree to tree, fills as it grows), or vanilla's hat outline placed from the plan (exact vanilla shape, less DT).

**Built (2026-12-04).** The user chose 1b (keep the thick variant as a DT thick trunk) and 2a (DT leaf kit).
- Deleted the static path: `Fungi`, `FungusFamily`, `FungusSpecies`, `FungusBranch` (the mega branch), `HugeFungusPlacer`.
- `Trees.Def` fungus defs: families `crimson` and `warped` with species `crimson`/`megacrimson` and `warped`/`megawarped`, seeds `dtbackport:crimsonseed`/`warpedseed`, and `RootyNylium` soil with a tile-entity twin for the mega species.
- `Shapes.fungus` is the plan. `FungusKit` is the hanging cell kit. `WartLeaves.Properties` is the wart block as DT leaves.
- The sapling only grows with bone meal (`Trees.BONEMEAL` gates `transitionToTree`); after that the fungus grows on random ticks.
- Bone meal on four fungi in a 2x2 grows `mega*`, as does 6% of generated fungi. Its trunk thickens to radius 24 (3 across).
- Shroomlights (user, same day: "in normal minecraft shroomlights spawn hidden under the dense canopy") go only in dry wart covered by wart above and on all four sides, one in ten. `tidy` holds the hat through them and removes any that a changed hat leaves showing.
- FungusCheck v2, 12 runs a wood on `G:\VBPTest\dtfungi`: 33 pass, 0 fail. Generated fungi taper (r2-4 to 1), have hats of 40-70 wart, at least one shroomlight with none showing, and vines. A bone-mealed fungus grows on. A 2x2 grows a mega fungus with a base of r24. The sapling ignores ticks and grows with bone meal. Wrong nylium is refused, and felling is clean.
- Looked at in the shots client with shaders: no missing textures (the creaking pale oak sapling model, from before this work, is the only one missing), tapering stems, the thick trunk, and hats lit only from below.

## Decided defaults (2026-12-04)
The open calls were left unanswered, so they take vanilla's side. The user can change any of them:
- `MangroveRootSupport.cutOff = KEEP_ALL`: cut-off mangrove roots stay, as vanilla's.
- Later the same day the user decided the other two: the mega fungus is built (above), and so is podzol under old azaleas (T4).

## Smaller items from the same comparison (T1-T5)

The same review of modern Dynamic Trees turned up a few smaller things worth taking. Each is its own small change. Vanilla still wins where they disagree.

### T1. Mangrove roots in water and mud
- **Modern DT:**
  - roots in water never rot;
  - each root has a layer: exposed, muddy mangrove roots, or covered by mud;
  - breaking a covered root leaves the root behind.
- **Ours:** `MangroveRoots` copies vanilla's `MangroveRootPlacer`, which already places muddy mangrove roots where roots meet mud. `MangroveRootSupport` removes roots cut off from the trunk. Vanilla never removes mangrove roots: they're plain blocks.
- **Do:**
  - (a) check that a root under water or in mud is never removed by `MangroveRootSupport`, the same as everywhere in vanilla, and decide with the user whether cut-off roots should stay everywhere (vanilla) or only in water and mud (modern DT);
  - (b) check that growth thickening turns roots into muddy roots where they enter mud, as vanilla's placer does at worldgen;
  - (c) test that waterlogged roots keep their water through growth and felling.

**Done (2026-12-01):**
- (a) Before, a cut-off growing prop root went; whole roots stayed. Now `MangroveRootSupport.cutOff` defaults to `KEEP_ALL` (vanilla: every cut-off root stays). `KEEP_WET` is modern DT's rule (dry ones go, those in water or on mud stay). **Decided default (2026-12-04): `KEEP_ALL`.** The user can switch it. The SpeciesCheck root lines test both.
- (b) Checked: `MangroveRoots.root` turns a growing root into muddy mangrove roots where it reaches mud, at growth as at worldgen.
- (d) Added 2026-12-01 at the user's request, going past vanilla: roots grow into the ground.
  - Config `mangrove.growThrough` (default: dirt, grass, mycelium, clay, sand, grass path, farmland, rooted dirt, moss block, pale moss block; `modid:block` or `ore:name`) and `mangrove.groundDepth` (default 2).
  - Where vanilla's step is refused but the block is listed ground, the arm takes the step. `MangroveRoots.simulate` counts the run of ground blocks, and `root()` turns each one into muddy mangrove roots, as with mud. The step choices (`next()`) stay vanilla's.
  - Never grown through: blocks with a tile entity, unbreakable blocks, and Dynamic Trees' own blocks.
  - Mud is not counted against the depth (vanilla's rule). Felling leaves the muddy roots, and the dirt drops nothing.
  - The path now differs from vanilla's where a mangrove stands on ground, so later swamp decoration draws differ there.
  - Checked with SpeciesCheck `groundroots`, 2 runs on G:\VBPTest\dtfungi-t3 and 1 on the full shots modpack, all passed:
    - generated on grass over dirt: muddy roots 1 and 2 deep, none at 3;
    - on grass over stone: only in the grass, all stone kept;
    - an empty list gives none;
    - seed-grown, pulse by pulse: the same.
  - Shot (shaders, the ground in front cleared): `Releases/DynamicTrees-Backport-screenshots/mangrove/mangrove-ground-roots.png`.
- (c) Checked: growth places a root with the water that was there (`holdsWater`), and felling leaves water where a wet root stood (`fellRoots`).

### T2. Water planting: `BlockRootyWater` vs `WetSapling`
- DT 1.12 ships `BlockRootyWater`, a rooty block for trees on water. Check whether it can replace or simplify `WetSapling` and `SeededPropagules`, which let a propagule planted under water grow.
- Keep whichever is closer to vanilla: in vanilla, a propagule grows on mud, dirt or clay under water, never floating on the surface.
- If nothing changes, write down why.

**Done (2026-12-01): no change.** Dynamic Trees 1.12's `BlockRootyWater` makes a water block the tree's root, so the tree stands floating in the water. Vanilla's propagule roots on the mud, dirt or clay under it. `WetSapling` (a sapling holding the water on the floor) matches vanilla and stays.

### T3. Cherry leaves light requirement
- Modern DT's cherry leaves need light level 14 to grow.
- Check what ours use, and whether light changes how fast or how fully a cherry canopy grows compared with vanilla's cherry, which ignores light once placed.
- Pick the setting that gives a vanilla-looking canopy in shaded groves.

**Done (2026-12-01): cherry leaves need light 0.** Ours were Dynamic Trees' default 13, and modern DT's is 14. Measured with SpeciesCheck's `shade cherry minecraft:grass <runs> <light>...`: seed-grown, 600 pulses, in the open vs under a stone roof 16 up and 7 out (rig `G:\VBPTest\dtfungi-t3`):
- **light 13:** open 347 leaves on average (6 trees, 45% fill); shaded 14 (0-47).
- **light 0:** open 329 leaves (46% fill); shaded 323.
- 11 and 14 were also tried (2 trees each). Shaded, they kept 16-21% and 0-4%.

A vanilla canopy ignores light once placed. At 0 a shaded cherry grows its crown as one in the open does, and the open one does not change. Other trees keep 13 (not measured).

### T4. Podzol under old azaleas (optional, not vanilla)
**Built (user, 2026-12-04: "yes to podzol under old azaleas").** It matches modern DT's azalea, whose `rot_soil` feature leaves podzol where the trunk's base rots away. In 1.12 that's `BackportSpecies.rot`: when an azalea's base branch rots, the rooty soil under it becomes podzol. The switch is `DTBConfig.azalea.podzol`, on by default since the user asked for it; vanilla never makes podzol here. SpeciesCheck `azaleapodzol` covers on and off.

- Modern DT turns the soil around old azaleas into podzol (its soil rot feature). Vanilla azaleas don't do this.
- If wanted, it would be a DTB config option, off by default, per the family's vanilla-first rule. The user decides.

### T5. Hanging roots under azaleas
- The comparison couldn't confirm who places hanging roots under azalea trees.
- Check: Caves & Cliffs' `LushCaveGenerator` (line 298 grows the tree and places the rooted dirt column), DTB's rooted dirt at any age (`BackportSpecies.java:853, 1300`), and a bone-mealed azalea on the surface.
- Vanilla's `rooted_dirt` tree feature places hanging roots under the rooted dirt column in worldgen and from bone meal. Make DTB match in both cases. If C&C already does it at worldgen, only bone meal may need it.

**Done (2026-12-01):**
- **Worldgen: already there.** Caves & Cliffs' `LushCaveGenerator.rootedTree` grows the dynamic azalea through Core, then `placeRoots` lays the rooted dirt column and the hanging roots in the cave below.
- **Bone meal: vanilla places no hanging roots.** `AZALEA_TREE` has `forceDirt` rooted dirt under the trunk and no root placer. Hanging roots come only from worldgen's `RootSystemFeature`.
- **DTB:** only a generated azalea had rooted dirt under its rooty soil. `BackportSpecies.plant` now gives a seed- or sapling-grown one the same.

### Order for T1-T5
One small DTB session at medium effort, branch off `main`, in the order T5, T1, T2, T3, T4. T4 waits on the user's call. Changes ship in DTB's next patch, or in 1.2.0 with the fungi if that's sooner.

## F8. Forest feedback (2026-12-04)
From the user's play-test of F7 (screens 291, 292): "use the circle rule for placing the trees that dynamic trees does, our warped and crimson seem to be missing a ton of trees. fungus blocks favor growing on one side of the tree leaving bare branches. The 3x3 tree doesnt taper well. trees should probably spawn in a farther growth stage than they are... hanging vines are floating in some places."

Found:
- Nether Update Backport's spots (8 a floor a chunk, at random) often land beside another fungus's stem or rib. DTB then refused the trunk, so no tree grew there. Spots near the populated area's edge were shrunk to younger stages to fit.
- The one-sided hats were a bug in `FungusKit`. Dynamic Trees' `SimpleVoxmap.setVoxel(x, y, z)` counts from the map's center once one is set, and the kit set the center before filling the hat's leaf cluster. Every hat was laid 2 blocks east and 2 south of its ribs, with its upper rows cut off. The west and north ribs stood bare.
- The thick trunk was thickened only to 2 logs short of the first bend, then jumped to Dynamic Trees' thin pole.

Built:
1. **Circles** (`FungusForests`): crimson and warped forests are placed on Dynamic Trees' own circles (its circle provider and chunk bounds, as its overworld trees). Each circle gets a fungus on every nylium floor of its column, as vanilla's multilayer placement covers every floor. `worldgen/default.json` gives the two biomes only a density (0.95, multipass) and no species, so Dynamic Trees itself places nothing there.
   - With DTB installed, NU's generated spots grow nothing. NU's `HugeFungus.grow` asks Backport Core's `DynamicTrees.grow` first. `BackportSpecies.generateFungus` answers yes without growing for any call not made by `FungusForests` with a random other than the world's. NU is not changed; bone meal is unchanged.
   - No fungus where a bastion piece (Core's `ScatteredStructure`, `BASTION_REMNANT`) or a fortress lies within 4 out and 16 up.
   - Same seed and area, measured against NU's static placement (`-Ddtb.staticFungi=true`), per chunk of open nylium floor: crimson 4.1 static vs 3.6-4.1 on circles; warped 2.4 static vs 5.2-6.7 on circles.
2. **Even hats**: the cluster is filled first and centered after. The ribs (wood up to radius 3, `FungusKit.THIN`) water the hat, not only radius-1 tips.
3. **Thick trunk** (`fungusStem`): read from the world, it tapers evenly from radius 24 at the base to a whole block at the lowest rib, about 4 a block. The thick fungus is at least 8 tall, so it has 5 blocks to taper over. Dynamic Trees grows the 3x3 shell only into open blocks, so on a slope or against a neighbor's hat the trunk steps in early. Vanilla's 3x3 stem also only fills open blocks.
4. **Growth stage**: generated fungi are grown 4 in 5, the rest 60-85% grown. A thick one is always grown. The stem under the hat is a whole block at the base, tapering 2 to the hat, never under radius 4 (wood that thin would water wart down the stem).
5. **Vines, the pale oak rules**: weeping vines hang and twisting vines stand, under the tidy's hanging-moss rule. A strand with nothing holding it goes, all of it. Strands where a fungus grows give way whole before it grows.

FungusCheck (`fungi 12`, `forest 2`): 57 pass, 0 fail. New lines:
- generated: wart on all four sides, no bare rib, a whole-block base, at least 5 thick under the hat;
- forest (5x5 chunks of each forest): no static fungi, density against vanilla's, stems close to a block, even hats, no bare ribs, no floating vines, thick trunks tapering.

13 of the 19 thick trunks surveyed stepped in early where the shell had no room.

Not checked: how it looks in game.

## Order and who does what
- **F0 first, alone:** its answers decide F1-F3.
- **Then F1-F3** in one DTB session.
- **Then F4** in NUB, briefed from F1's species names.
- **F5 and F6 last.**
- Medium effort per session. Branches off DTB `main` and NUB `release-1128`, not pushed.
