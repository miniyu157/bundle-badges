"""Run with Python 3 and Pillow. Add a foreground mask for each sprite."""

from pathlib import Path

from PIL import Image

SPRITES = Path(__file__).resolve().parents[1] / "src/main/resources/assets/bundle_badges/textures/gui/sprites"

ICONS = {
    "settings": (
        "..............",
        "..###.........",
        "###.##########",
        "..###.........",
        "..............",
        ".........###..",
        "##########.###",
        ".........###..",
        "..............",
        "...###........",
        "####.#########",
        "...###........",
        "..............",
        "..............",
    ),
}

FLAT_ICONS = {
    "info": (
        "#aaaaaa",
        (
            "..#####..",
            ".#.....#.",
            "#...#...#",
            "#.......#",
            "#...#...#",
            "#...#...#",
            "#...#...#",
            ".#.....#.",
            "..#####..",
        ),
    ),
}


def render(rows):
    if len(rows) != 14 or any(len(row) != 14 or set(row) - {".", "#"} for row in rows):
        raise ValueError("Expected 14 rows of 14 pixels using '.' and '#'")
    sprite = Image.new("RGBA", (15, 15))
    mask = Image.new("L", (14, 14))
    mask.putdata([255 if pixel == "#" else 0 for row in rows for pixel in row])
    sprite.paste("#353535", (1, 1, 15, 15), mask)
    sprite.paste("#ffffff", (0, 0, 14, 14), mask)
    return sprite


def render_flat(color, rows):
    height = len(rows)
    width = len(rows[0]) if height else 0
    if not width or any(len(row) != width or set(row) - {".", "#"} for row in rows):
        raise ValueError("Expected rectangular rows using '.' and '#'")
    sprite = Image.new("RGBA", (width, height))
    mask = Image.new("L", (width, height))
    mask.putdata([255 if pixel == "#" else 0 for row in rows for pixel in row])
    sprite.paste(color, (0, 0, width, height), mask)
    return sprite


if __name__ == "__main__":
    for name, rows in ICONS.items():
        path = SPRITES / f"{name}.png"
        render(rows).save(path)
        print(f"{name} -> {path}")
    for name, (color, rows) in FLAT_ICONS.items():
        path = SPRITES / f"{name}.png"
        render_flat(color, rows).save(path)
        print(f"{name} -> {path}")
