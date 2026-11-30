"""Draws Dynamic Trees - Backport icon candidates in the backport family's frame.

Reuses FRAME from Village & Pillage's make_icons.py (the family icon script) and renders each candidate
to a 512x512 PNG with Microsoft Edge in headless mode, like family_icons.py does. Run with Windows Python:
    python -I tools\\icon\\dtb_icons.py [outdir]
"""
import math
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
FAMILY = r'E:\MincraftModding\Workspaces\release\RLCraftVillagerTrading\docs\curseforge\icon-options\make_icons.py'
EDGE = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
OUT_DIR = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, 'out')

source = open(FAMILY, encoding='utf-8').read()
exec(source[:source.index('# A 1.14-style bell')])  # FRAME


def limb(pts, w0, w1, fill, light=None):
    """A branch along a polyline, tapering from width w0 to w1, with round joints and an optional
    lit stripe down its left side (the family's flat highlight)."""
    n = len(pts) - 1
    lens = [math.dist(pts[i], pts[i + 1]) for i in range(n)]
    total = sum(lens)
    acc, widths = 0, [w0]
    for l in lens:
        acc += l
        widths.append(w0 + (w1 - w0) * acc / total)
    left, right = [], []
    for i, p in enumerate(pts):
        a = pts[max(i - 1, 0)]
        b = pts[min(i + 1, n)]
        dx, dy = b[0] - a[0], b[1] - a[1]
        d = math.hypot(dx, dy) or 1
        nx, ny = -dy / d, dx / d
        h = widths[i] / 2
        left.append((p[0] + nx * h, p[1] + ny * h))
        right.append((p[0] - nx * h, p[1] - ny * h))
    poly = ' '.join('%.1f,%.1f' % q for q in left + right[::-1])
    out = '<polygon points="%s" fill="%s" stroke="%s" stroke-width="1" stroke-linejoin="round"/>' % (poly, fill, fill)
    out += '<circle cx="%.1f" cy="%.1f" r="%.1f" fill="%s"/>' % (pts[-1][0], pts[-1][1], w1 / 2, fill)
    if light:
        # A lit band along the side facing the light (from the left), inside the branch: one side for the
        # whole limb, tapering with it, so it never jumps sides at a joint.
        ddx, ddy = pts[-1][0] - pts[0][0], pts[-1][1] - pts[0][1]
        sign = 1 if -ddy * -1 + ddx * -0.3 > 0 else -1
        inner, outer = [], []
        for i, p in enumerate(pts):
            a = pts[max(i - 1, 0)]
            b = pts[min(i + 1, n)]
            dx, dy = b[0] - a[0], b[1] - a[1]
            d = math.hypot(dx, dy) or 1
            nx, ny = sign * -dy / d, sign * dx / d
            w = widths[i]
            inner.append((p[0] + nx * w * 0.12, p[1] + ny * w * 0.12))
            outer.append((p[0] + nx * w * 0.36, p[1] + ny * w * 0.36))
        out += '<polygon points="%s" fill="%s" stroke="%s" stroke-width="1" stroke-linejoin="round"/>' % (
            ' '.join('%.1f,%.1f' % q for q in inner + outer[::-1]), light, light)
    return out


def clump(cx, cy, r, dark, mid, light):
    """A leaf or blossom clump: a dark underside, a mid body, a lit top, all overlapping circles."""
    out = ''
    for dx, dy, k in [(-0.55, 0.25, 0.7), (0.55, 0.25, 0.7), (0, 0.35, 0.75)]:
        out += '<circle cx="%.1f" cy="%.1f" r="%.1f" fill="%s"/>' % (cx + dx * r, cy + dy * r, r * k, dark)
    for dx, dy, k in [(-0.45, 0.0, 0.68), (0.45, 0.0, 0.68), (0, -0.2, 0.8)]:
        out += '<circle cx="%.1f" cy="%.1f" r="%.1f" fill="%s"/>' % (cx + dx * r, cy + dy * r, r * k, mid)
    out += '<circle cx="%.1f" cy="%.1f" r="%.1f" fill="%s"/>' % (cx - 0.22 * r, cy - 0.38 * r, r * 0.42, light)
    return out


def petal(x, y, rot, color):
    return '<ellipse cx="%g" cy="%g" rx="7" ry="4" transform="rotate(%g %g %g)" fill="%s"/>' % (x, y, rot, x, y, color)


BARK_CHERRY, BARK_CHERRY_LIGHT = '#5b3424', '#7d4a33'

# A: cherry. A short trunk with a small root flare (no ground), forking into tapering branches that
# each end in a blossom clump, so the branch structure Dynamic Trees grows stays visible.
def cherry():
    b, l = BARK_CHERRY, BARK_CHERRY_LIGHT
    out = limb([(200, 312), (178, 324), (166, 328)], 12, 4, b)
    out += limb([(200, 312), (222, 324), (236, 327)], 12, 4, b)
    out += limb([(200, 316), (200, 284), (198, 250)], 34, 24, b, l)
    out += limb([(198, 252), (186, 216), (160, 188), (126, 170)], 21, 7, b, l)
    out += limb([(198, 252), (212, 218), (240, 192), (276, 176)], 19, 7, b, l)
    out += limb([(199, 240), (204, 196), (198, 150)], 14, 6, b, l)
    out += limb([(162, 190), (154, 152)], 9, 5, b)
    out += limb([(238, 194), (250, 156)], 9, 5, b)
    pink = ('#c25a8a', '#ff9ec6', '#ffd1e4')
    for cx, cy, r in [(124, 162, 30), (278, 168, 30), (152, 138, 28), (252, 142, 28), (198, 124, 36)]:
        out += clump(cx, cy, r, *pink)
    out += petal(118, 236, -30, '#ff9ec6') + petal(292, 236, 25, '#ff9ec6') + petal(262, 290, -15, '#ffb8d6')
    out += petal(138, 292, 40, '#ffb8d6')
    return out


# B: pale oak. Pale gray bark, gray-green leaf clumps, thin pale moss hanging from them.
def pale_oak():
    b, l = '#8f8a86', '#c9c3bd'
    out = limb([(200, 312), (176, 324), (164, 328)], 13, 4, b)
    out += limb([(200, 312), (224, 324), (238, 327)], 13, 4, b)
    out += limb([(200, 316), (200, 284), (198, 248)], 40, 28, b, l)
    out += limb([(198, 250), (184, 214), (156, 190), (122, 176)], 24, 8, b, l)
    out += limb([(198, 250), (214, 214), (244, 190), (280, 178)], 22, 8, b, l)
    out += limb([(199, 236), (202, 192), (198, 148)], 16, 7, b, l)
    out += limb([(160, 192), (150, 156)], 10, 5, b)
    out += limb([(240, 192), (252, 158)], 10, 5, b)
    leaf = ('#3f4a40', '#77847a', '#a8b3a8')
    for cx, cy, r in [(122, 166, 30), (280, 170, 30), (150, 142, 28), (254, 146, 28), (198, 124, 36)]:
        out += clump(cx, cy, r, *leaf)
    moss = '#d4d8cc'
    for x, y0, y1 in [(106, 182, 222), (130, 186, 206), (176, 150, 178), (226, 154, 186), (270, 186, 228), (294, 182, 204)]:
        out += ('<path d="M%d %d Q%d %d %d %d" stroke="%s" stroke-width="3.5" fill="none" stroke-linecap="round"/>'
                % (x, y0, x + 4, (y0 + y1) / 2, x - 1, y1, moss))
    return out


# C: cherry in Dynamic Trees' blocky style: square-section limbs that step down in thickness segment by
# segment, as DT trees are built from branches of radius 8, 6, 4, 3, 2 and 1, under blossom clumps.
def blocky_cherry():
    b, l, d = '#5b3424', '#7d4a33', '#40241a'
    out = ''

    def seg(x, y, w, h, shade=True):
        s = '<rect x="%g" y="%g" width="%g" height="%g" fill="%s"/>' % (x, y, w, h, b)
        if shade:
            s += '<rect x="%g" y="%g" width="%g" height="%g" fill="%s"/>' % (x, y, max(w * 0.3, 3), h, l)
            s += '<rect x="%g" y="%g" width="%g" height="%g" fill="%s"/>' % (x + w - max(w * 0.22, 2), y, max(w * 0.22, 2), h, d)
        return s

    # Trunk: DT radius 8 at the base stepping to 6, with a stepped root flare in place of ground.
    out += seg(158, 304, 24, 10, False) + seg(218, 304, 24, 10, False)
    out += seg(176, 296, 48, 14)
    out += seg(184, 240, 32, 58)
    out += seg(188, 206, 24, 36)
    # Left arm, stepping out and up, thinner each step.
    out += seg(160, 210, 30, 18)
    out += seg(144, 182, 20, 32)
    out += seg(122, 172, 26, 14)
    out += seg(156, 160, 12, 24)
    # Right arm.
    out += seg(210, 200, 34, 16)
    out += seg(236, 174, 18, 30)
    out += seg(252, 168, 28, 12)
    out += seg(240, 150, 10, 26)
    # Top leader.
    out += seg(193, 160, 14, 48)
    out += seg(196, 132, 8, 30)
    pink = ('#c25a8a', '#ff9ec6', '#ffd1e4')
    for cx, cy, r in [(124, 162, 30), (280, 160, 30), (160, 142, 26), (246, 138, 26), (200, 120, 36)]:
        out += clump(cx, cy, r, *pink)
    out += petal(118, 236, -30, '#ff9ec6') + petal(292, 236, 25, '#ff9ec6') + petal(262, 290, -15, '#ffb8d6')
    out += petal(138, 282, 40, '#ffb8d6')
    return out


def leafbox(cx, cy, r, dark, mid, light):
    """A leaf block clump in the family's boxy style (like the bee): rounded squares, dark underside,
    mid body, lit corner."""
    out = '<rect x="%.1f" y="%.1f" width="%.1f" height="%.1f" rx="%.1f" fill="%s"/>' % (cx - r, cy - r + r * 0.22, 2 * r, 2 * r, r * 0.3, dark)
    out += '<rect x="%.1f" y="%.1f" width="%.1f" height="%.1f" rx="%.1f" fill="%s"/>' % (cx - r, cy - r, 2 * r, 1.8 * r, r * 0.3, mid)
    out += '<rect x="%.1f" y="%.1f" width="%.1f" height="%.1f" rx="%.1f" fill="%s"/>' % (cx - r * 0.72, cy - r * 0.74, r * 0.62, r * 0.42, r * 0.14, light)
    return out


CHERRY_LEAF = ('#c25a8a', '#ff9ec6', '#ffd6e8')
AZALEA_LEAF = ('#3f6b2a', '#6aa443', '#9fd07a')
PALE_LEAF = ('#4a544b', '#7f8c81', '#b3bdb3')
MANGROVE_LEAF = ('#2f5f24', '#4f8f36', '#86c264')
POPLAR_LEAF = ('#5f7a22', '#9cbf3a', '#d2e77a')


# D: one Dynamic Trees tree carrying every backport's foliage: a smooth tapering trunk whose branches
# end in cherry, azalea, pale oak, mangrove and poplar leaf blocks. The add-on in one picture.
def mixed_tree():
    b, l = '#6b4a33', '#8f6748'
    out = limb([(200, 314), (178, 326), (166, 329)], 12, 4, b)
    out += limb([(200, 314), (222, 326), (236, 328)], 12, 4, b)
    out += limb([(200, 318), (200, 286), (198, 252)], 34, 24, b, l)
    out += limb([(198, 254), (184, 222), (156, 198), (122, 186)], 20, 7, b, l)
    out += limb([(198, 254), (214, 222), (244, 198), (280, 188)], 19, 7, b, l)
    out += limb([(199, 242), (204, 196), (200, 140)], 14, 6, b, l)
    out += limb([(162, 202), (150, 158)], 10, 5, b)
    out += limb([(240, 202), (252, 160)], 10, 5, b)
    out += leafbox(120, 180, 28, *MANGROVE_LEAF)
    out += leafbox(280, 182, 28, *PALE_LEAF)
    out += leafbox(148, 144, 27, *AZALEA_LEAF)
    out += leafbox(254, 146, 27, *POPLAR_LEAF)
    out += leafbox(200, 118, 33, *CHERRY_LEAF)
    # Azalea's pink flowers on its block.
    out += ''.join('<rect x="%d" y="%d" width="7" height="7" rx="1.5" fill="#e07ad0"/>' % q
                   for q in [(136, 140), (158, 130), (150, 156), (166, 150)])
    return out


# E: a Dynamic Trees cherry seed sprouting: the seed, roots trailing below it into the dark, and a young
# tapering stem with two blossom leaf blocks. Growth is what Dynamic Trees adds.
def seed_sprout():
    b, l = '#5b3424', '#7d4a33'
    out = ''
    for pts, w in [([(196, 268), (184, 292), (186, 318)], 7), ([(204, 270), (220, 294), (230, 312)], 6),
                   ([(200, 272), (202, 300), (196, 328)], 5)]:
        out += limb(pts, w, 2, '#c9b08a')
    out += limb([(200, 236), (204, 196), (196, 156), (200, 116)], 14, 6, b, l)
    out += limb([(201, 204), (174, 182), (150, 176)], 8, 4, b)
    out += limb([(199, 172), (224, 150), (250, 146)], 7, 4, b)
    out += leafbox(140, 170, 26, *CHERRY_LEAF)
    out += leafbox(258, 138, 24, *CHERRY_LEAF)
    out += leafbox(200, 100, 28, *CHERRY_LEAF)
    # The seed: a rounded teardrop, DT seed brown, with a lit side.
    out += '<path d="M200 220 C226 228 236 250 228 266 C220 282 180 282 172 266 C164 250 174 228 200 220 Z" fill="#8a5a33"/>'
    out += '<path d="M200 220 C226 228 236 250 228 266 C222 278 206 281 196 280 C214 268 218 244 200 220 Z" fill="#6b4226"/>'
    out += '<path d="M184 240 C178 250 178 258 182 266" stroke="#c08a5a" stroke-width="5" fill="none" stroke-linecap="round"/>'
    out += petal(110, 240, -30, '#ff9ec6') + petal(290, 226, 25, '#ff9ec6') + petal(266, 292, -15, '#ffb8d6')
    return out


# F: a cherry with a full boxy canopy, like the bee and frog: a smooth tapering trunk and branches
# under leaf blocks, more leaves than D, every block the same cherry pink.
def boxy_cherry():
    b, l = BARK_CHERRY, BARK_CHERRY_LIGHT
    out = limb([(200, 314), (178, 326), (166, 329)], 12, 4, b)
    out += limb([(200, 314), (222, 326), (236, 328)], 12, 4, b)
    out += limb([(200, 318), (200, 286), (198, 250)], 34, 24, b, l)
    out += limb([(198, 252), (184, 222), (156, 200), (124, 190)], 20, 7, b, l)
    out += limb([(198, 252), (214, 222), (244, 200), (278, 192)], 19, 7, b, l)
    out += limb([(199, 240), (204, 196), (200, 150)], 14, 6, b, l)
    for cx, cy, r in [(118, 178, 26), (282, 180, 26), (160, 150, 30), (240, 150, 30), (200, 116, 34)]:
        out += leafbox(cx, cy, r, *CHERRY_LEAF)
    out += petal(112, 244, -30, '#ff9ec6') + petal(290, 240, 25, '#ff9ec6') + petal(262, 292, -15, '#ffb8d6')
    out += petal(138, 290, 40, '#ffb8d6')
    return out


CANDIDATES = [
    ('a-cherry', '#ff8fc0', cherry()),
    ('b-pale-oak', '#c9d6c4', pale_oak()),
    ('c-cherry-blocky', '#ff8fc0', blocky_cherry()),
    ('d-mixed-tree', '#9fd07a', mixed_tree()),
    ('e-seed-sprout', '#ff8fc0', seed_sprout()),
    ('f-boxy-cherry', '#ff8fc0', boxy_cherry()),
]

if __name__ == '__main__':
    os.makedirs(OUT_DIR, exist_ok=True)
    profile = os.path.join(os.environ.get('TEMP', OUT_DIR), 'vbp-edge-profile')
    only = set(sys.argv[2:])
    for slug, halo, emblem in CANDIDATES:
        if only and slug not in only:
            continue
        svg = os.path.join(OUT_DIR, slug + '.svg')
        with open(svg, 'w', encoding='utf-8', newline='\n') as f:
            f.write(FRAME.replace('{halo}', halo).replace('{emblem}', emblem))
        subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--user-data-dir=' + profile,
                        '--default-background-color=00000000', '--force-device-scale-factor=1.28',
                        '--window-size=400,400', '--screenshot=' + os.path.join(OUT_DIR, slug + '.png'),
                        'file:///' + svg.replace('\\', '/')], check=True, capture_output=True)
        print('drew', slug)
