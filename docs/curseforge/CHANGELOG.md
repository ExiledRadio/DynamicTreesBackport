# 1.1.0

*   **See-through mangrove roots**: growing prop roots have gaps between their strands, as vanilla's mangrove roots do. The trunk stays solid behind them where they join it.
*   **Mangrove surface roots**: where a prop root reaches the ground, a Dynamic Trees root runs along it, away from the tree: as thick as the prop root, a pixel thinner every block, forking now and then, up to 7 blocks from a whole prop root. It grows with the prop root. In water the roots keep the water (with Fluidlogged API); without it they grow only on dry ground. They stay when the tree is felled, as the dark oak's do; roots on prop roots that are still growing go with them.
*   **Mangrove surface roots look like the prop roots**: the same see-through strands, as thick as the prop root they leave and joined to its foot. Growing roots and surface roots cut off from the tree when a root is broken go, as Dynamic Trees' branches do.

*   **Trees grow like Dynamic Trees' own** inside their vanilla outlines: many small twigs off the limbs, limbs that taper so only the trunk base grows thick, and leaves around the twig ends, leaving the middle of the canopy open.
*   **Poplars grow like Dynamic Trees' oaks**: a short trunk with limbs that curve out and up, forking, and round crowns.
*   Fixed: a planted poplar seed or placed sapling could show one color, then change to another.
*   **Saplings follow Dynamic Trees' replaceVanillaSapling option**, as vanilla's do: with it off (Dynamic Trees' default) a backport's sapling grows its static tree, and the seeds grow the dynamic ones; with it on, saplings become dynamic saplings when placed.
*   **Mangroves in water**: a mangrove seed planted under water grows a propagule there, and mangrove trunks keep the water they grow through (with Fluidlogged API).
*   **The creaking heart in dynamic pale oaks** (with Tricky Trials Backport 1.1.0): a pale garden's heart tree is a dynamic pale oak with the heart in its trunk. It wakes at night, spawns its creaking and draws the creaking's trail back to the tree. Felling the tree drops the heart with the wood, and its creaking crumbles.
*   **Pale gardens grown by Dynamic Trees**, spaced as its dark oak forests, with about as many creaking hearts per area as vanilla's. Generated trees grow through leaves, pale moss, hanging moss and other plants, and a tree with no room for its trunk is left out, so no tree ends as a cut-off stump.
*   **Mangrove roots grow like limbs**: a block further and a little thicker every growth, instead of whole stretches at once. Where a root steps aside and down a ledge, a block over the lower one keeps it joined.
*   **Mangrove roots grow through plants** as vanilla's do: seagrass (keeping its water), grass, flowers, ferns, glow lichen, hanging roots and the like. They stop at kelp, as vanilla's do.
*   Fixed: a growing mangrove could start new roots in other places after a relog.
*   Fixed: Dynamic Trees' cactus looked wrong with Backport Core's modern textures. It now shows the 1.14 cactus, and 1.12's when the modern textures are off.
*   Fixed: the dappled forest's poplars had no shelf mushrooms or leaf litter. They get 26.3's: shelf mushrooms on the trunk's bottom two logs of about two trees in five, leaf litter around their feet (with Tricky Trials Backport).
*   **Slimmer poplars**: the trunk tapers from the ground up instead of standing a whole log to its limbs.
*   Fixed: orange heart texture on the flat ledge where a thinner branch sits on a creaking heart. The ledge shows the pale oak's grey bark, as the rest of the trunk's ledges do.
*   Fixed: dark patches on pale oak surface roots with smooth lighting, where a root rises beside the trunk. A block next to a pale oak root no longer darkens it either.
*   **Mangroves**: the trunk tapers from the whole log over the roots to the top, instead of a whole log then a thin pole, and branches stop at the crown instead of climbing far above it to a lone clump of leaves.
*   Faster world generation: leaf litter under Dynamic Trees' trees checks the biome before walking each column, and tree decorations never generate a neighboring chunk.
*   Fixed: static azalea trees on sand, terracotta and snow, such as a pale garden's shore over a lush cave. The dynamic azalea grows on every ground vanilla's does.
*   Fixed: dynamic azaleas lost the leaves along their branches as they grew, ending as a bare bent trunk under a block of leaves. They now grow as the other trees do: a thin, tapering trunk that bends at the top into forked limbs, with leaves round every twig.
*   Fixed: an azalea grown from a sapling had almost no flowers. Once grown it flowers one leaf in four, as a generated one does.
*   Fixed: a mangrove seed planted under water showed as a grey sapling. It has the mangrove leaves color.
*   Fixed: static mangroves on clay. Dynamic Trees now takes clay as mangrove soil, as the propagule does.
*   Fixed: pale gardens had pale oak leaves floating off their trees, and hanging moss with nothing above it. A generated pale oak drops the leaves its branches cannot reach, and a cleared hanging moss goes as a whole strand.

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
