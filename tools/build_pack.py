#!/usr/bin/env python3
"""Baut das Minecraft-Party-Resourcepack:
  * GUI-Hintergründe (Font-Trick, Zeichen U+E000…) für alle Menüs
  * 16×16-Icons für Hotbar- und Menü-Items (Item-Modelle marioparty:<name>)
  * synthetische Sounds (Würfel, Münzen, Stern, Minigames)
→ resourcepack/ und src/main/resources/marioparty-pack.zip.   Benötigt: pillow, numpy, ffmpeg."""
import json, math, os, random, shutil, subprocess, tempfile, wave, zipfile
import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "resourcepack")
ZIP = os.path.join(ROOT, "src", "main", "resources", "marioparty-pack.zip")
NS = "marioparty"
SR = 44100

# ── GUI-Hintergründe ─────────────────────────────────────────────
# Reihenfolge/Zeichen müssen zu Gui.Texture passen.
GUIS = [
    # name, glyph, rows, Hauptfarbe, dunkel, Banner, Motiv
    ("shop", "\ue000", 4, (232, 140, 48), (122, 62, 18), (255, 226, 160), "coins"),
    ("star", "\ue001", 3, (52, 60, 150), (20, 22, 70), (255, 236, 140), "stars"),
    ("figure", "\ue002", 3, (150, 82, 210), (70, 30, 110), (240, 214, 255), "dots"),
    ("bag", "\ue003", 3, (70, 170, 90), (24, 82, 40), (214, 250, 200), "dots"),
    ("vote", "\ue004", 3, (40, 160, 190), (14, 70, 92), (200, 244, 255), "stripes"),
    ("duel", "\ue005", 3, (186, 48, 92), (82, 14, 40), (255, 204, 222), "swords"),
    ("ranking", "\ue006", 3, (214, 170, 40), (110, 78, 10), (255, 244, 190), "stars"),
    ("dice", "\ue007", 3, (220, 180, 60), (120, 84, 16), (255, 248, 210), "dots"),
    ("info", "\ue008", 6, (90, 120, 210), (30, 44, 110), (220, 230, 255), "stripes"),
    ("branch", "\ue009", 3, (120, 160, 70), (50, 74, 24), (236, 248, 200), "dots"),
    ("ghost", "\ue00a", 3, (110, 90, 170), (36, 26, 70), (230, 220, 255), "stars"),
    ("profile", "\ue00b", 6, (40, 150, 200), (12, 60, 92), (210, 240, 255), "dots"),
    ("cosmetics", "\ue00c", 6, (60, 180, 120), (16, 80, 50), (210, 255, 230), "coins"),
    ("minigame", "\ue00d", 3, (230, 90, 90), (110, 24, 40), (255, 226, 200), "stars"),
    ("mgvote", "\ue00e", 6, (200, 200, 205), (110, 110, 120), (255, 255, 255), "dots"),
]


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def panel(rows, main, dark, banner, motif):
    w, h = 176, 17 + rows * 18 + 7
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = im.load()
    rnd = random.Random(rows * 31 + main[0])
    for y in range(h):
        for x in range(w):
            # abgerundete Ecken (Radius 4)
            cx = 4 if x < 4 else (w - 5 if x > w - 5 else x)
            cy = 4 if y < 4 else (h - 5 if y > h - 5 else y)
            if (x - cx) ** 2 + (y - cy) ** 2 > 16.5:
                continue
            t = y / h
            c = mix(main, dark, t * 0.55)
            # Rand
            edge = min(x, y, w - 1 - x, h - 1 - y)
            if edge == 0 or (x - cx) ** 2 + (y - cy) ** 2 > 9.5:
                c = mix(dark, (0, 0, 0), 0.35)
            elif edge == 1:
                c = mix(main, (255, 255, 255), 0.35)
            elif edge == 2:
                c = mix(main, dark, 0.15)
            px[x, y] = c + (255,)
    d = ImageDraw.Draw(im)
    # Banner für den Titel
    d.rounded_rectangle([4, 3, w - 5, 14], radius=3, fill=banner + (255,), outline=mix(banner, dark, 0.5) + (255,))
    d.line([6, 13, w - 7, 13], fill=mix(banner, dark, 0.25) + (255,))
    # Motiv im Hintergrund
    for _ in range(rows * 16):
        x, y = rnd.randint(4, w - 6), rnd.randint(17, h - 6)
        c = mix(main, (255, 255, 255), 0.18) + (255,)
        if motif == "stars":
            for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
                im.putpixel((x + dx, y + dy), (255, 236, 140, 255) if (dx, dy) == (0, 0) else c)
        elif motif == "coins":
            d.ellipse([x - 2, y - 2, x + 1, y + 1], fill=(255, 210, 90, 255), outline=(190, 120, 30, 255))
        elif motif == "swords":
            d.line([x - 2, y + 2, x + 2, y - 2], fill=c)
            d.line([x - 2, y - 2, x + 2, y + 2], fill=c)
        elif motif == "stripes":
            pass
        else:
            im.putpixel((x, y), c)
    if motif == "stripes":
        for x in range(-h, w, 9):
            d.line([x, h - 4, x + h, 16], fill=mix(main, (255, 255, 255), 0.1) + (255,), width=3)
        # Rand neu, damit die Streifen nicht drüber laufen
    # Slots: eingelassene Mulden, Innenfläche halbtransparent getönt (Items bleiben sichtbar)
    inner = mix(dark, main, 0.35)
    for r in range(rows):
        for col in range(9):
            x0, y0 = 7 + col * 18, 17 + r * 18
            d.rectangle([x0, y0, x0 + 17, y0 + 17], fill=mix(dark, (0, 0, 0), 0.3) + (255,))
            d.line([x0 + 17, y0, x0 + 17, y0 + 17], fill=mix(main, (255, 255, 255), 0.55) + (255,))
            d.line([x0, y0 + 17, x0 + 17, y0 + 17], fill=mix(main, (255, 255, 255), 0.55) + (255,))
            for yy in range(y0 + 1, y0 + 17):
                for xx in range(x0 + 1, x0 + 17):
                    im.putpixel((xx, yy), inner + (150,))
    return im


# ── Icons (16×16) ────────────────────────────────────────────────
def canvas():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    return im, ImageDraw.Draw(im)


K = (30, 24, 30, 255)


def die(pips, face=(250, 250, 250, 255), dot=(30, 30, 40, 255), shade=(200, 200, 210, 255), box=(1, 1, 14, 14)):
    im, d = canvas()
    x0, y0, x1, y1 = box
    d.rounded_rectangle([x0, y0, x1, y1], radius=3, fill=face, outline=K)
    d.line([x0 + 2, y1 - 1, x1 - 2, y1 - 1], fill=shade)
    d.line([x1 - 1, y0 + 2, x1 - 1, y1 - 2], fill=shade)
    cx, cy = (x0 + x1) // 2, (y0 + y1) // 2
    o = (x1 - x0) // 4
    pos = {1: [(0, 0)], 2: [(-1, -1), (1, 1)], 3: [(-1, -1), (0, 0), (1, 1)], 4: [(-1, -1), (1, -1), (-1, 1), (1, 1)],
           5: [(-1, -1), (1, -1), (0, 0), (-1, 1), (1, 1)], 6: [(-1, -1), (1, -1), (-1, 0), (1, 0), (-1, 1), (1, 1)]}[pips]
    for px, py in pos:
        d.rectangle([cx + px * o - 1, cy + py * o - 1, cx + px * o, cy + py * o], fill=dot)
    return im


def two_dice(n):
    im, d = canvas()
    a = die(5, box=(0, 0, 9, 9))
    b = die(3, box=(6, 6, 15, 15)) if n == 2 else die(6, box=(6, 6, 15, 15))
    im.alpha_composite(a)
    if n == 3:
        c = die(2, face=(255, 230, 120, 255), shade=(220, 180, 60, 255), box=(6, 0, 15, 9))
        im.alpha_composite(c)
    im.alpha_composite(b)
    return im


def star_icon(fill=(255, 222, 70, 255), edge=(200, 140, 20, 255)):
    im, d = canvas()
    pts = []
    for i in range(10):
        a = -math.pi / 2 + i * math.pi / 5
        r = 7.4 if i % 2 == 0 else 3.2
        pts.append((7.5 + math.cos(a) * r, 8 + math.sin(a) * r))
    d.polygon(pts, fill=fill, outline=edge)
    d.point([(6, 6), (9, 6)], fill=K)
    d.point([(7, 4)], fill=(255, 255, 220, 255))
    return im


def coin():
    im, d = canvas()
    d.ellipse([1, 1, 14, 14], fill=(255, 196, 40, 255), outline=(150, 90, 10, 255))
    d.ellipse([3, 3, 12, 12], outline=(220, 150, 20, 255))
    d.rectangle([7, 5, 8, 10], fill=(255, 240, 150, 255))
    d.point([(4, 4), (5, 3)], fill=(255, 250, 220, 255))
    return im


def mushroom():
    im, d = canvas()
    d.pieslice([0, 1, 15, 14], 180, 360, fill=(226, 50, 50, 255), outline=K)
    d.ellipse([3, 3, 6, 6], fill=(255, 255, 255, 255))
    d.ellipse([10, 3, 12, 5], fill=(255, 255, 255, 255))
    d.ellipse([6, 1, 9, 3], fill=(255, 255, 255, 255))
    d.rectangle([4, 8, 11, 14], fill=(250, 232, 200, 255), outline=K)
    d.point([(6, 10), (9, 10)], fill=K)
    return im


def glove():
    im, d = canvas()
    w = (245, 245, 245, 255)
    d.rounded_rectangle([3, 5, 12, 13], radius=2, fill=w, outline=K)
    for x in (3, 6, 9):
        d.rounded_rectangle([x, 1, x + 2, 7], radius=1, fill=w, outline=K)
    d.rounded_rectangle([11, 6, 14, 9], radius=1, fill=w, outline=K)
    d.rectangle([3, 12, 12, 14], fill=(80, 80, 90, 255), outline=K)
    return im


def pipe():
    im, d = canvas()
    g, G = (70, 200, 70, 255), (30, 120, 40, 255)
    d.rectangle([3, 6, 12, 15], fill=g, outline=K)
    d.rectangle([1, 2, 14, 6], fill=g, outline=K)
    d.line([5, 7, 5, 14], fill=(150, 240, 140, 255))
    d.line([3, 3, 3, 5], fill=(150, 240, 140, 255))
    d.rectangle([3, 3, 12, 4], fill=G)
    return im


def bag():
    im, d = canvas()
    b, B = (190, 130, 70, 255), (120, 70, 30, 255)
    d.ellipse([1, 4, 14, 15], fill=b, outline=K)
    d.rectangle([5, 2, 10, 5], fill=b, outline=K)
    d.line([4, 5, 11, 5], fill=(240, 60, 60, 255), width=1)
    d.point([(4, 8), (5, 7)], fill=(230, 180, 120, 255))
    d.line([7, 9, 8, 9], fill=B)
    return im


def trophy():
    im, d = canvas()
    gld, dk = (255, 205, 50, 255), (170, 110, 10, 255)
    d.rectangle([4, 1, 11, 7], fill=gld, outline=K)
    d.arc([0, 1, 6, 7], 90, 270, fill=K)
    d.arc([9, 1, 15, 7], 270, 90, fill=K)
    d.rectangle([7, 8, 8, 10], fill=dk)
    d.rectangle([4, 11, 11, 14], fill=(120, 80, 40, 255), outline=K)
    d.point([(5, 2), (5, 3)], fill=(255, 250, 200, 255))
    return im


def door():
    im, d = canvas()
    d.rectangle([3, 1, 12, 15], fill=(150, 90, 40, 255), outline=K)
    d.rectangle([5, 3, 10, 7], fill=(120, 70, 30, 255))
    d.rectangle([5, 9, 10, 13], fill=(120, 70, 30, 255))
    d.point([(11, 8)], fill=(255, 210, 60, 255))
    return im


def shirt(c=(240, 80, 80, 255)):
    im, d = canvas()
    d.polygon([(4, 1), (6, 2), (9, 2), (11, 1), (15, 4), (13, 7), (12, 6), (12, 15), (3, 15), (3, 6), (2, 7), (0, 4)], fill=c, outline=K)
    d.line([6, 2, 7, 4, 8, 4, 9, 2], fill=K)
    d.rectangle([6, 7, 9, 9], fill=(255, 255, 255, 255))
    return im


def mapicon():
    im, d = canvas()
    d.polygon([(1, 2), (5, 1), (10, 3), (14, 1), (14, 13), (10, 15), (5, 13), (1, 14)], fill=(240, 226, 180, 255), outline=K)
    d.line([5, 1, 5, 13], fill=(200, 180, 130, 255))
    d.line([10, 3, 10, 15], fill=(200, 180, 130, 255))
    for (x, y) in [(3, 11), (4, 9), (6, 8), (8, 9), (9, 7), (11, 6)]:
        d.point((x, y), fill=(220, 50, 50, 255))
    d.line([10, 4, 12, 6], fill=(220, 50, 50, 255))
    d.line([12, 4, 10, 6], fill=(220, 50, 50, 255))
    return im


def clock():
    im, d = canvas()
    d.ellipse([1, 1, 14, 14], fill=(250, 250, 240, 255), outline=K)
    d.ellipse([2, 2, 13, 13], outline=(70, 140, 220, 255))
    d.line([7, 7, 7, 3], fill=K)
    d.line([7, 7, 10, 9], fill=(220, 50, 50, 255))
    return im


def book():
    im, d = canvas()
    d.rectangle([2, 1, 13, 14], fill=(70, 170, 90, 255), outline=K)
    d.rectangle([4, 2, 12, 13], fill=(90, 200, 110, 255))
    d.rectangle([2, 13, 13, 15], fill=(240, 240, 230, 255), outline=K)
    d.text((5, 2), "?", fill=(255, 255, 255, 255))
    return im


def rocket():
    im, d = canvas()
    d.polygon([(12, 1), (15, 0), (14, 3), (5, 12), (3, 10)], fill=(240, 60, 60, 255), outline=K)
    d.polygon([(3, 10), (5, 12), (2, 15), (0, 13)], fill=(255, 200, 40, 255))
    d.point([(11, 3), (12, 4)], fill=(255, 255, 255, 255))
    return im


def arrow():
    im, d = canvas()
    d.polygon([(1, 6), (9, 6), (9, 2), (15, 8), (9, 14), (9, 10), (1, 10)], fill=(90, 210, 110, 255), outline=K)
    return im


def cross():
    im, d = canvas()
    d.line([3, 3, 12, 12], fill=(230, 50, 50, 255), width=3)
    d.line([12, 3, 3, 12], fill=(230, 50, 50, 255), width=3)
    return im


def controller():
    im, d = canvas()
    d.rounded_rectangle([0, 4, 15, 12], radius=3, fill=(60, 90, 160, 255), outline=K)
    d.rectangle([3, 7, 5, 9], fill=(230, 230, 240, 255))
    d.rectangle([2, 8, 6, 8], fill=(230, 230, 240, 255))
    d.rectangle([4, 6, 4, 10], fill=(230, 230, 240, 255))
    for (x, y, c) in ((11, 6, (240, 200, 60, 255)), (13, 8, (230, 60, 60, 255)), (11, 10, (70, 200, 90, 255)), (9, 8, (70, 140, 240, 255))):
        d.rectangle([x, y, x + 1, y + 1], fill=c)
    return im


def flag():
    im, d = canvas()
    d.line([3, 1, 3, 15], fill=(120, 90, 60, 255), width=2)
    for y in range(2, 9, 2):
        for x in range(5, 15, 2):
            c = (250, 250, 250, 255) if ((x // 2 + y // 2) % 2) else (30, 30, 35, 255)
            d.rectangle([x, y, x + 1, y + 1], fill=c)
    return im


def empty():
    im, d = canvas()
    d.rounded_rectangle([2, 2, 13, 13], radius=2, outline=(255, 255, 255, 90))
    return im


def blank():
    return canvas()[0]


def cookie():
    im, d = canvas()
    d.ellipse([1, 1, 14, 14], fill=(205, 140, 70, 255), outline=(110, 60, 20, 255))
    for x, y in [(4, 4), (9, 3), (6, 8), (11, 9), (4, 11), (8, 12)]:
        d.rectangle([x, y, x + 1, y + 1], fill=(70, 35, 15, 255))
    d.point([(3, 6), (12, 5)], fill=(240, 190, 120, 255))
    return im


def head_icon():
    im, d = canvas()
    d.rectangle([3, 2, 12, 11], fill=(230, 180, 140, 255), outline=K)
    d.rectangle([3, 2, 12, 5], fill=(110, 70, 40, 255))
    d.point([(5, 7), (10, 7)], fill=K)
    d.line([6, 9, 9, 9], fill=(160, 80, 70, 255))
    d.rectangle([2, 12, 13, 15], fill=(60, 160, 220, 255), outline=K)
    return im


def emerald():
    im, d = canvas()
    d.polygon([(8, 1), (13, 5), (13, 11), (8, 15), (3, 11), (3, 5)], fill=(60, 210, 110, 255), outline=(20, 110, 50, 255))
    d.polygon([(8, 3), (11, 6), (8, 9), (5, 6)], fill=(170, 255, 200, 255))
    return im


def medal():
    im, d = canvas()
    d.polygon([(4, 0), (7, 0), (8, 6), (5, 6)], fill=(220, 50, 50, 255))
    d.polygon([(9, 0), (12, 0), (11, 6), (8, 6)], fill=(50, 90, 220, 255))
    d.ellipse([3, 6, 13, 15], fill=(255, 205, 50, 255), outline=(150, 100, 10, 255))
    d.polygon([(8, 8), (9, 10), (11, 10), (9.5, 11.5), (10, 13.5), (8, 12.3), (6, 13.5), (6.5, 11.5), (5, 10), (7, 10)], fill=(255, 245, 190, 255))
    return im


def scroll():
    im, d = canvas()
    d.rectangle([3, 2, 12, 13], fill=(245, 232, 196, 255), outline=K)
    for y in (5, 7, 9, 11):
        d.line([5, y, 10, y], fill=(150, 130, 100, 255))
    d.point([(5, 3), (6, 3)], fill=(90, 200, 110, 255))
    return im


def check(on):
    im, d = canvas()
    d.ellipse([1, 1, 14, 14], fill=(70, 200, 90, 255) if on else (130, 130, 140, 255), outline=K)
    if on:
        d.line([4, 8, 7, 11], fill=(255, 255, 255, 255), width=2)
        d.line([7, 11, 12, 4], fill=(255, 255, 255, 255), width=2)
    else:
        d.ellipse([5, 5, 10, 10], outline=(230, 230, 235, 255))
    return im


def signpost(short):
    im, d = canvas()
    d.rectangle([7, 4, 8, 15], fill=(110, 70, 30, 255))
    c = (220, 70, 60, 255) if short else (90, 190, 90, 255)
    if short:
        d.polygon([(1, 3), (11, 3), (14, 6), (11, 9), (1, 9)], fill=c, outline=K)
    else:
        d.polygon([(14, 3), (4, 3), (1, 6), (4, 9), (14, 9)], fill=c, outline=K)
    return im


ICONS = {
    "dice": lambda: die(5), "item_dice2": lambda: two_dice(2), "item_dice3": lambda: two_dice(3),
    "item_golden_dice": lambda: die(6, face=(255, 214, 60, 255), dot=(120, 70, 0, 255), shade=(210, 150, 30, 255)),
    "item_mushroom": mushroom, "item_glove": glove, "item_pipe": pipe,
    "star": star_icon, "coin": coin, "bag": bag, "ranking": trophy, "leave": door, "figure": shirt,
    "vote_board": mapicon, "vote_rounds": clock, "info": book, "minigame": rocket, "next": arrow, "no": cross,
    "empty_slot": empty, "blank": blank, "cookie": cookie,
    "profile": head_icon, "cosmetics": emerald, "achievements": medal, "quests": scroll,
    "ready": lambda: check(True), "not_ready": lambda: check(False),
    "path_main": lambda: signpost(False), "path_short": lambda: signpost(True),
    "controller": controller, "goal": flag,
    "die_gold": lambda: die(6, face=(255, 210, 60, 255), dot=(110, 60, 0, 255), shade=(210, 150, 30, 255)),
    "die_silver": lambda: die(5, face=(225, 230, 240, 255), dot=(60, 60, 80, 255), shade=(160, 165, 185, 255)),
    "die_bronze": lambda: die(3, face=(214, 140, 80, 255), dot=(70, 30, 10, 255), shade=(160, 90, 40, 255)),
    "random_mg": lambda: die(1, face=(200, 120, 240, 255), dot=(255, 255, 255, 255), shade=(140, 70, 180, 255)),
}

# ── Hüte (3D-Modelle, über custom_model_data auf Vanilla-Items) ───
# name: (Basis-Item, Vanilla-Fallback-Modell, Farben, Elemente[(from, to, farbindex)])
Y = 14
HATS = {
    "party_hat": ("red_candle", "minecraft:item/red_candle", [(230, 60, 90), (255, 210, 60), (80, 170, 240), (255, 255, 255)], [
        ([4, Y, 4], [12, Y + 2, 12], 0), ([5, Y + 2, 5], [11, Y + 4, 11], 1), ([6, Y + 4, 6], [10, Y + 6, 10], 2),
        ([7, Y + 6, 7], [9, Y + 8, 9], 0), ([6.5, Y + 8, 6.5], [9.5, Y + 11, 9.5], 3)]),
    "crown": ("gold_nugget", "minecraft:item/gold_nugget", [(255, 200, 40), (200, 140, 20), (220, 40, 60), (60, 120, 230)], [
        ([2, Y, 2], [14, Y + 3, 3], 0), ([2, Y, 13], [14, Y + 3, 14], 0), ([2, Y, 3], [3, Y + 3, 13], 1), ([13, Y, 3], [14, Y + 3, 13], 1),
        ([2, Y + 3, 2], [4, Y + 6, 3], 0), ([7, Y + 3, 2], [9, Y + 6, 3], 0), ([12, Y + 3, 2], [14, Y + 6, 3], 0),
        ([2, Y + 3, 13], [4, Y + 6, 14], 0), ([7, Y + 3, 13], [9, Y + 6, 14], 0), ([12, Y + 3, 13], [14, Y + 6, 14], 0),
        ([7.5, Y + 1, 1.8], [8.5, Y + 2, 2], 2), ([7.5, Y + 1, 14], [8.5, Y + 2, 14.2], 3)]),
    "top_hat": ("black_dye", "minecraft:item/black_dye", [(30, 30, 36), (180, 30, 40), (60, 60, 70)], [
        ([0, Y, 0], [16, Y + 1, 16], 0), ([2.5, Y + 1, 2.5], [13.5, Y + 3, 13.5], 1), ([3, Y + 3, 3], [13, Y + 11, 13], 0),
        ([3, Y + 11, 3], [13, Y + 11.5, 13], 2)]),
    "propeller": ("tripwire_hook", "minecraft:item/tripwire_hook", [(230, 60, 60), (60, 120, 230), (255, 210, 60), (240, 240, 240)], [
        ([2, Y, 2], [14, Y + 2, 14], 0), ([3, Y + 2, 3], [13, Y + 4, 13], 1), ([7.5, Y + 4, 7.5], [8.5, Y + 6, 8.5], 3),
        ([1, Y + 6, 7.5], [15, Y + 6.5, 8.5], 2), ([7.5, Y + 6, 1], [8.5, Y + 6.5, 15], 2)]),
    "chef": ("white_candle", "minecraft:item/white_candle", [(250, 250, 250), (225, 225, 230), (200, 200, 210)], [
        ([2, Y, 2], [14, Y + 3, 14], 1), ([1, Y + 3, 1], [15, Y + 8, 15], 0), ([3, Y + 8, 3], [13, Y + 10, 13], 2)]),
    "mushroom_cap": ("red_mushroom", "minecraft:item/red_mushroom", [(220, 40, 40), (255, 255, 255), (180, 20, 30)], [
        ([-1, Y, -1], [17, Y + 2, 17], 2), ([0, Y + 2, 0], [16, Y + 4, 16], 0), ([2, Y + 4, 2], [14, Y + 6, 14], 0),
        ([3, Y + 6, 3], [6, Y + 6.3, 6], 1), ([10, Y + 6, 9], [13, Y + 6.3, 12], 1), ([1, Y + 3, 7], [1.2, Y + 5, 10], 1)]),
}


def hat_texture(colors):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for i, c in enumerate(colors):
        x0, y0 = (i % 4) * 4, (i // 4) * 4
        for y in range(y0, y0 + 4):
            for x in range(x0, x0 + 4):
                shade = 1.0 - 0.08 * ((x + y) % 2)
                im.putpixel((x, y), tuple(int(v * shade) for v in c) + (255,))
    return im


def hat_model(name, colors, elements):
    els = []
    for frm, to, ci in elements:
        u, v = (ci % 4) * 4, (ci // 4) * 4
        face = {"uv": [u, v, u + 4, v + 4], "texture": "#t"}
        els.append({"from": frm, "to": to, "faces": {f: dict(face) for f in ("north", "south", "east", "west", "up", "down")}})
    return {"textures": {"t": f"{NS}:hat/{name}", "particle": f"{NS}:hat/{name}"}, "elements": els,
            "display": {"head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                        "gui": {"rotation": [25, 225, 0], "translation": [0, -9, 0], "scale": [0.55, 0.55, 0.55]},
                        "ground": {"translation": [0, -6, 0], "scale": [0.4, 0.4, 0.4]},
                        "fixed": {"translation": [0, -8, 0], "scale": [0.6, 0.6, 0.6]},
                        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, -2, 0], "scale": [0.375, 0.375, 0.375]},
                        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, -4, 0], "scale": [0.4, 0.4, 0.4]}}}


# ── Sounds ───────────────────────────────────────────────────────
def t(sec):
    return np.linspace(0, sec, int(SR * sec), endpoint=False)


def env(n, a=0.01, r=0.1):
    e = np.ones(n)
    ai, ri = int(SR * a), int(SR * r)
    if ai: e[:ai] = np.linspace(0, 1, ai)
    if ri: e[-ri:] *= np.linspace(1, 0, ri)
    return e


def tone(f, sec, shape="square", vol=0.35):
    x = t(sec)
    s = np.sign(np.sin(2 * np.pi * f * x)) if shape == "square" else np.sin(2 * np.pi * f * x)
    return s * env(len(x), .005, min(.05, sec / 3)) * vol


def notes(seq, d=.1, shape="square", vol=0.35):
    return np.concatenate([tone(440 * 2 ** ((n - 69) / 12), d, shape, vol) if n else np.zeros(int(SR * d)) for n in seq])


def click():
    x = t(.03)
    return np.random.default_rng(1).normal(0, .5, len(x)) * np.exp(-x * 160) + np.sin(2 * np.pi * 1800 * x) * np.exp(-x * 120) * .4


def dice_stop():
    return np.concatenate([click() * .8, notes([84, 91], .07)])


def coin_gain():
    return notes([83, 88], .07) * 1.1


def coin_lose():
    return notes([64, 59, 52], .08, "sine", .5)


def star():
    a = notes([72, 76, 79, 84, 88, 91, 96], .06)
    x = t(.6)
    sh = sum(np.sin(2 * np.pi * f * x) for f in (1568, 2093, 2637)) * np.exp(-x * 5) * .12
    return np.concatenate([a, sh])


def step():
    x = t(.06)
    return np.sin(2 * np.pi * np.linspace(500, 300, len(x)).cumsum() / SR) * env(len(x), .002, .03) * .5


def turn():
    return notes([67, 72, 76, 79], .09)


def spin():
    return notes([79], .05, "sine", .5)


def intro():
    return notes([60, 64, 67, 72, 0, 67, 72], .1)


def go():
    return notes([72, 0, 72, 0, 84], .08) * 1.2


def win():
    return notes([67, 72, 76, 79, 76, 79, 84, 84], .12)


def end():
    return notes([72, 67, 64, 60], .12, "sine", .5)


def chance():
    return notes([72, 76, 79, 84, 0, 84, 88, 91, 96], .07) * 1.1


def hidden():
    x = t(.5)
    tail = np.concatenate([np.zeros(int(SR * .25)), notes([96, 100], .125, "sine", .25), np.zeros(SR)])[:len(x)]
    return np.sin(2 * np.pi * np.linspace(600, 1500, len(x)).cumsum() / SR) * np.exp(-x * 4) * .45 + tail


def board_event():
    return notes([55, 0, 55, 58, 62, 0, 67], .09, "square", .3)


def pick():
    return notes([84, 88, 91, 96], .06, "sine", .5)


# ── Musik: 16 Takte bei 120 BPM = genau 32 Sekunden, nahtlos loopbar ──
MUSIC_LEN = 32.0
THEMES = {
    # name: (Grundton MIDI, Tonleiter, Akkordfolge (Stufen), Melodie-Welle, Swing, seed)
    "pilzwald": (60, [0, 2, 4, 5, 7, 9, 11], [0, 4, 5, 3], "square", 0.0, 1),
    "wueste": (57, [0, 1, 4, 5, 7, 8, 10], [0, 0, 6, 4], "saw", 0.12, 2),
    "eisgipfel": (64, [0, 2, 4, 7, 9], [0, 3, 1, 4], "sine", 0.0, 3),
    "vulkan": (52, [0, 2, 3, 5, 7, 8, 10], [0, 5, 6, 4], "saw", 0.0, 4),
    "geisterschloss": (55, [0, 2, 3, 5, 7, 8, 11], [0, 3, 0, 4], "triangle", 0.18, 5),
    "stadt": (62, [0, 2, 4, 5, 7, 9, 10], [0, 3, 4, 0], "square", 0.15, 6),
}


def osc(f, n, shape):
    x = np.arange(n) / SR
    ph = (f * x) % 1.0
    if shape == "square":
        return np.where(ph < .5, 1.0, -1.0) * .6
    if shape == "saw":
        return (2 * ph - 1) * .6
    if shape == "triangle":
        return (4 * np.abs(ph - .5) - 1)
    return np.sin(2 * np.pi * f * x)


def music(theme):
    root, scale, prog, wave_shape, swing, seed = THEMES[theme]
    rng = np.random.default_rng(seed)
    total = int(SR * MUSIC_LEN)
    out = np.zeros(total + SR)
    beat = 0.5
    eighth = beat / 2

    def add(start, dur, midi, shape, vol, a=.005, r=.06):
        i = int(start * SR)
        n = max(1, int(dur * SR))
        f = 440 * 2 ** ((midi - 69) / 12)
        out[i:i + n] += osc(f, n, shape) * env(n, a, min(r, dur / 2)) * vol

    def deg(d, octave=0):
        return root + scale[d % len(scale)] + 12 * (d // len(scale) + octave)

    melody_pos = 2
    for bar in range(16):
        chord = prog[bar % len(prog)]
        t0 = bar * 4 * beat
        # Bass: Achtel auf Grundton/Quinte
        for e in range(8):
            st = t0 + e * eighth + (swing * eighth if e % 2 else 0)
            add(st, eighth * .9, deg(chord, -1) if e % 4 != 2 else deg(chord + 4, -1), "triangle", .32)
        # Arpeggio
        for e in range(8):
            st = t0 + e * eighth + (swing * eighth if e % 2 else 0)
            d = chord + [0, 2, 4, 2][e % 4]
            add(st, eighth * .6, deg(d, 1), "sine", .07, r=.03)
        # Melodie: Zufallsweg in der Tonleiter, Phrasen wiederholen sich alle 4 Takte
        if bar % 8 < 4:
            rng_bar = np.random.default_rng(seed * 100 + bar % 4)
        else:
            rng_bar = np.random.default_rng(seed * 100 + bar % 4 + 50)
        pos = 0.0
        while pos < 4 * beat - 1e-6:
            dur = rng_bar.choice([eighth, eighth, beat, beat, beat * 1.5]) if pos + beat <= 4 * beat else eighth
            dur = min(dur, 4 * beat - pos)
            if rng_bar.random() < .82:
                melody_pos = int(np.clip(melody_pos + rng_bar.choice([-2, -1, -1, 0, 1, 1, 2]), 0, 9))
                note = deg(chord + melody_pos if rng_bar.random() < .35 else melody_pos, 1)
                add(t0 + pos, dur * .9, note, wave_shape, .16 if wave_shape != "sine" else .26)
            pos += dur
        # Schlagzeug: Kick auf 1 und 3, Hihat auf Achteln
        for b in range(4):
            st = t0 + b * beat
            i = int(st * SR)
            if b % 2 == 0:
                n = int(SR * .15)
                x = np.arange(n) / SR
                out[i:i + n] += np.sin(2 * np.pi * np.linspace(120, 45, n).cumsum() / SR) * np.exp(-x * 25) * .5
            else:
                n = int(SR * .12)
                out[i:i + n] += rng.normal(0, .25, n) * np.exp(-np.arange(n) / SR * 30)
            for h in range(2):
                j = int((st + h * eighth + (swing * eighth if h else 0)) * SR)
                n = int(SR * .03)
                out[j:j + n] += rng.normal(0, .08, n) * np.exp(-np.arange(n) / SR * 120)
    # Ausklang in den Anfang falten → nahtloser Loop
    out[:SR] += out[total:total + SR]
    out = out[:total]
    return out / max(1e-6, np.max(np.abs(out))) * .8


SOUNDS = {
    "dice.roll": (click, "Würfel"), "dice.stop": (dice_stop, "Würfel gestoppt"), "coin.gain": (coin_gain, "Münzen"),
    "coin.lose": (coin_lose, "Münzen verloren"), "star.get": (star, "Stern!"), "board.step": (step, "Schritt"),
    "turn.start": (turn, "Du bist dran"), "event.spin": (spin, "Ereignis"), "minigame.intro": (intro, "Minigame"),
    "minigame.go": (go, "Los!"), "minigame.end": (end, "Minigame vorbei"), "game.win": (win, "Sieg"),
    "event.chance": (chance, "Chance Time!"), "board.hidden": (hidden, "Versteckter Block"),
    "event.board": (board_event, "Brett-Ereignis"), "minigame.pick": (pick, "Minigame gewählt"),
}


def write_ogg(samples, path):
    samples = np.clip(samples, -1, 1)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav = tmp.name
    with wave.open(wav, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((samples * 32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", "4", path], check=True)
    os.unlink(wav)


def pack_png():
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([0, 0, 63, 63], radius=10, fill=(40, 30, 70, 255))
    im.alpha_composite(star_icon().resize((44, 44), Image.NEAREST), (10, 8))
    return im


def main():
    shutil.rmtree(OUT, ignore_errors=True)
    a = os.path.join(OUT, "assets", NS)
    for d in ("textures/item", "textures/gui", "models/item", "items", "sounds", "font"):
        os.makedirs(os.path.join(a, d), exist_ok=True)

    providers = [{"type": "space", "advances": {"\uf801": -8, "\uf802": -169}}]
    for name, glyph, rows, main_c, dark, banner, motif in GUIS:
        im = panel(rows, main_c, dark, banner, motif)
        im.save(os.path.join(a, "textures/gui", name + ".png"))
        providers.append({"type": "bitmap", "file": f"{NS}:gui/{name}.png", "ascent": 13, "height": im.height, "chars": [glyph]})
    json.dump({"providers": providers}, open(os.path.join(a, "font", "gui.json"), "w", encoding="utf-8"), indent=2, ensure_ascii=True)

    for n, fn in sorted(ICONS.items()):
        fn().save(os.path.join(a, "textures/item", n + ".png"))
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{n}"}},
                  open(os.path.join(a, "models/item", n + ".json"), "w"), indent=2)
        json.dump({"model": {"type": "minecraft:model", "model": f"{NS}:item/{n}"}},
                  open(os.path.join(a, "items", n + ".json"), "w"), indent=2)

    # Hüte: Modelle + Vanilla-Items mit custom_model_data-Auswahl
    os.makedirs(os.path.join(a, "textures/hat"), exist_ok=True)
    os.makedirs(os.path.join(a, "models/hat"), exist_ok=True)
    mc_items = os.path.join(OUT, "assets", "minecraft", "items")
    os.makedirs(mc_items, exist_ok=True)
    for name, (base, fallback, colors, elements) in HATS.items():
        hat_texture(colors).save(os.path.join(a, "textures/hat", name + ".png"))
        json.dump(hat_model(name, colors, elements), open(os.path.join(a, "models/hat", name + ".json"), "w"), indent=1)
        json.dump({"model": {"type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
                             "cases": [{"when": name, "model": {"type": "minecraft:model", "model": f"{NS}:hat/{name}"}}],
                             "fallback": {"type": "minecraft:model", "model": fallback}}},
                  open(os.path.join(mc_items, base + ".json"), "w"), indent=2)

    sounds = {}
    for key, (fn, sub) in SOUNDS.items():
        file = key.replace(".", "_")
        write_ogg(fn(), os.path.join(a, "sounds", file + ".ogg"))
        sounds[key] = {"sounds": [f"{NS}:{file}"], "subtitle": sub}
    for theme in THEMES:
        file = "music_" + theme
        write_ogg(music(theme), os.path.join(a, "sounds", file + ".ogg"))
        sounds["music." + theme] = {"sounds": [{"name": f"{NS}:{file}", "stream": True}], "subtitle": "Musik"}
    json.dump(sounds, open(os.path.join(a, "sounds.json"), "w", encoding="utf-8"), indent=2, ensure_ascii=False)

    meta = {"pack": {"description": "§6§lMinecraft Party §7– CrafterTeam", "pack_format": 46,
                     "supported_formats": {"min_inclusive": 46, "max_inclusive": 999}, "min_format": 46, "max_format": 999}}
    json.dump(meta, open(os.path.join(OUT, "pack.mcmeta"), "w", encoding="utf-8"), indent=2, ensure_ascii=False)
    pack_png().save(os.path.join(OUT, "pack.png"))

    os.makedirs(os.path.dirname(ZIP), exist_ok=True)
    with zipfile.ZipFile(ZIP, "w", zipfile.ZIP_DEFLATED) as z:
        for base, _, files in sorted(os.walk(OUT)):
            for f in sorted(files):
                full = os.path.join(base, f)
                info = zipfile.ZipInfo(os.path.relpath(full, OUT).replace(os.sep, "/"), date_time=(2026, 1, 1, 0, 0, 0))
                info.compress_type = zipfile.ZIP_DEFLATED
                z.writestr(info, open(full, "rb").read())
    print(f"{len(GUIS)} GUIs, {len(ICONS)} Icons, {len(HATS)} Hüte, {len(SOUNDS)} Sounds → {ZIP} ({os.path.getsize(ZIP) // 1024} KB)")


if __name__ == "__main__":
    main()
