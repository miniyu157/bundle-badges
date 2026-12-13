"""Bundle Badges showcase image for Modrinth."""
import argparse
import math
from pathlib import Path
from zipfile import BadZipFile, ZipFile

import numpy as np
from assets import MinecraftAssets, loom_asset_index, loom_cache, minecraft_targets
from mc import (
    Canvas,
    Font,
    draw_decorations,
    draw_item,
    potion_color,
    tooltip_frame,
)
from PIL import Image, ImageFilter

REPO_ROOT = Path(__file__).resolve().parents[2]
ICON = REPO_ROOT / 'src/main/resources/assets/bundle_badges/icon.png'
OUTPUT_DIR = REPO_ROOT / 'build/showcase'
SCALE = 6
WIDTH, HEIGHT = 448, 252

TRANSLATIONS = {
    'en': {
        'title': 'Bundle Badges',
        'subtitle': 'Identify bundles and shulker boxes at a glance with retrievable item badges.',
        'chest': 'Chest',
        'bundle': 'Bundle',
        'badge': 'Badge: ',
        'bow': 'Bow',
        'arrow': 'Arrow of the Turtle Master',
        'effects': ['Slowness IV (0:05)', 'Resistance III (0:05)'],
        'hints': [
            (['L-Alt', '+', 'Right Click'], 'Edit Badge'),
            (['R'], 'Sort'),
            (['G'], 'Gather'),
            (['Shift', '+', 'G'], 'Deposit'),
        ],
    },
    'zh': {
        'title': 'Bundle Badges',
        'subtitle': '使用可取回的物品角标，一眼辨识收纳袋与潜影盒。',
        'chest': '箱子',
        'bundle': '收纳袋',
        'badge': '角标: ',
        'bow': '弓',
        'arrow': '神龟之箭',
        'effects': ['缓慢 IV（0:05）', '抗性提升 III（0:05）'],
        'hints': [
            (['左 Alt', '+', '右键'], '编辑角标'),
            (['R'], '整理收纳袋'),
            (['G'], '收拢至收纳袋'),
            (['Shift', '+', 'G'], '放回容器'),
        ],
    },
}

SLOWNESS, RESISTANCE = 9154528, 9520880
TURTLE = {'id': 'tipped_arrow', 'color': potion_color([(SLOWNESS, 3), (RESISTANCE, 2)])}


WEIGHT_TINTS = {'heavy': (255, 170, 0, 128), 'whole': (255, 85, 85, 128)}


def arrow(effect):
    return {'id': 'tipped_arrow', 'color': potion_color([effect])}


# ---------------------------------------------------------------- background

def panorama(assets, width, height, yaw_deg, pitch_deg, hfov_deg):
    faces = [
        np.asarray(assets.texture(f'gui/title/background/panorama_{i}').convert('RGB'), dtype=np.float32)
        for i in range(5)
    ]
    size = faces[0].shape[0]
    tx = math.tan(math.radians(hfov_deg) / 2)
    ty = tx * height / width
    xs = (np.arange(width) + 0.5) / width * 2 - 1
    ys = (np.arange(height) + 0.5) / height * 2 - 1
    X, Y = np.meshgrid(xs * tx, -ys * ty)
    d = np.stack([X, Y, np.ones_like(X)], -1)
    d /= np.linalg.norm(d, axis=-1, keepdims=True)
    p = math.radians(pitch_deg)
    y_, z_ = d[..., 1] * math.cos(p) + d[..., 2] * math.sin(p), -d[..., 1] * math.sin(p) + d[..., 2] * math.cos(p)
    x_ = d[..., 0]
    yaw = math.radians(yaw_deg)
    dx = x_ * math.cos(yaw) + z_ * math.sin(yaw)
    dz = -x_ * math.sin(yaw) + z_ * math.cos(yaw)
    dy = y_
    out = np.zeros((height, width, 3), np.float32)
    theta = np.degrees(np.arctan2(dx, dz))
    idx = np.round(theta / 90).astype(int) % 4
    for i in range(4):
        a = math.radians(90 * i)
        n = np.array([math.sin(a), math.cos(a)])
        r = np.array([math.cos(a), -math.sin(a)])
        t = dx * n[0] + dz * n[1]
        m = (idx == i) & (np.abs(dy) < t)
        u = 0.5 + 0.5 * (dx * r[0] + dz * r[1]) / t
        v = 0.5 - 0.5 * dy / t
        ui = np.clip((u * size).astype(int), 0, size - 1)
        vi = np.clip((v * size).astype(int), 0, size - 1)
        out[m] = faces[i][vi[m], ui[m]]
    # top face for anything looking up steeply (sky)
    m = dy >= np.maximum(np.abs(dx), np.abs(dz))
    if m.any():
        u = 0.5 + 0.5 * dx / dy
        v = 0.5 + 0.5 * dz / dy
        ui = np.clip((u * size).astype(int), 0, size - 1)
        vi = np.clip((v * size).astype(int), 0, size - 1)
        out[m] = faces[4][vi[m], ui[m]]
    return Image.fromarray(out.astype(np.uint8))


def background(cv):
    w, h = cv.img.size
    small = panorama(cv.assets, w // 2, h // 2, YAW, PITCH, 100).resize((w, h), Image.BILINEAR)
    img = small.filter(ImageFilter.GaussianBlur(w / 160))
    a = np.asarray(img).astype(np.float32) / 255
    yy, xx = np.mgrid[0:h, 0:w]
    nx, ny = (xx / w - 0.5) * 2, (yy / h - 0.5) * 2
    vignette = 1 - 0.35 * np.clip((nx ** 2 * 0.6 + ny ** 2) ** 1.2, 0, 1)
    a = a * 0.62 * vignette[..., None]
    cv.img = Image.fromarray((a * 255).astype(np.uint8)).convert('RGBA')


YAW, PITCH = 135, 8


# ---------------------------------------------------------------- scene pieces

def draw_chest(cv, x, y, name, slots, hovered):
    g = cv.assets.texture('gui/container/generic_54')
    cv.blit(g.crop((0, 0, 176, 71)), x, y)
    cv.blit(g.crop((0, 215, 176, 222)), x, y + 71)
    cv.text(name, x + 8, y + 6, 0x404040, shadow=False)
    for (col, row), item in slots.items():
        sx, sy = x + 8 + col * 18, y + 18 + row * 18
        if (col, row) == hovered:
            cv.sprite('gui/sprites/container/slot_highlight_back', sx - 4, sy - 4, 24, 24, border=4)
        draw_item(cv, item, sx, sy)
        draw_decorations(cv, item, sx, sy)
        if (col, row) == hovered:
            cv.sprite('gui/sprites/container/slot_highlight_front', sx - 4, sy - 4, 24, 24, border=4)


def draw_bundle_tooltip(cv, mx, my, name, contents, selected, weight, extra_lines):
    f = cv.font
    grid_rows = math.ceil(min(12, len(contents)) / 4)
    grid_h = grid_rows * 24 + 13 + 8
    widths = [f.width(name), 96] + [f.width(t) for t, _ in extra_lines]
    w = max(widths)
    h = 10 + grid_h + 10 * len(extra_lines)
    x, y = mx + 12, my - 12
    tooltip_frame(cv, x, y, w, h)
    cv.text(name, x, y)
    iy = y + 12
    # item grid: filled from the bottom right, newest item at the top left
    x0 = x + (w - 96) // 2 + 96
    y0 = iy + grid_rows * 24
    n = 1
    for row in range(1, grid_rows + 1):
        for col in range(1, 5):
            if n > len(contents):
                break
            sx, sy = x0 - col * 24, y0 - row * 24
            i = len(contents) - n
            item = contents[i]
            sel = i == selected
            cv.sprite('gui/sprites/container/bundle/' + ('slot_highlight_back' if sel else 'slot_background'),
                      sx, sy, 24, 24, border=4)
            # weight hint: tints the slot background around the item, without its corners
            tint_color = WEIGHT_TINTS.get(item.get('weight'))
            if tint_color:
                cv.fill(sx + 4, sy + 3, 16, 18, tint_color)
                cv.fill(sx + 3, sy + 4, 1, 16, tint_color)
                cv.fill(sx + 20, sy + 4, 1, 16, tint_color)
            draw_item(cv, item, sx + 4, sy + 4)
            draw_decorations(cv, item, sx + 4, sy + 4)
            if sel:
                cv.sprite('gui/sprites/container/bundle/slot_highlight_front', sx, sy, 24, 24, border=4)
            n += 1
    # fullness bar
    bx, by = x + (w - 96) // 2, iy + grid_rows * 24 + 4
    fill = max(0, min(94, int(weight * 94)))
    cv.sprite('gui/sprites/container/bundle/bundle_progressbar_' + ('full' if weight >= 1 else 'fill'),
              bx + 1, by, fill, 13, border=2)
    cv.sprite('gui/sprites/container/bundle/bundle_progressbar_border', bx, by, 96, 13, border=2)
    ty = iy + grid_h + 2
    for text, color in extra_lines:
        cv.text(text, x, ty - 2, color)
        ty += 10
    return x, y, w


def draw_details_tooltip(cv, cx, bottom, lines):
    """Selected-item details above the bundle preview (name + effect lines, no title gap)."""
    f = cv.font
    w = max(f.width(t) for t, _ in lines)
    h = 10 * len(lines) - 2
    x, y = cx - w // 2, bottom - h
    tooltip_frame(cv, x, y, w, h)
    for i, (text, color) in enumerate(lines):
        cv.text(text, x, y + i * 10, color)


def keycap(cv, label, x, y):
    f = cv.font
    w = math.ceil(f.width(label)) + 7
    h = 14
    cv.sprite('gui/sprites/widget/button', x, y, w, h, border=3)
    cv.text(label, x + (w - f.width(label) + 1) / 2, y + 3, 0xFFFFFF)
    return w


def cursor(cv, x, y):
    art = [
        'B...........',
        'BB..........',
        'BWB.........',
        'BWWB........',
        'BWWWB.......',
        'BWWWWB......',
        'BWWWWWB.....',
        'BWWWWWWB....',
        'BWWWWWWWB...',
        'BWWWWWWWWB..',
        'BWWWWWWWWWB.',
        'BWWWWWWBBBBB',
        'BWWWBWWB....',
        'BWWBBWWB....',
        'BWB..BWWB...',
        'BB...BWWB...',
        'B.....BWWB..',
        '......BWWB..',
        '.......BB...',
    ]
    img = Image.new('RGBA', (12, 19))
    for j, row in enumerate(art):
        for i, c in enumerate(row):
            if c == 'B':
                img.putpixel((i, j), (0, 0, 0, 255))
            elif c == 'W':
                img.putpixel((i, j), (255, 255, 255, 255))
    shadow = Image.new('RGBA', img.size, (0, 0, 0, 0))
    shadow.putalpha(img.getchannel('A').point(lambda v: v * 90 // 255))
    unit = 0.5
    cv.blit(shadow, x + 0.5, y + 1, unit)
    cv.blit(img, x, y, unit)


# ---------------------------------------------------------------- compose

def draw_heading(cv, text):
    with Image.open(ICON) as source:
        icon = source.convert('RGBA').resize((16, 16), Image.NEAREST)
    f = cv.font
    title_w = f.width(text['title'], bold=True) * 2.5
    tx = (cv.w - (title_w + 30)) / 2
    cv.blit(icon, tx, 13, 1.5)
    cv.text(text['title'], tx + 30, 15, 0xFFFFFF, bold=True, size=2.5)
    cv.text(text['subtitle'], (cv.w - f.width(text['subtitle'])) / 2, 46, 0xD0D0D0)


def draw_key_hints(cv, hints):
    f = cv.font
    parts = [keys + [('desc', desc)] for keys, desc in hints]

    def hint_row(draw, x, y):
        for i, part in enumerate(parts):
            if i:
                # The last two hints share the same binding.
                x += 10 if i == len(parts) - 1 else 18
            for k in part:
                if isinstance(k, tuple):
                    x += 5
                    if draw:
                        cv.text(k[1], x, y + 3, 0xE0E0E0)
                    x += f.width(k[1])
                elif k == '+':
                    if draw:
                        cv.text('+', x + 2, y + 3, 0xFFFFFF)
                    x += f.width('+') + 4
                else:
                    w = math.ceil(f.width(k)) + 7
                    if draw:
                        keycap(cv, k, x, y)
                    x += w + 2
        return x

    row_w = hint_row(False, 0, 0)
    hint_row(True, (cv.w - row_w) / 2, 226)


def render(assets, font, text):
    cv = Canvas(WIDTH, HEIGHT, SCALE, assets, font)
    background(cv)
    draw_heading(cv, text)
    f = cv.font

    plain = lambda badge, bar: {'id': 'bundle', 'badge': {'id': badge}, 'bar': bar}
    shulker = lambda color, badge: {'id': color, 'badge': {'id': badge}}
    slots = {
        (0, 0): plain('diamond', 0.25), (1, 0): plain('redstone', 1.0), (2, 0): plain('lapis_lazuli', 0.5),
        (3, 0): plain('emerald', 0.75), (4, 0): plain('gold_ingot', 0.4), (5, 0): plain('amethyst_shard', 0.6),
        (6, 0): plain('wheat_seeds', 0.9), (7, 0): plain('string', 0.3),
        (0, 1): shulker('shulker_box', 'ender_pearl'), (1, 1): shulker('shulker_box', 'iron_ingot'),
        (2, 1): shulker('white_shulker_box', 'bone'), (3, 1): shulker('lime_shulker_box', 'slime_ball'),
        (4, 1): shulker('orange_shulker_box', 'copper_ingot'), (5, 1): shulker('red_shulker_box', 'gunpowder'),
        (0, 2): {'id': 'red_bundle', 'badge': {'id': 'apple'}, 'bar': 0.5},
        (1, 2): {'id': 'yellow_bundle', 'badge': {'id': 'golden_carrot'}, 'bar': 0.8},
        (2, 2): {'id': 'green_bundle', 'badge': {'id': 'sweet_berries'}, 'bar': 0.35},
        (8, 0): {'id': 'bundle', 'badge': {'id': 'bow'}, 'bar': 56 / 64, 'selected': TURTLE},
    }
    # horizontal extent: chest on the left, tooltips hang off the hovered slot (col 8) to the right
    details_w = max(f.width(t) for t in [text['arrow']] + text['effects'])
    bundle_w = max(96, f.width(text['bundle']), f.width(text['badge'] + text['bow']))
    tip_x = 152 + 14 + 12
    scene_w = max(tip_x + bundle_w, tip_x + bundle_w // 2 + (details_w + 1) // 2) + 4
    cx, cy = (cv.w - scene_w) // 2, 102
    draw_chest(cv, cx, cy, text['chest'], slots, (8, 0))

    draw_key_hints(cv, text['hints'])

    # hovered bundle and its tooltips
    sx, sy = cx + 8 + 8 * 18, cy + 18
    mx, my = sx + 14, sy + 12
    contents = [
        {'id': 'tipped_arrow', 'color': TURTLE['color'], 'count': 8},
        {'id': 'arrow', 'count': 12},
        {'id': 'ender_pearl', 'count': 4, 'weight': 'heavy'},   # x4 each
        {'id': 'spectral_arrow', 'count': 8},
        dict(arrow((SLOWNESS, 0)), count=4),
        dict(arrow((11101546, 0)), count=4),    # harming
        dict(arrow((4738376, 0)), count=4),     # weakness
    ]
    bx, by, bw = draw_bundle_tooltip(
        cv, mx, my, text['bundle'], contents, 0, 56 / 64,
        [(text['badge'] + text['bow'], 0xAAAAAA)])
    draw_details_tooltip(cv, bx + bw // 2, by - 3 - 4 - 3, [
        (text['arrow'], 0xFFFFFF),
        (text['effects'][0], 0xFF5555),
        (text['effects'][1], 0x5555FF),
    ])
    cursor(cv, mx, my)

    return cv.img.convert('RGB')


def main():
    targets = minecraft_targets(REPO_ROOT)
    target_examples = ' or '.join(targets) if targets else 'e.g. 26.3 or 26.4'
    parser = argparse.ArgumentParser(description='Render Bundle Badges showcase images.')
    parser.add_argument('language', nargs='?', choices=('en', 'zh', 'all'), default='en')
    parser.add_argument('--minecraft', help=f'Minecraft target, {target_examples} (required for cache lookup)')
    parser.add_argument('--client-jar', type=Path, help='Minecraft client JAR (default: Fabric Loom cache)')
    parser.add_argument('--asset-index', type=Path, help='Minecraft asset index JSON (default: Fabric Loom cache)')
    parser.add_argument('--output-dir', type=Path, default=OUTPUT_DIR, help='PNG directory (default: build/showcase)')
    args = parser.parse_args()
    languages = TRANSLATIONS if args.language == 'all' else (args.language,)

    client_jar = args.client_jar
    asset_index = args.asset_index
    try:
        if client_jar is None or asset_index is None:
            cache, version = loom_cache(REPO_ROOT, args.minecraft)
            client_jar = client_jar or cache / version / 'minecraft-client.jar'
            asset_index = asset_index or loom_asset_index(cache, version)

        with ZipFile(client_jar.expanduser()) as client:
            assets = MinecraftAssets(client, asset_index.expanduser())
            font = Font(assets)
            output_dir = args.output_dir.expanduser()
            output_dir.mkdir(parents=True, exist_ok=True)
            for language in languages:
                output = output_dir / f'showcase_{language}.png'
                with render(assets, font, TRANSLATIONS[language]) as image:
                    image.save(output, optimize=True)
                print(output)
    except FileNotFoundError as error:
        if args.client_jar is None or args.asset_index is None:
            download_hint = ' or '.join(f':{target}:downloadAssets' for target in targets) if targets else ':<target>:downloadAssets'
            parser.exit(1, f'{error}\nRun {download_hint} for the selected target, '
                        'or provide --client-jar and --asset-index.\n')
        parser.exit(1, f'{error}\n')
    except (OSError, ValueError, KeyError, BadZipFile) as error:
        parser.exit(1, f'{error}\n')


if __name__ == '__main__':
    main()
