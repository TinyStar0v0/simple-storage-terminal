from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(r'C:\Users\lenovo\Documents\deepseek-harness\default-workspace\scterm')
TEX = ROOT / 'src' / 'assets' / 'simpleterminal' / 'textures' / 'blocks'
OUT = ROOT / 'logo'
OUT.mkdir(exist_ok=True)

S = 2048
img = Image.new('RGBA', (S, S), (0, 0, 0, 0))

# ---- isometric geometry -------------------------------------------------
cx = S // 2
top_y = 360
s = 720.0
half_w = s * 0.8660254
half_h = s * 0.5
T = (cx, top_y)
R = (cx + half_w, top_y + half_h)
B = (cx, top_y + 2 * half_h)
L = (cx - half_w, top_y + half_h)
L2 = (L[0], L[1] + s)
B2 = (B[0], B[1] + s)
R2 = (R[0], R[1] + s)

# soft shadow under the cube
shadow = Image.new('RGBA', (S, S), (0, 0, 0, 0))
sd = ImageDraw.Draw(shadow)
sd.ellipse([cx - 470, B2[1] - 55, cx + 470, B2[1] + 95], fill=(0, 0, 0, 150))
shadow = shadow.filter(ImageFilter.GaussianBlur(38))
img = Image.alpha_composite(img, shadow)

# soft green terminal glow in front of the left face
glow = Image.new('RGBA', (S, S), (0, 0, 0, 0))
gd = ImageDraw.Draw(glow)
gd.ellipse([L[0] + 110, L[1] + 120, B[0] + 20, B[1] + 260], fill=(40, 255, 130, 95))
glow = glow.filter(ImageFilter.GaussianBlur(90))
img = Image.alpha_composite(img, glow)


def tex(name):
    return np.asarray(Image.open(TEX / name).convert('RGBA'), dtype=np.float32)


def draw_parallelogram(base, texture, tl, tr, bl, shade):
    """Map the 16x16 texture to a parallelogram: tl + u*(tr-tl) + v*(bl-tl)."""
    ax, ay = tr[0] - tl[0], tr[1] - tl[1]
    bx, by = bl[0] - tl[0], bl[1] - tl[1]
    br = (tr[0] + bl[0] - tl[0], tr[1] + bl[1] - tl[1])
    minx = int(max(0, min(tl[0], tr[0], bl[0], br[0]) - 2))
    maxx = int(min(S, max(tl[0], tr[0], bl[0], br[0]) + 2))
    miny = int(max(0, min(tl[1], tr[1], bl[1], br[1]) - 2))
    maxy = int(min(S, max(tl[1], tr[1], bl[1], br[1]) + 2))
    yy, xx = np.mgrid[miny:maxy, minx:maxx]
    px = xx - tl[0]
    py = yy - tl[1]
    det = ax * by - bx * ay
    u = (px * by - bx * py) / det
    v = (ax * py - px * ay) / det
    inside = (u >= 0) & (u <= 1) & (v >= 0) & (v <= 1)
    if not inside.any():
        return
    h, w = texture.shape[:2]
    tx = np.clip((u * w).astype(np.int32), 0, w - 1)
    ty = np.clip((v * h).astype(np.int32), 0, h - 1)
    sample = texture[ty, tx]
    rgb = sample[..., :3] * shade
    alpha = (sample[..., 3] / 255.0) * inside
    alpha = np.clip(alpha, 0, 1)

    region = np.asarray(base.crop((minx, miny, maxx, maxy)), dtype=np.float32)
    dst_a = region[..., 3] / 255.0
    src_a = alpha
    out_a = src_a + dst_a * (1 - src_a)
    for c in range(3):
        out_c = (rgb[..., c] * src_a + region[..., c] * dst_a * (1 - src_a)) / np.maximum(out_a, 1e-6)
    out_rgb = np.stack([
        (rgb[..., 0] * src_a + region[..., 0] * dst_a * (1 - src_a)) / np.maximum(out_a, 1e-6),
        (rgb[..., 1] * src_a + region[..., 1] * dst_a * (1 - src_a)) / np.maximum(out_a, 1e-6),
        (rgb[..., 2] * src_a + region[..., 2] * dst_a * (1 - src_a)) / np.maximum(out_a, 1e-6),
    ], axis=-1)
    out = np.concatenate([np.clip(out_rgb, 0, 255), (np.clip(out_a, 0, 1) * 255)[..., None]], axis=-1).astype(np.uint8)
    base.paste(Image.fromarray(out, 'RGBA'), (minx, miny))


def draw_triangle(base, texture, p0, p1, p2, uv0, uv1, uv2, shade):
    minx = int(max(0, min(p0[0], p1[0], p2[0]) - 2))
    maxx = int(min(S, max(p0[0], p1[0], p2[0]) + 2))
    miny = int(max(0, min(p0[1], p1[1], p2[1]) - 2))
    maxy = int(min(S, max(p0[1], p1[1], p2[1]) + 2))
    yy, xx = np.mgrid[miny:maxy, minx:maxx]
    px = xx - p0[0]
    py = yy - p0[1]
    ax, ay = p1[0] - p0[0], p1[1] - p0[1]
    bx, by = p2[0] - p0[0], p2[1] - p0[1]
    det = ax * by - bx * ay
    u = (px * by - bx * py) / det
    v = (ax * py - px * ay) / det
    a = 1.0 - u - v
    # Barycentric inside test
    eps = 0.0001
    inside = (u >= -eps) & (v >= -eps) & (a >= -eps)
    if not inside.any():
        return
    # UV interpolation (triangle UVs are in 0..1)
    uu = uv0[0] * a + uv1[0] * u + uv2[0] * v
    vv = uv0[1] * a + uv1[1] * u + uv2[1] * v
    h, w = texture.shape[:2]
    tx = np.clip((uu * w).astype(np.int32), 0, w - 1)
    ty = np.clip((vv * h).astype(np.int32), 0, h - 1)
    sample = texture[ty, tx]
    rgb = sample[..., :3] * shade
    alpha = (sample[..., 3] / 255.0) * inside
    alpha = np.clip(alpha, 0, 1)
    region = np.asarray(base.crop((minx, miny, maxx, maxy)), dtype=np.float32)
    dst_a = region[..., 3] / 255.0
    src_a = alpha
    out_a = src_a + dst_a * (1 - src_a)
    out_rgb = np.stack([
        (rgb[..., c] * src_a + region[..., c] * dst_a * (1 - src_a)) / np.maximum(out_a, 1e-6)
        for c in range(3)
    ], axis=-1)
    out = np.concatenate([np.clip(out_rgb, 0, 255), (np.clip(out_a, 0, 1) * 255)[..., None]], axis=-1).astype(np.uint8)
    base.paste(Image.fromarray(out, 'RGBA'), (minx, miny))


front = tex('terminal_front.png')
side = tex('terminal_side.png')
top = tex('terminal_top.png')

# top diamond split into two triangles
draw_triangle(img, top, T, R, B, (0.0, 0.0), (1.0, 0.0), (1.0, 1.0), 1.0)
draw_triangle(img, top, T, B, L, (0.0, 0.0), (1.0, 1.0), (0.0, 1.0), 1.0)

# left/front face and right/side face
draw_parallelogram(img, front, L, B, L2, 0.96)
draw_parallelogram(img, side, B, R, B2, 0.72)

# crisp pixel-art edge lines
d = ImageDraw.Draw(img)
edge = (18, 20, 24, 255)
w = 5
d.line([T, R, B, L, T], fill=edge, width=w, joint='curve')
d.line([L, L2, B2, B], fill=edge, width=w, joint='curve')
d.line([B, B2, R2, R], fill=edge, width=w, joint='curve')
# subtle top highlight
d.line([T, L, B, R, T], fill=(210, 222, 230, 120), width=2, joint='curve')

# save the full-resolution render, then downscale for a clean logo
img.save(OUT / 'terminal_logo_2048.png')
logo = img.resize((1024, 1024), Image.LANCZOS)
logo.save(OUT / 'terminal_logo_1024.png')
logo.resize((512, 512), Image.LANCZOS).save(OUT / 'terminal_logo_512.png')
print(OUT / 'terminal_logo_1024.png')

