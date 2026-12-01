# 1.2.0

Needs Tricky Trials Backport 1.2.1 or newer when it is installed.

*   **Huge crimson and warped fungi** (with Nether Update Backport 1.2.2): dynamic fungi in the crimson and warped forests, and from a fungus with bone meal. Each is vanilla's fungus block for block: a stem of whole blocks on rooty nylium, a hat of wart blocks with shroomlights, weeping vines under crimson hats. Forests keep the same fungi in the same places. Felled, the hat and its shroomlights fall with the stem and drop as blocks; the vines break. A hat cut off from its stem stays, as vanilla's do. Thick (3x3) fungi stay static.
*   **Azaleas grown from a seed or sapling** put rooted dirt under them, as a bone-mealed vanilla azalea does.
*   **Cherry leaves need no light**, as vanilla's: a cherry in a taller tree's shade grows its whole crown.
*   **Cut-off mangrove roots stay**, as vanilla's do: breaking a root no longer takes the roots beyond it.
*   **Mangrove roots grow into the ground**: where a prop root reaches dirt, grass, clay, sand, rooted dirt or moss, it grows on into it as muddy mangrove roots, up to 2 blocks deep. Vanilla's roots only go into mud. Never into stone. The list and depth are in `config/dtbackport.cfg` (`mangrove.growThrough`, block names or `ore:` names; `mangrove.groundDepth`).
*   **Felling a creaking heart drops what vanilla's does**: the heart itself with Silk Touch, otherwise 1-3 resin clumps (more with Fortune), and 20-24 experience from a heart the tree grew. Before, it always dropped the heart and gave no experience.
*   **The heart glows**: with Tricky Trials Backport 1.2.1's Glowing Creaking Hearts on, the awake heart in a pale oak's trunk slowly brightens and dims and gives off light, as Tricky Trials' own does.

Needs Backport Core 1.4.9 or newer.

# 1.1.1

*   **Pale oak roots grow through plants**: pale moss carpets, pale hanging moss, flowers, bushes and tall grass no longer cut a generated pale oak's surface roots short. The roots take their place, as a vanilla tree grows through them; a tall plant's top goes with its bottom.

# 1.1.0

The full release. Every backport tree now grows the way Dynamic Trees' own do, and mangroves, pale gardens and azaleas got a lot of new work.

*   **Trees grow like Dynamic Trees' own** inside their vanilla outlines: twigs off the limbs, branches that taper so only the trunk's base grows thick, and leaves around the twig ends.
*   **Young and old trees**: generated forests mix young, growing trees with mature ones, as Dynamic Trees' own do.
*   **Mangroves**: a tapering trunk and prop roots that grow out like limbs, see-through as vanilla's are. They grow through seagrass and other plants, and stop at kelp as vanilla's do.
*   **Mangrove surface roots**: where a prop root reaches the ground, a Dynamic Trees root runs along it, tapering and forking, up to 7 blocks. They stay when the tree is felled, and roots cut off from the tree go.
*   **Mangroves in water**: plant a mangrove seed under water. Trunks and roots keep the water they grow through (with Fluidlogged API). Mangroves also grow on clay.
*   **Creaking hearts in dynamic pale oaks** (with Tricky Trials Backport 1.1.0): the heart sits in the trunk, wakes at night and spawns its creaking. Felling the tree drops the heart.
*   **Pale gardens grown by Dynamic Trees**, with about as many creaking hearts per area as vanilla's.
*   **Azaleas**: a thin trunk that bends into forked limbs with leaves on every twig, one leaf in four flowering. They grow on every ground vanilla's do, sand, terracotta and snow included.
*   **Poplars**: slim, tapering trunks with limbs that curve out and up into round crowns, and 26.3's shelf mushrooms and leaf litter in dappled forests.
*   **Saplings follow Dynamic Trees' replaceVanillaSapling option**, as vanilla's saplings do.
*   **Faster world generation** under Dynamic Trees' trees.
*   Visual fixes for roots, creaking hearts, cactus, leaves and hanging moss.

# 1.0.1

*   **Seeds for every tree**, drawn like Dynamic Trees' acorns: the cherry seed, mangrove seed, azalea seed, pale oak acorn and poplar seed. Leaves drop them, and a dirt bucket trades them for the backport's sapling and back.
*   **A placed sapling becomes a dynamic sapling at once**, as Dynamic Trees does for vanilla saplings: the cherry sapling, mangrove propagule, azalea bushes, pale oak sapling and poplar sapling. A mangrove propagule placed under water stays the propagule and grows as before.
*   A pale oak grows from one sapling or acorn, as Dynamic Trees' dark oak does.
*   Fixed: felled trees dropped no logs.
*   Fixed: where a Dynamic Trees oak's leaves touched a backport tree, they spread over its canopy.

# 1.0.0

First release.

*   **Dynamic Trees for the backports' trees**, in their vanilla shapes: cherry (Trails & Tales Backport), mangrove and tall mangrove (Wild Update Backport), azalea (Caves & Cliffs Backport), pale oak (Tricky Trials Backport) and red, orange and yellow poplar (Game Drops Backport).
*   Each backport's saplings grow into them, and its biomes generate them in place of its static trees.
*   **Growing mangrove roots**: prop roots reach down from the trunk into the water and mud as the tree grows up, thin at first and thickening with the tree, like its branches, until a grown tree has whole mangrove roots (with moss carpets), as vanilla's. They are mangrove roots (they hold water, and break into mangrove roots), and stay when the tree is felled, as vanilla's do.
*   Azaleas grow over rooted dirt, and mud, moss, rooted dirt and pale moss count as soil.
*   Pale oak trunks thicken as they grow, to nearly two blocks across, as vanilla's 2x2 trunk. They grow through grass, moss carpets and hanging moss, as vanilla trees do.
*   **Whole logs, as vanilla's**: a tree's limbs thicken as it grows, to whole logs when grown, never thin twigs beside a thick trunk. Its leaves live while wood is within six leaves of them, as vanilla's, so the canopy needs no extra twigs; and felling a tree takes all of its leaves.
*   **Bee nests** (with Buzzy Bees Backport): dynamic cherries in cherry groves (1 in 20) and dynamic mangroves (1 in 100) get nests, as their static trees do.
*   **Vanilla canopies**: every tree grows its vanilla foliage placer's exact leaves, filling in as each branch grows: cherry's hanging layers, mangrove's and azalea's loose spread (one azalea leaf in four flowering), pale oak's flat dark oak rows, poplar's rhombus dome.
*   **The static trees' decorations**: mangroves get leaf vines and hanging propagules, pale oaks pale moss and hanging moss (with Tricky Trials Backport), poplars grown from saplings shelf mushrooms (with Game Drops Backport).
*   **Leaf litter under Dynamic Trees' forest and dark forest trees** (with Tricky Trials Backport), which never got any.
*   **Bee nests on Dynamic Trees' oaks and birches grown from saplings near flowers** (1 in 20, with Buzzy Bees Backport).

Needs Dynamic Trees 0.9.27 or newer and Backport Core 1.4.9 or newer. Install it next to the backports whose trees you want dynamic.
