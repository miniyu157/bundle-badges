"""Minimal reimplementation of Minecraft GUI drawing for crisp promo renders."""
import io
import json
import math
import zipfile

import numpy as np
from PIL import Image


def tint(img, rgb):
    a = np.asarray(img).astype(np.float32)
    a[..., :3] *= np.array([(rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255], np.float32) / 255
    return Image.fromarray(a.clip(0, 255).astype(np.uint8))


def nine_slice(sprite, border, w, h):
    sw, sh = sprite.size
    b = border
    out = Image.new('RGBA', (w, h))
    xs = [(0, b, 0, b), (b, sw - b, b, w - b), (sw - b, sw, w - b, w)]
    ys = [(0, b, 0, b), (b, sh - b, b, h - b), (sh - b, sh, h - b, h)]
    for sx0, sx1, dx0, dx1 in xs:
        for sy0, sy1, dy0, dy1 in ys:
            if dx1 <= dx0 or dy1 <= dy0:
                continue
            part = sprite.crop((sx0, sy0, sx1, sy1)).resize((dx1 - dx0, dy1 - dy0), Image.NEAREST)
            out.paste(part, (dx0, dy0))
    return out


# ---------------------------------------------------------------- font

class Font:
    def __init__(self, assets):
        self.assets = assets
        self.glyphs = {}
        self.spaces = {' ': 4.0}
        default = json.loads(self.assets.read('font/include/default.json'))
        for p in default['providers']:
            if p['type'] != 'bitmap':
                continue
            img = self.assets.texture(p['file'].split(':')[1].removesuffix('.png'))
            rows = p['chars']
            cw = img.width // len(rows[0])
            ch = img.height // len(rows)
            height = p.get('height', 8)
            ascent = p['ascent']
            alpha = np.asarray(img)[..., 3]
            for r, row in enumerate(rows):
                for c, char in enumerate(row):
                    if char in self.glyphs or char == '\0':
                        continue
                    cell = alpha[r * ch:(r + 1) * ch, c * cw:(c + 1) * cw]
                    cols = np.nonzero(cell.any(axis=0))[0]
                    width = int(cols[-1]) + 1 if len(cols) else 0
                    scale = height / ch
                    glyph = img.crop((c * cw, r * ch, c * cw + width, (r + 1) * ch))
                    self.glyphs[char] = {'img': glyph, 'scale': scale, 'top': 7 - ascent,
                                             'advance': int(0.5 + width * scale) + 1, 'shadow': 1.0, 'bold': 1.0}
        self._hex = None

    def _unihex(self, char):
        if self._hex is None:
            self._hex = {}
            with zipfile.ZipFile(io.BytesIO(self.assets.read('font/unifont.zip'))) as archive:
                name = next(name for name in archive.namelist() if name.endswith('.hex'))
                lines = archive.read(name).decode().splitlines()
            for line in lines:
                cp, bits = line.split(':')
                self._hex[int(cp, 16)] = bits
        bits = self._hex[ord(char)]
        w = len(bits) * 4 // 16
        rows = [int(bits[i * w // 4:(i + 1) * w // 4], 16) for i in range(16)]
        px = np.zeros((16, w), np.uint8)
        for y, v in enumerate(rows):
            for x in range(w):
                if v >> (w - 1 - x) & 1:
                    px[y, x] = 255
        cp = ord(char)
        if 0x3000 <= cp <= 0x9FFF or 0xFF01 <= cp <= 0xFF5E or 0xF900 <= cp <= 0xFAFF:
            left, right = 0, 15
        else:
            cols = np.nonzero(px.any(axis=0))[0]
            left, right = (int(cols[0]), int(cols[-1])) if len(cols) else (0, -1)
        width = right - left + 1
        img = Image.new('RGBA', (max(width, 1), 16), (255, 255, 255, 0))
        if width > 0:
            a = np.zeros((16, width, 4), np.uint8)
            a[..., :3] = 255
            a[..., 3] = px[:, left:right + 1]
            img = Image.fromarray(a)
        return {'img': img, 'scale': 0.5, 'top': 0, 'advance': width / 2 + 1, 'shadow': 0.5, 'bold': 0.5}

    def glyph(self, char):
        if char not in self.glyphs:
            self.glyphs[char] = self._unihex(char)
        return self.glyphs[char]

    def width(self, text, bold=False):
        w = 0.0
        for ch in text:
            if ch in self.spaces:
                w += self.spaces[ch]
                continue
            g = self.glyph(ch)
            w += g['advance'] + (g['bold'] if bold else 0)
        return math.ceil(w)


# ---------------------------------------------------------------- canvas

class Canvas:
    def __init__(self, w, h, scale, assets, font):
        self.assets = assets
        self.font = font
        self.w, self.h, self.s = w, h, scale
        self.img = Image.new('RGBA', (w * scale, h * scale), (0, 0, 0, 255))

    def px(self, v):
        return round(v * self.s)

    def blit(self, im, x, y, unit=1.0):
        """Draw `im` with its top-left at logical (x, y); one texel covers `unit` logical pixels."""
        size = self.px(unit)
        if im.size == (0, 0):
            return
        big = im.resize((im.width * size, im.height * size), Image.NEAREST) if size != 1 else im
        self.img.alpha_composite(big, (self.px(x), self.px(y)))

    def blit_scaled(self, im, x, y, w, h):
        big = im.resize((self.px(w), self.px(h)), Image.NEAREST)
        self.img.alpha_composite(big, (self.px(x), self.px(y)))

    def fill(self, x, y, w, h, rgba):
        layer = Image.new('RGBA', (self.px(w), self.px(h)), rgba)
        self.img.alpha_composite(layer, (self.px(x), self.px(y)))

    def sprite(self, path, x, y, w, h, border=None):
        sp = self.assets.texture(path)
        if border is not None:
            sp = nine_slice(sp, border, w, h)
        self.blit_scaled(sp, x, y, w, h)

    # -- text
    def text(self, s, x, y, color=0xFFFFFF, shadow=True, bold=False, size=1.0):
        if shadow:
            self._text(s, x, y, ((color & 0xFCFCFC) >> 2), bold, size, shadow_pass=True)
        return self._text(s, x, y, color, bold, size)

    def _text(self, s, x, y, color, bold, size, shadow_pass=False):
        f = self.font
        cx = x
        for ch in s:
            if ch in f.spaces:
                cx += f.spaces[ch] * size
                continue
            g = f.glyph(ch)
            img = tint(g['img'], color)
            off = g['shadow'] * size if shadow_pass else 0
            gx, gy = cx + off, y + g['top'] * size + off
            self.blit(img, gx, gy, g['scale'] * size)
            if bold:
                self.blit(img, gx + g['bold'] * size, gy, g['scale'] * size)
            cx += (g['advance'] + (g['bold'] if bold else 0)) * size
        return cx - x


# ---------------------------------------------------------------- items

SHADE_TOP, SHADE_LEFT, SHADE_RIGHT = 1.0, 0.8, 0.6


def shulker_faces(assets, color):
    t = assets.texture('entity/shulker/shulker' + ('' if color is None else '_' + color))
    top = t.crop((16, 0, 32, 16))
    sides = []
    for col in (0, 16):
        lid = np.asarray(t.crop((col, 16, col + 16, 28)))
        base = np.asarray(t.crop((col, 44, col + 16, 52)))
        side = np.zeros((16, 16, 4), np.uint8)
        side[8:16] = base
        side[0:12] = np.where(lid[..., 3:4] > 0, lid, side[0:12])
        sides.append(Image.fromarray(side))
    return top, sides[0], sides[1]


def render_block(top, left, right, size):
    """Orthographic GUI block render (rotation 30/225, scale 0.625) of a cube at `size` px."""
    k = size / 16
    c, s = math.cos(math.radians(30)), math.sin(math.radians(30))
    e = 0.625 * 8 * math.sqrt(2) * k          # half diagonal of the top face on screen
    cx, cy = size / 2, size / 2
    vert = 0.625 * 16 * c * k                 # projected height of a vertical edge
    top_h = e * s                             # half height of the top rhombus
    total = 2 * top_h + vert
    oy = cy - total / 2
    # key points
    T = (cx, oy)                       # top corner of rhombus
    L = (cx - e, oy + top_h)           # left corner
    R = (cx + e, oy + top_h)
    F = (cx, oy + 2 * top_h)           # front corner
    out = np.zeros((size, size, 4), np.float32)
    yy, xx = np.mgrid[0:size, 0:size] + 0.5

    def face(origin, ax, ay, img, shade):
        # point = origin + u*ax + v*ay, u,v in [0,1)
        det = ax[0] * ay[1] - ax[1] * ay[0]
        px_, py_ = xx - origin[0], yy - origin[1]
        u = (px_ * ay[1] - py_ * ay[0]) / det
        v = (ax[0] * py_ - ax[1] * px_) / det
        m = (u >= 0) & (u < 1) & (v >= 0) & (v < 1)
        a = np.asarray(img).astype(np.float32)
        ui = np.clip((u * 16).astype(int), 0, 15)
        vi = np.clip((v * 16).astype(int), 0, 15)
        col = a[vi, ui]
        col[..., :3] *= shade
        m &= col[..., 3] > 0
        out[m] = col[m]

    face(L, (F[0] - L[0], F[1] - L[1]), (0, vert), left, SHADE_LEFT)
    face(F, (R[0] - F[0], R[1] - F[1]), (0, vert), right, SHADE_RIGHT)
    face(T, (R[0] - T[0], R[1] - T[1]), (L[0] - T[0], L[1] - T[1]), top, SHADE_TOP)
    return Image.fromarray(out.clip(0, 255).astype(np.uint8))


def potion_color(effects):
    r = g = b = total = 0
    for color, amp in effects:
        w = amp + 1
        r += w * ((color >> 16) & 255)
        g += w * ((color >> 8) & 255)
        b += w * (color & 255)
        total += w
    return (r // total) << 16 | (g // total) << 8 | (b // total)


def flat_icon(assets, item):
    """16x16 icon for a flat item description."""
    kind = item['id']
    if kind == 'tipped_arrow':
        head = tint(assets.texture('item/tipped_arrow_head'), item['color'])
        icon = Image.new('RGBA', (16, 16))
        icon.alpha_composite(head)
        icon.alpha_composite(assets.texture('item/tipped_arrow_base'))
        return icon
    if kind.endswith('bundle') and item.get('selected') is not None:
        icon = Image.new('RGBA', (16, 16))
        icon.alpha_composite(assets.texture(f'item/{kind}_open_back'))
        icon.alpha_composite(flat_icon(assets, item['selected']))
        icon.alpha_composite(assets.texture(f'item/{kind}_open_front'))
        return icon
    return assets.texture('item/' + kind)


def draw_item(cv, item, x, y, unit=1.0):
    """Draw an item at logical (x, y); `unit` = logical size of one 1/16 item pixel."""
    if item['id'].endswith('shulker_box'):
        color = None if item['id'] == 'shulker_box' else item['id'].removesuffix('_shulker_box')
        img = render_block(*shulker_faces(cv.assets, color), cv.px(16 * unit))
        cv.img.alpha_composite(img, (cv.px(x), cv.px(y)))
    else:
        cv.blit(flat_icon(cv.assets, item), x, y, unit)


def draw_decorations(cv, item, x, y):
    if item.get('bar') is not None:
        weight = item['bar']
        full = weight >= 1
        width = min(1 + int(12 * weight), 13)
        color = (255, 84, 84, 255) if full else (112, 135, 255, 255)
        cv.fill(x + 2, y + 13, 13, 2, (0, 0, 0, 255))
        cv.fill(x + 2, y + 13, width, 1, color)
    count = item.get('count', 1)
    if count > 1:
        s = str(count)
        cv.text(s, x + 19 - 2 - cv.font.width(s), y + 6 + 3)
    if item.get('badge'):
        draw_item(cv, item['badge'], x, y, 0.5)


def tooltip_frame(cv, x, y, w, h):
    cv.sprite('gui/sprites/tooltip/background', x - 12, y - 12, w + 24, h + 24, border=9)
    cv.sprite('gui/sprites/tooltip/frame', x - 12, y - 12, w + 24, h + 24, border=10)
