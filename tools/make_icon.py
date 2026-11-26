"""Renders the Agentic AI launcher icon.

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
GLASS_TOP = (150, 250, 224)
GLASS_MID = (26, 176, 146)
GLASS_BOTTOM = (5, 74, 60)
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


def bubble_mask(size):
    """Rounded speech bubble with a tail, kept inside the safe circle."""
    mask = Image.new("L", size, 0)
    draw = ImageDraw.Draw(mask)
    k = size[0] / DP
    draw.rounded_rectangle([25 * k, 30 * k, 83 * k, 70 * k], radius=15 * k, fill=255)
    draw.polygon([(38 * k, 64 * k), (58 * k, 64 * k), (45 * k, 80 * k)], fill=255)
    return mask


def grow(mask, px):
    """Dilate a mask by blurring and thresholding (no scipy needed)."""
    return mask.filter(ImageFilter.GaussianBlur(px)).point(lambda v: 255 if v > 96 else 0)


def build_foreground() -> Image.Image:
    fg = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    mask = bubble_mask((S, S))

    def clip(layer: Image.Image, shape: Image.Image) -> Image.Image:
        out = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        out.paste(layer, (0, 0), shape)
        return out

    # emerald bloom so the bubble reads as lit from inside
    glow = mask.filter(ImageFilter.GaussianBlur(7 * SS)).point(lambda v: int(v * 0.32))
    fg.paste(Image.new("RGBA", (S, S), (31, 227, 174, 255)), (0, 0), glow)

    # contact shadow
    shadow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    shadow.paste(Image.new("RGBA", (S, S), (0, 0, 0, 130)), (0, 5 * SS), mask)
    fg.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(5 * SS)))

    # dark gold hairline keeps the silhouette readable on dark wallpapers
    outline = grow(mask, 3.0 * SS)
    fg.paste(Image.new("RGBA", (S, S), (74, 52, 12, 255)), (0, 0), outline)

    # gold rim, brighter at the top-left like a polished metal edge
    rim = grow(mask, 2.4 * SS)
    rim_fill = vertical_gradient(
        (S, S), [(0.0, GOLD_LIGHT), (0.32, (250, 214, 132)), (0.62, GOLD), (1.0, GOLD_DARK)]
    ).convert("RGBA")
    rim_sheen = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(rim_sheen).polygon(
        [(24 * SS, 30 * SS), (60 * SS, 26 * SS), (34 * SS, 74 * SS), (22 * SS, 62 * SS)],
        fill=(255, 255, 255, 60),
    )
    rim_fill.alpha_composite(rim_sheen.filter(ImageFilter.GaussianBlur(6 * SS)))
    fg.paste(rim_fill, (0, 0), rim)

    # glass body, inset so the rim stays visible
    body = mask.filter(ImageFilter.MinFilter(round(2.6 * SS) | 1))
    glass = vertical_gradient(
        (S, S), [(0.0, (186, 255, 236)), (0.28, GLASS_MID), (0.72, (12, 128, 106)), (1.0, GLASS_BOTTOM)]
    ).convert("RGBA")
    fg.paste(glass, (0, 0), body)

    # recessed inner shadow just under the rim
    inner = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    inner.paste(Image.new("RGBA", (S, S), (0, 24, 20, 120)), (0, 2 * SS), mask)
    fg.alpha_composite(clip(inner.filter(ImageFilter.GaussianBlur(3 * SS)), body))

    # broad specular highlight, top-left
    spec = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(spec).ellipse([31 * SS, 35 * SS, 69 * SS, 55 * SS], fill=(255, 255, 255, 62))
    fg.alpha_composite(clip(spec.filter(ImageFilter.GaussianBlur(8 * SS)), body))

    # diagonal facet for the glass read
    facet = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(facet).polygon(
        [(31 * SS, 66 * SS), (51 * SS, 33 * SS), (58 * SS, 33 * SS), (38 * SS, 68 * SS)],
        fill=(255, 255, 255, 12),
    )
    fg.alpha_composite(clip(facet, body))

    # emerald bounce light at the bottom edge
    bounce = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(bounce).ellipse([34 * SS, 58 * SS, 78 * SS, 74 * SS], fill=(24, 214, 170, 70))
    fg.alpha_composite(clip(bounce.filter(ImageFilter.GaussianBlur(5 * SS)), body))

    # soft top glow where the light catches the glass
    top = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(top).ellipse([30 * SS, 30 * SS, 78 * SS, 42 * SS], fill=(255, 252, 235, 80))
    fg.alpha_composite(clip(top.filter(ImageFilter.GaussianBlur(4 * SS)), body))
    return fg


def build_background() -> Image.Image:
    base = vertical_gradient(
        (S, S), [(0.0, (18, 92, 80)), (0.55, BG_INNER), (1.0, BG_OUTER)]
    ).convert("RGBA")
    base.alpha_composite(radial_glow((S, S), 62 * SS, (31, 227, 174), 70))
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

    # objective check: nothing may leave the safe circle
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
    mono.paste((255, 255, 255, 255), (0, 0), bubble_mask((S, S)))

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
