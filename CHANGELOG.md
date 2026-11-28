# 1.0.3 (unreleased)

*   Growing mangrove roots (dtbackport:mangroveroot) are see-through: strands broken in staggered gaps over a darker,
    offset core lattice instead of a solid core (tools/mangrove_root_textures.py; variant 2 of 3). Cutout layer, not
    cutout mipped; core faces turn with the grain.
*   dtbackport:mangrovesurfaceroot, the mangrove family's BlockSurfaceRoot (holds water with Fluidlogged API): laid
    from each prop root's landing block outward, 2-4 blocks, radius 6 tapering to 2 through FeatureGenRoots-style
    scaler (trunk radius 3 -> none, 8 -> full). A prop root beside one counts as a radius-8 connection, so it stays
    while the prop root does. Without Fluidlogged API never in water. No ambient occlusion (RootModels).

# 1.0.2 (unreleased)

*   Dynamic Trees' leaf kits (deciduous; dark oak for the pale oak) replace the vanilla foliage placers: leaves grow
    around thin branches, so canopies are hollow. Plans get three passes of twigs off the limbs inside the canopy
    outline; limbs keep Dynamic Trees' tapering (whole-log limbs are gone; the pale oak's trunk base still widens).
*   Poplar is an oak-like plan (trunk 4-6, leader, 3-4 spreading limbs that fork, round crowns).
*   A seed's variant (tall mangrove, poplar color) is drawn from the spot, so client and server agree; placed
    saplings convert on both sides, so the client never shows the backport's sapling first.
*   Dynamic Trees' cactus uses its own textures, the 1.14 cactus squeezed into the middle columns DT cuts from;
    a client pack serves 1.12's cactus under those names when Core's modern textures are off.

# 1.0.1

*   Seeds for every tree (cherry, mangrove, azalea, poplar, pale oak acorn), Dynamic Trees' dirt bucket trades.
*   A placed backport sapling becomes Dynamic Trees' sapling of its tree at once (not under water); one pale oak
    sapling grows the thick tree.
*   Fixed: felled trees dropped no logs (the log item was read before the backports registered it).
*   Fixed: Dynamic Trees leaves of another family lived off ours and spread over the canopy.

# 1.0.0

*   First release: dynamic cherry (Trails & Tales), mangrove and tall mangrove (Wild Update), azalea (Caves & Cliffs),
    pale oak (Tricky Trials) and red, orange and yellow poplar (Game Drops) trees, in their vanilla trees' shapes.
*   The backports' saplings grow into them; generated trees replace the backports' static ones where they decorate.
*   Mangrove prop roots (waterlogged in water, muddy where they reach mud, moss carpet on half), flowering azalea
    leaves and rooted dirt, the leaves' own particles and tints.
*   Mud, muddy mangrove roots, moss, rooted dirt and pale moss are soil to every Dynamic Trees tree, as they are dirt
    in vanilla; clay to the mangrove.
