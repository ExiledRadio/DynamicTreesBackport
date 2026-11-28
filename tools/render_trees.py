"""Renders dtb-trees.txt (SpeciesCheck's block dump) as isometric pictures, one PNG per tree.

usage: python -I render_trees.py <dtb-trees.txt> <out dir> [colors: species=RRGGBB,...]
"""
import os
import sys

from PIL import Image, ImageDraw

COLORS = {
    'B': (122, 84, 58), 'L': (90, 160, 70), 'R': (96, 70, 50), 'M': (70, 55, 45),
    'S': (110, 80, 50), 'W': (60, 110, 200), 'C': (90, 120, 50), 'U': (150, 100, 60),
}
LEAF = {'cherry': (240, 170, 200), 'paleoak': (200, 205, 195), 'azalea': (100, 150, 60),
        'redpoplar': (200, 70, 50), 'orangepoplar': (230, 140, 40), 'yellowpoplar': (230, 200, 60),
        'mangrove': (80, 150, 60), 'tallmangrove': (80, 150, 60)}
WOOD = {'cherry': (70, 40, 45), 'paleoak': (190, 180, 170), 'mangrove': (110, 50, 40), 'tallmangrove': (110, 50, 40),
        'azalea': (110, 85, 55), 'redpoplar': (150, 150, 140), 'orangepoplar': (150, 150, 140), 'yellowpoplar': (150, 150, 140)}
S = 10  # half-width of a block face in pixels


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def render(label, blocks, out):
    species = label.split()[0]
    colors = dict(COLORS)
    colors['L'] = LEAF.get(species, colors['L'])
    colors['B'] = WOOD.get(species, colors['B'])
    occupied = set((x, y, z) for c, x, y, z in blocks if c != 'W')
    w, h = 60 * S, 60 * S
    img = Image.new('RGB', (w, h), (235, 240, 245))
    d = ImageDraw.Draw(img)
    ox, oy = w // 2, int(h * 0.80)
    # painter's order: far to near, bottom to top
    for c, x, y, z in sorted(blocks, key=lambda b: (b[1] + b[3], b[2], -b[1])):
        if c == 'W' and (x, y + 1, z) in occupied:
            pass
        sx = ox + (x - z) * S
        sy = oy + (x + z) * S // 2 - y * S
        col = colors.get(c, (128, 128, 128))
        top = [(sx, sy - S), (sx + S, sy - S // 2), (sx, sy), (sx - S, sy - S // 2)]
        left = [(sx - S, sy - S // 2), (sx, sy), (sx, sy + S), (sx - S, sy + S // 2)]
        right = [(sx, sy), (sx + S, sy - S // 2), (sx + S, sy + S // 2), (sx, sy + S)]
        if (x, y + 1, z) not in occupied:
            d.polygon(top, fill=shade(col, 1.15))
        if (x, y, z + 1) not in occupied:
            d.polygon(left, fill=shade(col, 0.85))
        if (x + 1, y, z) not in occupied:
            d.polygon(right, fill=shade(col, 0.70))
    d.text((8, 8), label, fill=(20, 20, 20))
    # side view beside it: looking along z (x across, y up), wood drawn over leaves so the trunk shows
    side = Image.new('RGB', (w, h), (235, 240, 245))
    sd = ImageDraw.Draw(side)
    order = {'W': 0, 'S': 1, 'M': 2, 'C': 2, 'L': 3, 'R': 4, 'B': 5}
    for c, x, y, z in sorted(blocks, key=lambda b: (order.get(b[0], 0), -b[3])):
        col = colors.get(c, (128, 128, 128))
        if c == 'L':
            col = shade(col, 0.75 + 0.02 * max(-12, min(12, z)))
        px, py = w // 2 + x * 2 * S, oy - y * 2 * S
        sd.rectangle([px - S, py - S, px + S - 1, py + S - 1], fill=col)
    sd.text((8, 8), label + ' (side)', fill=(20, 20, 20))
    both = Image.new('RGB', (w * 2, h), (235, 240, 245))
    both.paste(img, (0, 0))
    both.paste(side, (w, 0))
    both.save(out)


def main():
    src, outdir = sys.argv[1], sys.argv[2]
    os.makedirs(outdir, exist_ok=True)
    trees = []
    for line in open(src, encoding='utf-8'):
        line = line.rstrip('\n')
        if line.startswith('TREE '):
            trees.append((line[5:], []))
        elif line and trees:
            c, x, y, z = line.split()
            trees[-1][1].append((c, int(x), int(y), int(z)))
    seen = {}
    for label, blocks in trees:
        name = label.split(';')[0].split(' pulses')[0].strip().replace(' ', '_')
        seen[name] = seen.get(name, 0) + 1
        render(label, blocks, os.path.join(outdir, '%s_%d.png' % (name, seen[name])))
    print(len(trees), 'trees')


if __name__ == '__main__':
    main()
