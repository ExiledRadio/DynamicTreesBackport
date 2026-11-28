"""See-through variants of the growing mangrove root's textures, and front-view previews of each.

The growing root (dtbackport:mangroveroot) is an outer box of 2-pixel strands (mangrove_root_strands) over an inner box
1 pixel smaller (mangrove_root_core). Vanilla's mangrove roots block is a 55%-covered side texture over a cross plane of
the same texture, so you see through both. Each variant breaks the outer strands and turns the core into a darker,
offset lattice, so the background shows where both have a gap.

usage: python -I mangrove_root_textures.py <worktree> [install <variant>]
  writes <worktree>/mangrove_root_seethrough_<n>_preview.png for every variant and mangrove_root_seethrough_compare.png;
  with "install <n>" also writes that variant's strands and core into the mod's textures, and the surface roots' bark.
All PNGs are RGBA with real alpha (no keyed transparency).
"""
import os
import random
import sys

from PIL import Image, ImageDraw

# The 1.0.2 strands texture, as palette indices (-1 = clear). The middle strand (x 7-8) is straight and unbroken: a
# radius 1 root shows only it.
PALETTE = [(60, 47, 35), (68, 53, 34), (78, 63, 39), (90, 72, 44)]
BASE = """
.31.31.21.31.31.
.31.30.20.30.31.
.21.31.21.31.31.
.31.31.20..3121.
.21.31.30..3020.
.21.21.31..2130.
31..31.31..3131.
30..30.30..3131.
31..31.21.30..31
31..30.31.20..21
30..20.31.21..31
30..31.21.31..21
21.21..30.20..31
21.21..31.30.31.
.21.21.20.31.31.
.30.31.21.20.21.
"""
CORE_PALETTE = [(33, 25, 19), (41, 32, 23), (48, 38, 27), (56, 44, 31)]

# name, outer gaps per strand, outer thinning share, core gaps per strand, core thinning share
VARIANTS = [
    (1, "slight", 0, 0.00, 1, 0.10),
    (2, "medium", 2, 0.10, 2, 0.25),
    (3, "open", 3, 0.25, 4, 0.60),
]


def base():
    rows = [r for r in BASE.strip().splitlines()]
    return [[-1 if c == '.' else int(c) for c in row] for row in rows]


def lanes(grid):
    """The strands, row by row: each 2-pixel pair of a row belongs to the lane (0-5, three pixels apart) it runs in, as
    the strands wobble a pixel aside now and then. {lane: {y: [x, x + 1]}}"""
    out = {}
    for y in range(16):
        x = 0
        while x < 16:
            if grid[y][x] < 0:
                x += 1
                continue
            end = x
            while end < 16 and grid[y][end] >= 0:
                end += 1
            for px in range(x, end, 2):
                pair = [p for p in (px, px + 1) if p < end]
                lane = int(round((sum(pair) / len(pair) - 1.5) / 3.0))
                out.setdefault(lane, {}).setdefault(y, []).extend(pair)
            x = end
    return out


def broken(grid, gaps, thin, seed, keep_middle):
    """Each strand gets `gaps` 2-row breaks along it, staggered from its neighbors' so no gap runs across the root,
    and loses its lighter pixel in `thin` of its rows."""
    rnd = random.Random(seed)
    g = [row[:] for row in grid]
    for lane, rows in sorted(lanes(grid).items()):
        if keep_middle and lane == 2:
            continue
        if gaps:
            start = (lane * 5 + rnd.randrange(3)) % 16
            for k in range(gaps):
                y0 = (start + k * 16 // gaps) % 16
                for y in (y0, (y0 + 1) % 16):
                    for x in rows.get(y, []):
                        g[y][x] = -1
        for y, xs in rows.items():
            live = [x for x in xs if g[y][x] >= 0]
            if len(live) >= 2 and rnd.random() < thin:
                # the lighter, outer pixel of the pair goes
                g[y][min(live)] = -1
    return g


def shifted(grid, dx, dy):
    return [[grid[(y - dy) % 16][(x - dx) % 16] for x in range(16)] for y in range(16)]


def image(grid, palette):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            if grid[y][x] >= 0:
                im.putpixel((x, y), palette[grid[y][x]] + (255,))
    return im


def coverage(grid):
    return sum(1 for row in grid for v in row if v >= 0) / 256.0


def variant(n):
    _, name, og, ot, cg, ct = [v for v in VARIANTS if v[0] == n][0]
    outer = broken(base(), og, ot, 1000 + n, True)
    core = broken(shifted(base(), 1, 5), cg, ct, 2000 + n, False)
    return name, outer, core


def surface_bark():
    """The surface roots' bark (dtbackport:mangrovesurfaceroot, drawn solid by Dynamic Trees' root model): the whole
    strands over the core's darkest brown, opaque."""
    im = Image.new("RGBA", (16, 16), CORE_PALETTE[0] + (255,))
    im.alpha_composite(image(base(), PALETTE))
    return im


def current():
    return "1.0.2", base(), [[0] * 16 for _ in range(16)]


# --- preview: a front view of a root arching down into the ground at three thicknesses ------------------------------

P = 4           # screen pixels per texel
BLOCK = 16 * P
SKY = (148, 172, 160)
GROUND = (68, 56, 52)


def put(canvas, tex, tx, ty, sx, sy, shade):
    px = tex.getpixel((tx % 16, ty % 16))
    if px[3] == 0:
        return False
    c = tuple(int(v * shade) for v in px[:3])
    canvas.rectangle([sx, sy, sx + P - 1, sy + P - 1], fill=c)
    return True


def draw_root(canvas, outer, core, ox, oy, r, down=3, along=3):
    """An L: `down` blocks of root standing on the ground, then `along` blocks of arm to the right from the top one.
    (ox, oy) is the screen position of the top-left of the corner block. Front faces only, as an orthographic front
    view shows them: the outer box, the core 1 pixel inside it, the sky where both are clear."""
    outer_r = outer.rotate(90, expand=True)
    core_r = core.rotate(90, expand=True)
    lo, hi = 8 - r, 8 + r
    # texel grid in the L's own coordinates: X from 0 (corner block's west edge), Y from 0 (corner block's top)
    for Y in range(16 * down):
        for X in range(16 * (along + 1)):
            bx, by = X % 16, Y % 16
            vertical = X < 16 and lo <= bx < hi and Y >= lo
            horizontal = not vertical and Y < 16 and lo <= by < hi and X >= hi
            if not (vertical or horizontal):
                continue
            sx, sy = ox + X * P, oy + Y * P
            ot, ct = (outer, core) if vertical else (outer_r, core_r)
            if put(canvas, ot, bx, by, sx, sy, 0.8):
                continue
            # the core: 1 pixel in from the outer box's edges, across the root
            inner = (lo + 1 <= bx < hi - 1) if vertical else (lo + 1 <= by < hi - 1)
            if r > 1 and inner:
                put(canvas, ct, bx, by, sx, sy, 0.8)


def draw_vanilla(canvas, side, ox, oy, down=3):
    for Y in range(16 * down):
        for X in range(16):
            sx, sy = ox + X * P, oy + Y * P
            # its cross plane through the middle has the same texture at the same place: front on, its gaps line up
            put(canvas, side, X, Y, sx, sy, 0.8)


def preview(title, outer, core, vanilla_side):
    radii = (2, 4, 7)
    w = 40 + len(radii) * (4 * BLOCK + 40) + BLOCK + 40
    h = 40 + 3 * BLOCK + 60
    im = Image.new("RGB", (w, h), SKY)
    d = ImageDraw.Draw(im)
    ground_y = 40 + 3 * BLOCK
    d.rectangle([0, ground_y, w, h], fill=GROUND)
    oi, ci = image(outer, PALETTE), image(core, CORE_PALETTE)
    x = 40
    for r in radii:
        draw_root(d, oi, ci, x, 40, r)
        d.text((x, ground_y + 10), "radius %d" % r, fill=(230, 230, 230))
        x += 4 * BLOCK + 40
    draw_vanilla(d, vanilla_side, x, 40)
    d.text((x, ground_y + 10), "vanilla block", fill=(230, 230, 230))
    d.text((12, 10), title, fill=(20, 20, 20))
    return im


def main():
    root = sys.argv[1]
    side = Image.open(os.path.join(root, "..", "WildUpdateBackport", "src", "main", "resources", "assets",
                                   "wildupdatebackport", "textures", "block", "mangrove_roots_side.png")).convert("RGBA")
    rows = []
    name, o, c = current()
    rows.append(preview("now (1.0.2): strands %d%%, solid core" % round(100 * coverage(o)), o, c, side))
    for n, *_ in VARIANTS:
        name, o, c = variant(n)
        through = (1 - coverage(o)) * (1 - coverage(c))
        title = "variant %d (%s): strands %d%%, core %d%%, ~%d%% see-through front on (vanilla block 45%%)" % (
            n, name, round(100 * coverage(o)), round(100 * coverage(c)), round(100 * through))
        im = preview(title, o, c, side)
        im.save(os.path.join(root, "mangrove_root_seethrough_%d_preview.png" % n))
        rows.append(im)
        print(title)
    w = max(r.width for r in rows)
    comp = Image.new("RGB", (w, sum(r.height for r in rows)), SKY)
    y = 0
    for r in rows:
        comp.paste(r, (0, y))
        y += r.height
    comp.save(os.path.join(root, "mangrove_root_seethrough_compare.png"))
    if len(sys.argv) > 3 and sys.argv[2] == "install":
        name, o, c = variant(int(sys.argv[3]))
        tex = os.path.join(root, "src", "main", "resources", "assets", "dtbackport", "textures", "blocks")
        image(o, PALETTE).save(os.path.join(tex, "mangrove_root_strands.png"))
        image(c, CORE_PALETTE).save(os.path.join(tex, "mangrove_root_core.png"))
        surface_bark().save(os.path.join(tex, "mangrove_surface_root.png"))
        print("installed variant", sys.argv[3], name)


if __name__ == "__main__":
    main()
