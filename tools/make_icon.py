"""Renders the Agentic AI launcher icon: a glossy 3D robot head.

The adaptive foreground is drawn inside the 66dp safe circle (61% of the 108dp layer),
so no launcher mask — circle, squircle or teardrop — can crop the artwork.
"""
from __future__ import annotations

import math
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

SS = 4                      # supersample factor
DP = 108                    # adaptive icon layer size in dp
S = DP * SS                 # working canvas in px
SAFE_R = 33 * SS            # radius of the 66dp safe circle

GOLD_LIGHT = (255, 236, 178)
GOLD = (208, 168, 82)
GOLD_DARK = (122, 88, 30)
EMERALD_LIGHT = (150, 255, 226)
EMERALD = (31, 227, 174)
EMERALD_DARK = (5, 92, 74)
METAL_LIGHT = (126, 158, 152)
METAL = (52, 82, 78)
METAL_DARK = (12, 28, 26)
BG_INNER = (14, 78, 68)
BG_OUTER = (4, 16, 14)

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
PREVIEW = ROOT / "app/build/reports/icon"

DENSITIES = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
LEGACY_DP = 48


def lerp(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def vertical_gradient(size, stops):
    """stops: [(t, rgb), ...] with t ascending in 0..1."""
    w, h = size
    column = Image.new("RGB", (1, h))
    px = column.load()
    for y in range(h):
        t = y / max(1, h - 1)
        for i in range(len(stops) - 1):
            t0, c0 = stops[i]
            t1, c1 = stops[i + 1]
            if t0 <= t <= t1:
                px[0, y] = lerp(c0, c1, (t - t0) / max(1e-6, t1 - t0))
                break
        else:
            px[0, y] = stops[-1][1]
    return column.resize((w, h), Image.NEAREST)


def radial_glow(size, radius, color, alpha):
    small = 160
    img = Image.new("RGBA", (small, small), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    cx = cy = small / 2
    steps = 48
    for i in range(steps, 0, -1):
        r = radius / size[0] * small * i / steps
        a = int(alpha * (1 - i / steps) ** 1.6)
        draw.ellipse([cx - r, cy - r, cx + r, cy + r], fill=color + (a,))
    return img.resize(size, Image.LANCZOS)


def rounded_mask(size, boxes):
    """Union of rounded rectangles, in 108dp coordinates."""
    mask = Image.new("L", size, 0)
    draw = ImageDraw.Draw(mask)
    k = size[0] / DP
    for box, radius in boxes:
        draw.rounded_rectangle([v * k for v in box], radius=radius * k, fill=255)
    return mask


def robot_mask(size):
    """Head, side pods and antenna, kept inside the adaptive safe circle."""
    mask = rounded_mask(
        size,
        [
            ((31, 37, 77, 77), 13),
            ((24, 47, 32, 67), 4),
            ((76, 47, 84, 67), 4),
            ((52, 31, 56, 38), 2),
        ],
    )
    draw = ImageDraw.Draw(mask)
    k = size[0] / DP
    draw.ellipse([49 * k, 22 * k, 59 * k, 32 * k], fill=255)
    return mask


def visor_mask(size):
    return rounded_mask(size, [((37, 43, 71, 63), 8)])


def eye_mask(size):
    return rounded_mask(size, [((43, 50, 49, 56), 3), ((59, 50, 65, 56), 3)])


def grow(mask, px):
    """Dilate a mask by blurring and thresholding (no scipy needed)."""
    return mask.filter(ImageFilter.GaussianBlur(px)).point(lambda v: 255 if v > 96 else 0)


def clip(layer, shape):
    out = Image.new("RGBA", layer.size, (0, 0, 0, 0))
    out.paste(layer, (0, 0), shape)
    return out


def build_foreground() -> Image.Image:
    fg = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    mask = robot_mask((S, S))

    # Emerald bloom so the robot reads as lit from inside.
    glow = mask.filter(ImageFilter.GaussianBlur(7 * SS)).point(lambda v: int(v * 0.34))
    fg.paste(Image.new("RGBA", (S, S), EMERALD + (255,)), (0, 0), glow)

    # Contact shadow.
    shadow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    shadow.paste(Image.new("RGBA", (S, S), (0, 0, 0, 145)), (0, 5 * SS), mask)
    fg.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(5 * SS)))

    # Dark gold hairline keeps the silhouette readable on dark wallpapers.
    outline = grow(mask, 3.0 * SS)
    fg.paste(Image.new("RGBA", (S, S), (74, 52, 12, 255)), (0, 0), outline)

    # Polished gold rim, brighter at the top-left.
    rim = grow(mask, 2.4 * SS)
    rim_fill = vertical_gradient(
        (S, S), [(0.0, GOLD_LIGHT), (0.32, (250, 214, 132)), (0.62, GOLD), (1.0, GOLD_DARK)]
    ).convert("RGBA")
    rim_sheen = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(rim_sheen).polygon(
        [(28 * SS, 38 * SS), (62 * SS, 34 * SS), (38 * SS, 76 * SS), (26 * SS, 64 * SS)],
        fill=(255, 255, 255, 70),
    )
    rim_fill.alpha_composite(rim_sheen.filter(ImageFilter.GaussianBlur(6 * SS)))
    fg.paste(rim_fill, (0, 0), rim)

    # Brushed metal head, inset so the rim stays visible.
    body = mask.filter(ImageFilter.MinFilter(round(2.6 * SS) | 1))
    metal = vertical_gradient(
        (S, S),
        [(0.0, METAL_LIGHT), (0.22, (86, 120, 114)), (0.62, METAL), (1.0, METAL_DARK)],
    ).convert("RGBA")
    fg.paste(metal, (0, 0), body)

    # Recessed inner shadow under the rim.
    inner = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    inner.paste(Image.new("RGBA", (S, S), (0, 18, 16, 135)), (0, 2 * SS), mask)
    fg.alpha_composite(clip(inner.filter(ImageFilter.GaussianBlur(3 * SS)), body))

    # Broad specular highlight on the top-left of the helmet.
    spec = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(spec).ellipse([34 * SS, 38 * SS, 66 * SS, 52 * SS], fill=(255, 255, 255, 78))
    fg.alpha_composite(clip(spec.filter(ImageFilter.GaussianBlur(7 * SS)), body))

    # Diagonal facet for the 3D read.
    facet = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(facet).polygon(
        [(34 * SS, 72 * SS), (54 * SS, 39 * SS), (61 * SS, 39 * SS), (41 * SS, 74 * SS)],
        fill=(255, 255, 255, 16),
    )
    fg.alpha_composite(clip(facet, body))

    # Emerald bounce light along the bottom edge.
    bounce = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(bounce).ellipse([36 * SS, 62 * SS, 74 * SS, 78 * SS], fill=EMERALD + (80,))
    fg.alpha_composite(clip(bounce.filter(ImageFilter.GaussianBlur(5 * SS)), body))

    # Side pods get their own darker metal and a gold cap.
    pods = rounded_mask((S, S), [((24, 47, 32, 67), 4), ((76, 47, 84, 67), 4)])
    pod_fill = vertical_gradient(
        (S, S), [(0.0, (92, 124, 118)), (0.5, (38, 62, 58)), (1.0, (8, 20, 18))]
    ).convert("RGBA")
    fg.paste(pod_fill, (0, 0), pods)
    pod_rim = grow(pods, 1.6 * SS)
    fg.paste(Image.new("RGBA", (S, S), GOLD_DARK + (255,)), (0, 0), pod_rim)
    fg.paste(pod_fill, (0, 0), pods.filter(ImageFilter.MinFilter(round(1.2 * SS) | 1)))

    # Antenna stalk and glowing orb.
    stalk = rounded_mask((S, S), [((52, 31, 56, 38), 2)])
    fg.paste(Image.new("RGBA", (S, S), GOLD + (255,)), (0, 0), stalk)
    orb = Image.new("L", (S, S), 0)
    ImageDraw.Draw(orb).ellipse([49 * SS, 22 * SS, 59 * SS, 32 * SS], fill=255)
    orb_glow = orb.filter(ImageFilter.GaussianBlur(4 * SS)).point(lambda v: int(v * 0.9))
    fg.paste(Image.new("RGBA", (S, S), EMERALD_LIGHT + (255,)), (0, 0), orb_glow)
    orb_fill = radial_glow((S, S), 6 * SS, EMERALD, 255)
    fg.paste(orb_fill, (0, 0), orb)
    orb_highlight = Image.new("L", (S, S), 0)
    ImageDraw.Draw(orb_highlight).ellipse([51 * SS, 24 * SS, 54 * SS, 27 * SS], fill=255)
    fg.paste(Image.new("RGBA", (S, S), (255, 255, 255, 220)), (0, 0), orb_highlight)

    # Visor: dark glass with a gold bezel.
    visor = visor_mask((S, S))
    bezel = grow(visor, 2.2 * SS)
    fg.paste(Image.new("RGBA", (S, S), GOLD_DARK + (255,)), (0, 0), bezel)
    glass = vertical_gradient(
        (S, S), [(0.0, (10, 38, 35)), (0.45, (4, 20, 18)), (1.0, (2, 9, 8))]
    ).convert("RGBA")
    fg.paste(glass, (0, 0), visor)

    # Visor inner glow and glossy reflection.
    visor_glow = visor.filter(ImageFilter.GaussianBlur(3 * SS)).point(lambda v: int(v * 0.35))
    fg.paste(Image.new("RGBA", (S, S), EMERALD_DARK + (255,)), (0, 0), visor_glow)
    gloss = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(gloss).polygon(
        [(39 * SS, 45 * SS), (69 * SS, 45 * SS), (55 * SS, 55 * SS), (39 * SS, 55 * SS)],
        fill=(255, 255, 255, 26),
    )
    fg.alpha_composite(clip(gloss.filter(ImageFilter.GaussianBlur(2 * SS)), visor))

    # Glowing eyes.
    eyes = eye_mask((S, S))
    eye_glow = eyes.filter(ImageFilter.GaussianBlur(4 * SS)).point(lambda v: int(v * 0.95))
    fg.paste(Image.new("RGBA", (S, S), EMERALD_LIGHT + (255,)), (0, 0), eye_glow)
    eye_fill = vertical_gradient(
        (S, S), [(0.0, (220, 255, 246)), (0.45, EMERALD_LIGHT), (1.0, EMERALD)]
    ).convert("RGBA")
    fg.paste(eye_fill, (0, 0), eyes)
    eye_highlight = Image.new("L", (S, S), 0)
    draw = ImageDraw.Draw(eye_highlight)
    draw.ellipse([44 * SS, 51 * SS, 46 * SS, 53 * SS], fill=255)
    draw.ellipse([60 * SS, 51 * SS, 62 * SS, 53 * SS], fill=255)
    fg.paste(Image.new("RGBA", (S, S), (255, 255, 255, 235)), (0, 0), eye_highlight)

    # Small mouth line.
    mouth = rounded_mask((S, S), [((51, 59, 57, 60), 1)])
    fg.paste(Image.new("RGBA", (S, S), EMERALD + (220,)), (0, 0), mouth)

    # Two tiny bolts on the helmet.
    bolts = Image.new("L", (S, S), 0)
    draw = ImageDraw.Draw(bolts)
    draw.ellipse([34 * SS, 40 * SS, 37 * SS, 43 * SS], fill=255)
    draw.ellipse([71 * SS, 40 * SS, 74 * SS, 43 * SS], fill=255)
    fg.paste(Image.new("RGBA", (S, S), GOLD_LIGHT + (255,)), (0, 0), bolts)

    return fg


def build_background() -> Image.Image:
    base = vertical_gradient(
        (S, S), [(0.0, (18, 92, 80)), (0.55, BG_INNER), (1.0, BG_OUTER)]
    ).convert("RGBA")
    base.alpha_composite(radial_glow((S, S), 62 * SS, EMERALD, 70))
    vignette = radial_glow((S, S), 120 * SS, (0, 0, 0), 120)
    base.alpha_composite(vignette)
    return base


def mask_preview(name: str, bg: Image.Image, fg: Image.Image, kind: str, px: int = 384):
    canvas = Image.alpha_composite(bg, fg).resize((px, px), Image.LANCZOS)
    mask = Image.new("L", (px, px), 0)
    draw = ImageDraw.Draw(mask)
    if kind == "circle":
        draw.ellipse([0, 0, px - 1, px - 1], fill=255)
    elif kind == "squircle":
        n = 4.0
        half = px / 2
        for y in range(px):
            for x in range(px):
                dx = abs((x + 0.5 - half) / half)
                dy = abs((y + 0.5 - half) / half)
                if dx ** n + dy ** n <= 1.0:
                    mask.putpixel((x, y), 255)
    else:  # rounded square (teardrop-ish launcher style)
        draw.rounded_rectangle([0, 0, px - 1, px - 1], radius=int(px * 0.28), fill=255)
    out = Image.new("RGBA", (px, px), (0, 0, 0, 0))
    out.paste(canvas, (0, 0), mask)
    PREVIEW.mkdir(parents=True, exist_ok=True)
    out.save(PREVIEW / f"{name}.png")


def main() -> None:
    fg = build_foreground()
    bg = build_background()

    # Objective check: nothing may leave the safe circle.
    alpha = fg.getchannel("A")
    solid = soft = 0.0
    bbox = alpha.getbbox()
    for y in range(0, S, 2):
        for x in range(0, S, 2):
            value = alpha.getpixel((x, y))
            if value > 8:
                d = math.hypot(x - S / 2, y - S / 2)
                soft = max(soft, d)
                if value >= 200:
                    solid = max(solid, d)
    print(
        f"foreground bbox={bbox} solid_radius={solid / SS:.1f}dp "
        f"halo_radius={soft / SS:.1f}dp (safe {SAFE_R / SS:.0f}dp)",
    )
    # Only the artwork must stay inside the mask; the translucent halo may bleed.
    assert solid <= SAFE_R, "artwork leaves the adaptive safe circle"

    composed = Image.alpha_composite(bg, fg)
    mono = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    mono.paste((255, 255, 255, 255), (0, 0), robot_mask((S, S)))

    for density, scale in DENSITIES.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        layer_px = round(DP * scale)
        fg.resize((layer_px, layer_px), Image.LANCZOS).save(folder / "ic_launcher_foreground.png")
        mono.resize((layer_px, layer_px), Image.LANCZOS).save(folder / "ic_launcher_monochrome.png")

        legacy_px = round(LEGACY_DP * scale)
        icon = composed.resize((legacy_px, legacy_px), Image.LANCZOS)
        icon.save(folder / "ic_launcher.png")

        round_icon = Image.new("RGBA", (legacy_px, legacy_px), (0, 0, 0, 0))
        circle = Image.new("L", (legacy_px * 4, legacy_px * 4), 0)
        ImageDraw.Draw(circle).ellipse([0, 0, legacy_px * 4 - 1, legacy_px * 4 - 1], fill=255)
        round_icon.paste(icon, (0, 0), circle.resize((legacy_px, legacy_px), Image.LANCZOS))
        round_icon.save(folder / "ic_launcher_round.png")

    for kind in ("circle", "squircle", "rounded"):
        mask_preview(f"mask-{kind}", bg, fg, kind)
    composed.resize((384, 384), Image.LANCZOS).save(PREVIEW / "full-bleed.png")
    print("icons written")


if __name__ == "__main__":
    main()
