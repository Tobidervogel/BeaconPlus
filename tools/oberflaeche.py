"""Erzeugt die Bilder der Menü-Oberfläche in src/pack und die Breiten der Buchstaben in font.txt.

Nur nötig, wenn sich das Aussehen ändern soll: python tools/oberflaeche.py <Client-Jar von Minecraft 26.3>
Alle Bilder sind hier selbst gezeichnet. Schrift und Effektsymbole werden nur aus dem Spiel verwiesen, nicht kopiert.

So kommt das Bild ins Menü: Der Titel einer Kiste ist Text, und ein Resourcepack darf neue Schriftzeichen mitbringen.
Der Hintergrund ist also ein sehr großer Buchstabe, die Knöpfe sind kleine. Die Nummern der Zeichen kennt auch Page.java.
"""
import io, json, shutil, sys, zipfile
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
PACK = ROOT / "src/pack"
FIRST = 0xF200                                   # erstes eigenes Zeichen, gleicher Wert wie in Page.java
LINES = [8, 22, 40, 50, 58, 76, 90, 112]         # Höhen, auf denen Text stehen kann, gleiche Liste wie in Page.java
WANTED = "".join(map(chr, range(0x21, 0x7F))) + "".join(map(chr, range(0xA1, 0x100)))
ROWS = range(6)
top = lambda row: 17 + 18 * row                  # Oberkante einer Reihe von Feldern

jar = zipfile.ZipFile(sys.argv[1])
game = lambda name: jar.read("assets/minecraft/" + name)
shutil.rmtree(PACK, ignore_errors=True)
providers = []

def write(path, data):
    file = PACK / path
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps(data, separators=(",", ":")) + "\n", encoding="ascii", newline="\n")

def glyph(code, name, y):
    """Macht ein Bild zum Schriftzeichen. Der Titel steht auf Höhe 13, von dort zählt ascent nach oben."""
    height = Image.open(PACK / f"assets/beaconplus/textures/font/{name}.png").height
    providers.append({"type": "bitmap", "file": f"beaconplus:font/{name}.png", "height": height, "ascent": 13 - y, "chars": [chr(FIRST + code)]})

def image(name, img):
    file = PACK / f"assets/beaconplus/textures/font/{name}.png"
    file.parent.mkdir(parents=True, exist_ok=True)
    img.save(file)

def box(img, x0, y0, x1, y1, fill, light, dark):
    """Kasten mit heller und dunkler Kante, wie alle Felder und Knöpfe im Spiel. x1 und y1 gehören nicht mehr dazu."""
    img.paste(dark, (x0, y0, x1, y1)); img.paste(light, (x0, y0, x1 - 1, y1 - 1)); img.paste(fill, (x0 + 1, y0 + 1, x1 - 1, y1 - 1))

def art(rows, colors):
    img = Image.new("RGBA", (len(rows[0]), len(rows)))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in colors: img.putpixel((x, y), colors[c])
    return img

rgb = lambda h, a=255: (int(h[:2], 16), int(h[2:4], 16), int(h[4:], 16), a)
NONE, BLACK, WHITE, GRAY = (0, 0, 0, 0), rgb("000000"), rgb("ffffff"), rgb("c6c6c6")

# --- Abstände: Zeichen ohne Bild, die den Schreibpunkt um 1, 2, 4 ... 256 Pixel nach rechts oder links schieben
providers.append({"type": "space", "advances": {**{chr(FIRST + i): 2 ** i for i in range(9)}, **{chr(FIRST + 16 + i): -2 ** i for i in range(9)}}})

# --- Hintergrund
bg = Image.new("RGBA", (230, 222), GRAY)
bg.paste(BLACK, (0, 0, 230, 1)); bg.paste(BLACK, (0, 221, 230, 222)); bg.paste(BLACK, (0, 0, 1, 222)); bg.paste(BLACK, (229, 0, 230, 222))
bg.paste(WHITE, (1, 1, 227, 3)); bg.paste(WHITE, (1, 1, 3, 219)); bg.paste(rgb("555555"), (3, 219, 229, 221)); bg.paste(rgb("555555"), (227, 3, 229, 221))
for x, y in ((0, 0), (1, 0), (0, 1), (229, 221), (228, 221), (229, 220), (229, 0), (228, 0), (229, 1), (0, 221), (1, 221), (0, 220)): bg.putpixel((x, y), NONE)
for x, y in ((1, 1), (228, 1), (1, 220), (228, 220)): bg.putpixel((x, y), BLACK)
bg.paste(BLACK, (8, 4, 222, 101)); bg.paste(BLACK, (7, 5, 223, 100))
bg.paste(rgb("555555"), (8, 5, 222, 100)); bg.paste(rgb("212121"), (10, 7, 220, 98)); bg.paste(rgb("555555"), (115, 7, 117, 98))
for row in range(3):
    for col in range(9): box(bg, 34 + 18 * col, 139 + 18 * row, 52 + 18 * col, 157 + 18 * row, rgb("8b8b8b"), rgb("373737"), WHITE)
for col in range(9): box(bg, 34 + 18 * col, 197, 52 + 18 * col, 215, rgb("8b8b8b"), rgb("373737"), WHITE)
image("hintergrund", bg); glyph(0x20, "hintergrund", 0)

# --- Knöpfe, Reihenfolge wie Page.Look
LOOKS = {"normal": ("8b8b8b", "ffffff", "373737"), "gesperrt": ("333333", "3c3c3c", "262626"), "gewaehlt": ("7778a0", "cdd0ff", "3c3e68"),
         "aktiv": ("8b8b8b", "80ff80", "208c30"), "aktiv_gewaehlt": ("7778a0", "80ff80", "208c30")}
for state, (name, colors) in enumerate(LOOKS.items()):
    img = Image.new("RGBA", (18, 18)); box(img, 0, 0, 18, 18, *map(rgb, colors)); image("knopf_" + name, img)
    for row in ROWS: glyph(0x30 + 8 * row + state, "knopf_" + name, top(row))

# --- Pyramiden: vier Lagen, von oben leuchten so viele wie die Stufe
for tier in range(1, 5):
    for lit in (0, 1):
        img = Image.new("RGBA", (20, 14))
        for layer in range(4):
            for y in range(3):
                half = (2, 4, 7, 10)[layer]
                for x in range(10 - half, 10 + half):
                    seam = y == 2 or (x + 2 * layer) % 4 == 3
                    on = lit and layer < tier
                    img.putpixel((x, 2 + 3 * layer + y), rgb(("1e9b50" if seam else "4be187") if on else ("17301f" if seam else "24472f") if lit else ("2c302d" if seam else "454a46")))
        for x in (9, 10):
            for y in (0, 1): img.putpixel((x, y), rgb("ffe650" if lit else "77735c"))
        image(f"pyramide_{tier}_{'an' if lit else 'aus'}", img); glyph(0x60 + 2 * (tier - 1) + lit, f"pyramide_{tier}_{'an' if lit else 'aus'}", top(tier - 1) + 2)

# --- Haken, Kreuz und Pfeile
CHECK = ["..........##", ".........###", "........###.", "##.....###..", "###...###...", ".###.###....", "..#####.....", "...###......", "....#......."]
CROSS = ["##.......##", "###.....###", ".###...###.", "..###.###..", "...#####...", "....###....", "...#####...", "..###.###..", ".###...###.", "###.....###", "##.......##"]
ARROW = ["....#", "...##", "..###", ".####", "..###", "...##", "....#"]
def outlined(rows, fill, edge):
    rows = ["." * (len(rows[0]) + 2)] + ["." + r + "." for r in rows] + ["." * (len(rows[0]) + 2)]
    near = lambda x, y: any(0 <= y + b < len(rows) and 0 <= x + a < len(rows[0]) and rows[y + b][x + a] == "#" for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))
    return art(["".join("#" if c == "#" else "o" if near(x, y) else "." for x, c in enumerate(r)) for y, r in enumerate(rows)], {"#": rgb(fill), "o": rgb(edge)})
image("haken", outlined(CHECK, "1fc71f", "0c4d0c")); image("haken_aus", outlined(CHECK, "555555", "262626")); image("kreuz", outlined(CROSS, "e02020", "5c0a0a"))
image("pfeil_links", outlined(ARROW, "e0e0e0", "000000")); image("pfeil_rechts", outlined([r[::-1] for r in ARROW], "e0e0e0", "000000"))
for row in ROWS: glyph(0x68 + row, "haken", top(row) + 4)
glyph(0x6E, "haken_aus", top(5) + 4); glyph(0x6F, "kreuz", top(5) + 3)
glyph(0x70, "pfeil_links", 89); glyph(0x71, "pfeil_rechts", 89)

# --- Schrift: dieselben Buchstaben wie im Spiel, aber für jede Höhe eigene Zeichen
sheets = [p for p in json.loads(game("font/include/default.json"))["providers"] if p["type"] == "bitmap"]
width = {}
for p in sheets:
    img = Image.open(io.BytesIO(game("textures/" + p["file"].split(":")[1]))).convert("RGBA")
    w, h = img.width // len(p["chars"][0]), img.height // len(p["chars"])
    for j, row in enumerate(p["chars"]):
        for i, c in enumerate(row):
            if c in WANTED and c not in width:
                bounds = img.crop((i * w, j * h, i * w + w, j * h + h)).getchannel("A").getbbox()
                width[c] = (int(0.5 + bounds[2] * p.get("height", 8) / h) + 1, p["file"])
letters = "".join(c for c in WANTED if c in width)
for n, y in enumerate(LINES):
    for p in sheets:
        chars = ["".join(chr(FIRST + 0x80 + n * len(letters) + letters.index(c)) if c in letters and width[c][1] == p["file"] else "\0" for c in row) for row in p["chars"]]
        if any(c != "\0" for row in chars for c in row): providers.append({**p, "ascent": p["ascent"] + 6 - y, "chars": chars})
last = FIRST + 0x80 + len(LINES) * len(letters)
assert last <= 0xF900
(ROOT / "src/main/resources/font.txt").write_text(letters + "\n" + "".join(chr(ord("0") + width[c][0]) for c in letters) + "\n", encoding="utf-8", newline="\n")
write("assets/minecraft/font/default.json", {"providers": providers})

# --- Symbole: Verweise auf die Bilder im Spiel, je einmal normal und einmal abgedunkelt
write("assets/minecraft/atlases/items.json", {"sources": [{"type": "minecraft:directory", "prefix": "mob_effect/", "source": "mob_effect"}]})
symbols = {"glide": "elytra", "launch": "wind_charge", "fly": "feather", "no_fall": "golden_boots", "no_hunger": "cooked_beef", "more_xp": "experience_bottle"}
symbols = {k: "minecraft:item/" + v for k, v in symbols.items()}
for name in sorted(jar.namelist()):
    if name.startswith("assets/minecraft/textures/mob_effect/") and name.endswith(".png"):
        effect = Path(name).stem
        symbols[effect] = "beaconplus:item/" + effect
        # Effektbilder sind 18 Pixel groß, Items 16. 1,125 stellt sie wieder pixelgenau dar.
        write(f"assets/beaconplus/models/item/{effect}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "minecraft:mob_effect/" + effect},
              "display": {"gui": {"scale": [1.125, 1.125, 1.125]}}})
for name, model in symbols.items():
    model = {"type": "minecraft:model", "model": model}
    write(f"assets/beaconplus/items/{name}.json", {"model": model, "oversized_in_gui": True})
    write(f"assets/beaconplus/items/{name}_dark.json", {"model": {**model, "tints": [{"type": "minecraft:constant", "value": 0x404040}]}, "oversized_in_gui": True})
write("assets/beaconplus/items/empty.json", {"model": {"type": "minecraft:empty"}})
write("pack.mcmeta", {"pack": {"description": "BeaconPlus", "min_format": 97, "max_format": 9999}})
print(len(letters), "Buchstaben,", len(symbols), "Symbole, letztes Zeichen", hex(last))
