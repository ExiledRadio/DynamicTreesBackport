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

### T2. Water planting: `BlockRootyWater` vs `WetSapling`
- DT 1.12 ships `BlockRootyWater`, a rooty block for trees on water. Check whether it can replace or simplify `WetSapling` and `SeededPropagules`, which let a propagule planted under water grow.
- Keep whichever is closer to vanilla: in vanilla, a propagule grows on mud, dirt or clay under water, never floating on the surface.
- If nothing changes, write down why.

### T3. Cherry leaves light requirement
- Modern DT's cherry leaves need light level 14 to grow.
- Check what ours use, and whether light changes how fast or how fully a cherry canopy grows compared with vanilla's cherry, which ignores light once placed.
- Pick the setting that gives a vanilla-looking canopy in shaded groves.

### T4. Podzol under old azaleas (optional, not vanilla)
- Modern DT turns the soil around old azaleas into podzol (its soil rot feature). Vanilla azaleas don't do this.
- If wanted, it would be a DTB config option, off by default, per the family's vanilla-first rule. The user decides.

### T5. Hanging roots under azaleas
- The comparison couldn't confirm who places hanging roots under azalea trees.
- Check: Caves & Cliffs' `LushCaveGenerator` (line 298 grows the tree and places the rooted dirt column), DTB's rooted dirt at any age (`BackportSpecies.java:853, 1300`), and a bone-mealed azalea on the surface.
- Vanilla's `rooted_dirt` tree feature places hanging roots under the rooted dirt column in worldgen and from bone meal. Make DTB match in both cases. If C&C already does it at worldgen, only bone meal may need it.

### Order for T1-T5
One small DTB session at medium effort, branch off `main`, in the order T5, T1, T2, T3, T4. T4 waits on the user's call. Changes ship in DTB's next patch, or in 1.2.0 with the fungi if that's sooner.

## Order and who does what
- **F0 first, alone:** its answers decide F1-F3.
- **Then F1-F3** in one DTB session.
- **Then F4** in NUB, briefed from F1's species names.
- **F5 and F6 last.**
- Medium effort per session. Branches off DTB `main` and NUB `release-1128`, not pushed.
