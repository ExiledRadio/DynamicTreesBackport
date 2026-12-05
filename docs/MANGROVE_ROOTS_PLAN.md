# Mangrove root tweaks (R1-R5, 2026-12-04)

From the user's play-test of DTB 57a7d2a in the Prism Backport Showcase. Each point quotes the user.

## R1. Runs that run into other roots
"these mangrove roots grew into each other, but if it had grow on any other side it would of been fine."
- Now: `MangroveRoots.layout` plans a tree's surface runs against its own runs and prop roots only. Another tree's roots (surface roots, prop roots, muddy roots) are seen only at laying (`clear`), where the run just stops, often already touching.
- Do: the plan treats other trees' roots already in the world as taken, like its own planned runs. A run then steers (the other side, straight on, the turn early) before it meets them. If its first step is blocked on every side, it has no run.

## R2. Muddy mangrove roots under the surface roots
"the one block drop this root does still looks kind of comical, too thin of a connection. i would like muddy mangrove roots to grow under all the visual only roots on mangrove."
- Do: each laid surface root turns the ground block under it into muddy mangrove roots. Only ground a prop root may already grow through is turned: mud plus `mangrove.growThrough` (dirt, grass, clay, sand, moss and so on). Stone and anything else stays.
- The muddy roots stay when the tree is felled or the surface root goes, as prop roots' muddy roots do now.

## R3. Small mangroves' trunk jumps from thin to whole
"We still have bad trunk sizes on the small mangrove and I think its because we force mangrove logs to become full size for the root connections."
- Now: `BackportSpecies.wholeTrunk` makes a grown mangrove's trunk a whole log up to 2 above the roots, then 1 thinner a block, but never thicker than the column above can taper from and never touching the top two logs. On a short tree those limits stop the taper, so whole logs sit straight under Dynamic Trees' thin pole.
- **Choice for the user:**
  - (a) **Taper the whole base up (recommended).** Whole logs where the roots join, then a radius step thinner each block up, until it meets Dynamic Trees' own thickness. The logs above are thickened to fit, so there is no jump: a short mangrove gets a thick, tapering lower trunk. This is closer to vanilla's whole-log trunk.
  - (b) **No forced whole trunk.** The trunk keeps Dynamic Trees' own taper, and the roots by it are never thicker than it (R5). This is more DT and less vanilla: a small mangrove's base can be thinner than a block, with thin roots round it.

## R4. Runs that end where they could climb a block
"Im seeing places where the root could of grow up a block and looked more natural instead of ending abruptly like this."
- Now: a run climbs a block only if the block over it and the block over the step are air. Under water they are water, so a run stops at any step up there.
- Do: water counts as open for the climb, as it already does for a level step. (With Fluidlogged API the root keeps the water; without it, as now, runs lie only on dry ground.)

## R5. Roots thin by the trunk, whole a block out
"We have roots small when attached to the tree but the next blocks are full size mangrove roots so it looks bad."
- Now: while a tree grows, the root beside the trunk is capped at the trunk log's radius, but the blocks past it thicken on their own schedule and turn whole first.
- Do: along an arm a root is never thicker than the one nearer the trunk, as a Dynamic Trees branch tapers. Roots turn whole from the trunk out, only once the block before them is whole. Generated grown trees keep vanilla's whole roots.

## Also
- The creaking pale oak sapling model (`models/block/saplings/creakingpaleoak.json`, missing since 1.0.1) is the pale oak's.

## Checks
SpeciesCheck mangrove lines:
- no surface root beside another tree's root;
- muddy roots under surface roots;
- trunk radius never more than 1-2 thinner per block going up;
- roots never thicker outward;
- runs climbing under water.
Then a shot in the shots client.

## Built (2026-12-04)
R3: the user chose (a). `wholeTrunk` now caps each log below the two kept top logs at the lower kept log's radius plus 2 per block, instead of the old 1 + 2 per log above. Whole logs stay where the roots join on any trunk tall enough, 1 thinner per block above. A very short trunk gets a slightly thinner base (6 4 2 2) instead of whole logs straight under a 2.

The rest as planned:
- R1 also fixes `evictNear`: it kept a run whose thickest piece lay beside both its own tree's prop root and the evicting tree's.
- R4 needed `MangroveSurfaceRoot` to join steps under water, since Dynamic Trees only joins a step under or beside air.

SpeciesCheck on `G:\VBPTest\dtfungi-t3` (trunktaper, rootruns, rootcurve, swamp, ledgeroots, groundroots): all pass but one. New lines:
- `trunktaper`: no drop over 2 a block up the trunk, generated and seed grown, dry and in water.
- `rootruns`: muddy roots under every surface root.
- `rootcurve`: arms never thicker outward, read from the real arm lists.

The one fail: in the `swamp 1 9` patch (trunks 9 apart, 1 water), one surface root touches another tree's whole prop root at a corner. 11 apart passes, and before this change the same seed passed by chance. It looks like two neighboring trees' arms planning through the same block, each taking it as its own (vanilla's root placer runs per tree), so it is left as a follow-up.

Not checked: how it looks in game.
