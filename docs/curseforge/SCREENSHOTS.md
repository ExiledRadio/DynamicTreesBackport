# Dynamic Trees - Backport: screenshots

`DESCRIPTION.md` has no images yet. Once a shot is on the project's Images tab, put its URL in the table and add it to
`DESCRIPTION.md` where the table says.

The scenes were built in the 2026-12 revamp (R4 and R5 in `Releases/screenshot-scenes/REVAMP_PLAN.md`) on the
`G:\VBPTest\showcase-ccdtb` rig, in `CavesAndCliffsShowcase`, a copy of the Backport Showcase instance's
`Caves and Cliffs Showcase` world (seed 650), with Dynamic Trees 0.9.29, Dynamic Trees - Backport 1.1.1 and the five
backports that have trees. The coordinates are the instance's world, but the scenes exist only in the rig's copy.

The finals are in `Releases/screenshot-scenes/ccdtb-review/finals/`, named as below. They were shot with
Complementary Reimagined r5.7.1 (default settings) under OptiFine HD U G5, from a client with the instance's mods
joined to the rig. The timelapse GIF was taken with atmospheric fog distance 300 and fog multiplier 0.50.

| File | Where it sits | Scene | Brightness | Taken | URL |
| --- | --- | --- | --- | --- | --- |
| `dtb-grove.jpg` | featured, and under the title | Grove | 119 | yes | |
| `dtb-cherry.jpg` | The trees, after Cherry | Cherry | 94 | yes | |
| `dtb-mangrove.jpg` | The trees, after Mangrove | Mangrove | 122 | yes | |
| `dtb-azalea.jpg` | The trees, after Azalea | Azalea | 88 | yes | |
| `dtb-pale-oak.jpg` | The trees, after Pale oak | Pale oak | 106 | yes | |
| `dtb-poplars.jpg` | The trees, after Poplar | Poplars | 109 | yes | |
| `dtb-gif-sapling-timelapse.gif` | How it works | Timelapse | | yes | |

All URLs are prefixed with `https://media.forgecdn.net/attachments/`. The GIF is full frames with one palette and no
transparency, 520 px wide, 3.6 MB.

## Building the scenes

Each scene is a command list in `G:\VBPTest\showcase-ccdtb\scenes\<scene>.txt`, written by the script of the same name
in `G:\VBPTest\showcase-ccdtb\tools\scenes\`. Copy the `.txt` into another server's scenes folder and run
`/sch file <scene>` (ShowcaseHelper). Never build over plain RCON.

*   `dtb0_grove`: every tree on a semicircle of radius 18 around `-28, -262`. From the camera, left to right: yellow,
    orange and red poplar, cherry, pale oak, azalea, mangrove and tall mangrove, each on its own ground cover (leaf
    litter, pink petals, pale moss, a mud pocket with water for the mangroves).
*   `dtb_species.py <cherry|mangrove|paleoak|poplar|azalea>`: a stand of three or four trees of one kind with its
    ground cover (writes `dtb_<kind>.txt`).
*   `dtb_clear.py`: removes the vanilla trees around a stand.

Trees are planted with `/dt settree x y z dtbackport:<species>` (y is the soil block), then grown with rounds of
`/dt soillife x y z 15` and `/dt growpulse x y z`. Species: `cherry`, `mangrove`, `tallmangrove`, `azalea`, `paleoak`,
`redpoplar`, `orangepoplar`, `yellowpoplar`.

## Stills

| Scene | Teleport | Time | Notes |
| --- | --- | --- | --- |
| Grove | `/tp @p -27.5 92 -245.5 180 5` | 4000 | Morning sun from the right. |
| Cherry | `/tp @p 476.9 65.0 -85.0 -165.0 -13.6` | 4000 | Three cherries over pink petals. |
| Mangrove | `/tp @p 388.1 65.0 -181.0 165.0 -13.6` | 4000 | A tall mangrove and two mangroves in mud and water. |
| Azalea | `/tp @p -286.6 94.0 -326.7 170.0 -7.2` | 4000 | Three azaleas on moss. |
| Pale oak | `/tp @p -1.9 89.0 -324.7 -170.0 -13.6` | 11500 | Three pale oaks on pale moss, late afternoon. |
| Poplars | `/tp @p -101.6 97.0 -468.4 -160.0 -16.3` | 4000 | Red, orange and two yellow poplars over leaf litter. |

## Sapling timelapse GIF

Camera `-59.5 91.0 -290.0`, yaw 180, pitch -6, time 4000. Clear the spot with `/dt killtree -60 88 -300`, kill the
dropped items, then place `setblock -60 89 -300 dynamictrees:sapling 0 replace {species:"dtbackport:cherry"}`.
Force-load the chunks (`/sch load -90 -330 -30 -270`; a spectator camera does not make chunks random-tick), set
`randomTickSpeed 300` and take a frame every 12 ticks for 70 frames. The GIF keeps every second frame. Set the tick
speed back to 0 afterwards.
