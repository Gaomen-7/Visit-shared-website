#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成 seed.sql 引用的本地演示图包（/uploads/seed/*.jpg）。

为什么需要：seed.sql 中的 cover_img / img_url / avatar 都是 /uploads/seed/... 相对路径，
P0 阶段这些文件不在仓库里，前端只能靠 SafeImage 兜底，控制台会出现一串资源 404。
本脚本用 Pillow 纯本地绘制 36 张视觉可区分的演示 JPG（无外网、无版权素材依赖），
落盘到 backend/uploads/seed/ 并随仓库提交，实现「clone 后直接开箱演示、0 破图、0 404」。

约束：
  * 每张必须是以 FF D8 FF 开头的真实 JPEG（与扩展名一致）；
  * 单张 ≤ 80 KB，整包 ≤ 2.5 MB（超出时自动降低 JPEG 质量重新压缩）；
  * 封面 / 目的地 / 轮播统一 800×500（轮播 1200×420），头像 200×200。

用法（仓库根目录）：
    python scripts/generate_seed_images.py
"""

from __future__ import annotations

import io
import math
import os
import random
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(REPO_ROOT, "backend", "uploads", "seed")

FONT_BOLD = r"C:\Windows\Fonts\msyhbd.ttc"
FONT_REG = r"C:\Windows\Fonts\msyh.ttc"
FONT_SIMHEI = r"C:\Windows\Fonts\simhei.ttf"

MAX_SINGLE_KB = 80
AVATAR_MAX_KB = 20
MAX_TOTAL_KB = 2500


# ---------------------------------------------------------------------------
# 基础工具
# ---------------------------------------------------------------------------

def C(value: str):
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))


def lerp(c1, c2, t):
    return tuple(int(round(c1[i] + (c2[i] - c1[i]) * t)) for i in range(3))


def darken(c, f):
    c = C(c) if isinstance(c, str) else c
    return tuple(max(0, int(v * (1 - f))) for v in c)


def lighten(c, f):
    c = C(c) if isinstance(c, str) else c
    return tuple(min(255, int(v + (255 - v) * f)) for v in c)


def vgrad(w, h, stops):
    """竖直多段渐变：stops = [(pos 0..1, '#hex'), ...]。"""
    parsed = [(pos, C(col) if isinstance(col, str) else col) for pos, col in stops]
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    for y in range(h):
        t = y / max(1, h - 1)
        col = parsed[-1][1]
        for i in range(len(parsed) - 1):
            p0, c0 = parsed[i]
            p1, c1 = parsed[i + 1]
            if p0 <= t <= p1:
                col = lerp(c0, c1, (t - p0) / max(1e-6, p1 - p0))
                break
        d.line([(0, y), (w, y)], fill=col)
    return img


def soft_glow(img, cx, cy, r, color, strength=120, blur=None):
    """径向柔光（日出 / 月光 / 灯火光晕）。"""
    overlay = Image.new("RGBA", img.size, (0, 0, 0, 0))
    od = ImageDraw.Draw(overlay)
    steps = 16
    rgb = C(color) if isinstance(color, str) else color
    for i in range(steps):
        tt = (i + 1) / steps
        rad = r * (1 - 0.78 * tt)
        alpha = int(strength * (tt ** 2) / steps * 2.2)
        od.ellipse([cx - rad, cy - rad, cx + rad, cy + rad], fill=rgb + (min(255, alpha),))
    overlay = overlay.filter(ImageFilter.GaussianBlur(blur if blur is not None else max(2, r / 5)))
    img.paste(overlay, (0, 0), overlay)


def soft_clouds(img, w, h, bands, color="#ffffff", strength=70):
    """bands = [(cx, cy, rx, ry), ...] 柔焦云团。"""
    overlay = Image.new("RGBA", img.size, (0, 0, 0, 0))
    od = ImageDraw.Draw(overlay)
    rgb = C(color) if isinstance(color, str) else color
    for cx, cy, rx, ry in bands:
        od.ellipse([cx * w - rx * w, cy * h - ry * h, cx * w + rx * w, cy * h + ry * h],
                   fill=rgb + (strength,))
    overlay = overlay.filter(ImageFilter.GaussianBlur(max(6, w // 80)))
    img.paste(overlay, (0, 0), overlay)


def soft_mist(img, w, h, bands, color="#ffffff", strength=95, blur=None):
    overlay = Image.new("RGBA", img.size, (0, 0, 0, 0))
    od = ImageDraw.Draw(overlay)
    rgb = C(color) if isinstance(color, str) else color
    for x0, x1, y, ry in bands:
        od.ellipse([x0 * w, y * h - ry * h, x1 * w, y * h + ry * h], fill=rgb + (strength,))
    overlay = overlay.filter(ImageFilter.GaussianBlur(blur if blur is not None else max(8, h // 30)))
    img.paste(overlay, (0, 0), overlay)


# ---------------------------------------------------------------------------
# 地貌
# ---------------------------------------------------------------------------

def draw_ridge(d, w, base_y, amp, color, seed, freq=1.5, bottom=None):
    rnd = random.Random(seed)
    p = [rnd.uniform(0, math.tau) for _ in range(3)]
    bottom = bottom if bottom is not None else base_y
    pts = [(0, bottom)]
    for x in range(0, w + 1, 4):
        t = x / w
        y = base_y - amp * (0.60 * math.sin(t * freq * math.tau + p[0])
                            + 0.26 * math.sin(t * freq * 2.2 * math.tau + p[1])
                            + 0.14 * math.sin(t * freq * 4.3 * math.tau + p[2]))
        pts.append((x, y))
    pts.append((w, bottom))
    d.polygon(pts, fill=color)


def draw_peaks(d, w, base_y, peaks, color, snow=None, bottom=None):
    """高斯峰群：peaks = [(cx_px, height_px, width_px), ...]。snow 给出雪顶颜色。"""
    bottom = bottom if bottom is not None else base_y
    pts = [(0, bottom)]
    for x in range(0, w + 1, 2):
        y = base_y
        for cx, ph, pw in peaks:
            e = math.exp(-((x - cx) / pw) ** 2)
            y = min(y, base_y - ph * e)
        pts.append((x, y))
    pts.append((w, bottom))
    d.polygon(pts, fill=color)

    if snow:
        for cx, ph, pw in peaks:
            apex = (cx, base_y - ph * 0.99)
            ly = base_y - ph * 0.60
            lx, rx = cx - pw * 0.42, cx + pw * 0.42
            poly = [apex, (rx, ly)]
            n = 4
            for i in range(1, n * 2):
                t = i / (n * 2)
                x = rx + (lx - rx) * t
                yy = ly + (ph * 0.07 if i % 2 == 0 else -ph * 0.03)
                poly.append((x, yy))
            poly.append((lx, ly))
            d.polygon(poly, fill=snow)


def draw_water_glints(d, w, h, horizon, sun_x, color, seed=7, count=110):
    rnd = random.Random(seed)
    for _ in range(count):
        t = rnd.random() ** 1.7
        y = horizon + 3 + t * (h - horizon - 8)
        length = rnd.uniform(0.018, 0.10) * w * (0.35 + 1.0 * t)
        x = sun_x * w + rnd.gauss(0, w * 0.11 * (0.45 + 1.5 * t))
        d.line([(x - length / 2, y), (x + length / 2, y)], fill=color, width=rnd.choice([1, 1, 2]))


def draw_sun_reflection(d, w, h, horizon, sun_x, color, seed=3):
    rnd = random.Random(seed)
    for i in range(46):
        t = i / 45
        y = horizon + 4 + t * (h - horizon - 10)
        half = (0.015 + 0.085 * t) * w * (0.55 + 0.45 * math.sin(t * 9 + rnd.random()))
        jitter = rnd.uniform(-0.012, 0.012) * w
        d.line([(sun_x * w + jitter - half, y), (sun_x * w + jitter + half, y)], fill=color, width=2 if t < 0.6 else 3)


def draw_birds(d, w, h, points, color, size=1.0):
    for fx, fy, s in points:
        cx, cy = fx * w, fy * h
        r = 10 * s * size
        d.arc([cx - r * 2, cy - r, cx, cy + r * 0.6], 200, 340, fill=color, width=max(2, int(2 * size)))
        d.arc([cx, cy - r, cx + r * 2, cy + r * 0.6], 200, 340, fill=color, width=max(2, int(2 * size)))


# ---------------------------------------------------------------------------
# 剪影道具
# ---------------------------------------------------------------------------

def prop_palm(d, w, h, color, x, base, height, lean=0.2):
    bx, by = x * w, base * h
    hh = height * h
    pts = []
    for i in range(0, 25):
        t = i / 24
        pts.append((bx + lean * hh * 0.38 * (t ** 1.7), by - hh * t))
    d.line(pts, fill=color, width=max(5, int(hh * 0.042)))
    tx, ty = pts[-1]
    for ang in (-170, -148, -118, -86, -54, -22, 12, 168):
        a = math.radians(ang)
        flen = hh * 0.56
        fpts = []
        for i in range(0, 17):
            t = i / 16
            fpts.append((tx + math.cos(a) * flen * t,
                         ty + math.sin(a) * flen * t + (t ** 2) * flen * 0.42))
        for i in range(len(fpts) - 1):
            tt = i / (len(fpts) - 1)
            wd = max(2, int(hh * 0.050 * (1 - tt * 0.82)))
            d.line([fpts[i], fpts[i + 1]], fill=color, width=wd)
    # 椰子
    for dx, dy in ((-0.012, 0.0), (0.014, 0.008)):
        rr = max(4, int(hh * 0.026))
        d.ellipse([tx + dx * w - rr, ty + dy * h - rr, tx + dx * w + rr, ty + dy * h + rr], fill=color)


def prop_pagoda(d, w, h, color, x, base, height, width=0.18, tiers=5):
    cx, by = x * w, base * h
    hh = height * h
    bw = width * w
    tier_h = hh / tiers
    y = by
    for i in range(tiers):
        tw = bw * (1 - i * 0.12)
        body_h = tier_h * 0.54
        d.rectangle([cx - tw * 0.30, y - body_h, cx + tw * 0.30, y], fill=color)
        ry = y - body_h
        d.polygon([(cx - tw * 0.58, ry + 2), (cx + tw * 0.58, ry + 2),
                   (cx + tw * 0.66, ry - tier_h * 0.12),
                   (cx + tw * 0.28, ry - tier_h * 0.46),
                   (cx - tw * 0.28, ry - tier_h * 0.46),
                   (cx - tw * 0.66, ry - tier_h * 0.12)], fill=color)
        y = ry - tier_h * 0.46
    d.line([(cx, y), (cx, y - tier_h * 0.95)], fill=color, width=max(3, int(hh * 0.022)))
    rr = max(3, int(hh * 0.018))
    d.ellipse([cx - rr, y - tier_h * 0.95 - rr, cx + rr, y - tier_h * 0.95 + rr], fill=color)


def prop_citywall(d, w, h, color, x0, x1, base, height, merlons=18, gate_x=None, gate_color=None):
    xa, xb, by, hh = x0 * w, x1 * w, base * h, height * h
    d.rectangle([xa, by - hh, xb, by], fill=color)
    mw = (xb - xa) / (merlons * 2 - 1)
    for i in range(merlons):
        mx = xa + i * 2 * mw
        d.rectangle([mx, by - hh - mw * 0.95, mx + mw * 1.06, by - hh], fill=color)
    # 城墙砖缝
    edge = lighten(color, 0.10)
    for row in range(1, 4):
        yy = by - hh * row / 4
        d.line([(xa + 4, yy), (xb - 4, yy)], fill=darken(color, 0.10), width=1)
    if gate_x is not None and gate_color is not None:
        gx = gate_x * w
        gw = hh * 0.34
        gh = hh * 0.62
        d.rectangle([gx - gw / 2, by - gh, gx + gw / 2, by], fill=gate_color)
        d.pieslice([gx - gw / 2, by - gh - gw / 2, gx + gw / 2, by - gh + gw / 2], 180, 360, fill=gate_color)


def prop_roof(d, w, h, color, x, base, width, height, wall=None):
    cx, by = x * w, base * h
    ww, hh = width * w, height * h
    if wall is not None:
        d.rectangle([cx - ww * 0.42, by - hh * 0.98, cx + ww * 0.42, by + hh * 0.25], fill=wall)
    d.polygon([(cx - ww * 0.24, by - hh * 1.02), (cx + ww * 0.24, by - hh * 1.02),
               (cx + ww * 0.52, by - hh * 0.36), (cx + ww * 0.68, by - hh * 0.46),
               (cx + ww * 0.52, by - hh * 0.06), (cx - ww * 0.52, by - hh * 0.06),
               (cx - ww * 0.68, by - hh * 0.46), (cx - ww * 0.52, by - hh * 0.36)], fill=color)


def prop_island(d, w, h, color, x, base, width, height):
    cx, by = x * w, base * h
    ww, hh = width * w, height * h
    pts = []
    for i in range(0, 31):
        t = math.pi * i / 30
        pts.append((cx + math.cos(math.pi - t) * ww / 2, by - math.sin(t) * hh))
    d.polygon(pts + [(cx + ww / 2, by), (cx - ww / 2, by)], fill=color)


def prop_sailboat(d, w, h, color, x, base, size, sail=None):
    cx, by = x * w, base * h
    s = size * h
    d.polygon([(cx - s * 0.55, by - s * 0.10), (cx + s * 0.55, by - s * 0.10),
               (cx + s * 0.36, by + s * 0.06), (cx - s * 0.36, by + s * 0.06)], fill=color)
    d.line([(cx, by - s * 0.10), (cx, by - s * 0.95)], fill=color, width=max(2, int(s * 0.035)))
    sc = sail if sail is not None else color
    d.polygon([(cx + s * 0.04, by - s * 0.92), (cx + s * 0.52, by - s * 0.22), (cx + s * 0.04, by - s * 0.22)], fill=sc)
    d.polygon([(cx - s * 0.04, by - s * 0.80), (cx - s * 0.36, by - s * 0.22), (cx - s * 0.04, by - s * 0.22)], fill=sc)


def prop_bamboo(d, w, h, color, x, base, height, lean=0.02, seed=1):
    rnd = random.Random(seed)
    bx, by = x * w, base * h
    hh = height * h
    top = None
    for i in range(0, 25):
        t = i / 24
        px = bx + lean * hh * (t ** 1.5) + math.sin(t * 3) * hh * 0.012
        py = by - hh * t
        top = (px, py)
    pts = [(bx + lean * hh * ((i / 24) ** 1.5) + math.sin((i / 24) * 3) * hh * 0.012, by - hh * (i / 24)) for i in range(25)]
    d.line(pts, fill=color, width=max(4, int(hh * 0.045)))
    for i in range(2, 24, 4):
        px, py = pts[i]
        d.line([(px - hh * 0.03, py), (px + hh * 0.03, py)], fill=darken(color, 0.18), width=2)
    tx, ty = pts[-1]
    for k in range(7):
        a = math.radians(rnd.uniform(-160, -20))
        ln = hh * rnd.uniform(0.10, 0.20)
        ang = a + rnd.uniform(-0.4, 0.4)
        ex, ey = tx + math.cos(ang) * ln, ty + math.sin(ang) * ln * 0.55
        mx, my = (tx + ex) / 2, (ty + ey) / 2 - ln * 0.12
        leaf = [(tx, ty), (mx - ln * 0.10, my), (ex, ey), (mx + ln * 0.10, my)]
        d.polygon(leaf, fill=color)


def prop_raft(d, w, h, color, x, base, size, person_color=None):
    cx, by = x * w, base * h
    s = size * h
    d.rounded_rectangle([cx - s * 0.9, by - s * 0.10, cx + s * 0.9, by + s * 0.04], radius=max(2, int(s * 0.05)), fill=color)
    d.line([(cx - s * 0.5, by - s * 0.02), (cx + s * 0.5, by - s * 0.02)], fill=darken(color, 0.2), width=2)
    pc = person_color if person_color is not None else color
    # 渔夫：斗笠 + 身体 + 撑杆
    hx, hy = cx + s * 0.25, by - s * 0.52
    d.ellipse([hx - s * 0.08, hy - s * 0.08, hx + s * 0.08, hy + s * 0.08], fill=pc)
    d.polygon([(hx - s * 0.20, hy - s * 0.05), (hx + s * 0.20, hy - s * 0.05), (hx, hy - s * 0.22)], fill=pc)
    d.line([(hx, hy + s * 0.05), (hx - s * 0.04, by - s * 0.10)], fill=pc, width=max(3, int(s * 0.09)))
    d.line([(hx + s * 0.10, hy + s * 0.10), (hx - s * 0.35, by + s * 0.10)], fill=pc, width=max(2, int(s * 0.03)))


def prop_umbrella(d, w, h, color, x, base, r, pole_color=None):
    cx, by = x * w, base * h
    rr = r * w
    pc = pole_color if pole_color is not None else darken(color, 0.25)
    d.line([(cx, by), (cx + rr * 0.08, by - rr * 1.55)], fill=pc, width=max(3, int(rr * 0.05)))
    top = by - rr * 1.55
    d.pieslice([cx + rr * 0.08 - rr, top - rr * 0.8, cx + rr * 0.08 + rr, top + rr * 0.8], 180, 360, fill=color)
    for i in range(-2, 3):
        d.line([(cx + rr * 0.08 + i * rr * 0.36, top), (cx + rr * 0.08 + i * rr * 0.20, top - rr * 0.72)],
               fill=lighten(color, 0.22), width=max(1, int(rr * 0.025)))


def prop_person(d, w, h, color, x, base, size):
    cx, by = x * w, base * h
    s = size * h
    d.ellipse([cx - s * 0.11, by - s * 1.0, cx + s * 0.11, by - s * 0.76], fill=color)
    d.polygon([(cx - s * 0.14, by - s * 0.74), (cx + s * 0.14, by - s * 0.74),
               (cx + s * 0.10, by - s * 0.30), (cx - s * 0.10, by - s * 0.30)], fill=color)
    d.line([(cx - s * 0.07, by - s * 0.30), (cx - s * 0.09, by)], fill=color, width=max(3, int(s * 0.075)))
    d.line([(cx + s * 0.07, by - s * 0.30), (cx + s * 0.09, by)], fill=color, width=max(3, int(s * 0.075)))


def prop_hotpot(d, w, h, color, x, base, size, steam_color=None, accent=None):
    cx, by = x * w, base * h
    s = size * h
    # 锅身（半椭圆）
    d.pieslice([cx - s * 0.95, by - s * 1.05, cx + s * 0.95, by + s * 0.35], 0, 180, fill=color)
    d.rectangle([cx - s * 0.98, by - s * 0.16, cx + s * 0.98, by - s * 0.02], fill=darken(color, 0.18))
    d.ellipse([cx - s * 0.98, by - s * 0.34, cx + s * 0.98, by + s * 0.02], fill=lighten(color, 0.10))
    # 汤面食材小点
    if accent is not None:
        rnd = random.Random(int(x * 1000))
        for _ in range(14):
            px = cx + rnd.uniform(-0.80, 0.80) * s
            py = by - s * 0.16 + rnd.uniform(-0.07, 0.09) * s
            r = s * rnd.uniform(0.04, 0.075)
            d.ellipse([px - r, py - r, px + r, py + r], fill=accent)
    # 蒸汽
    sc = steam_color if steam_color is not None else lighten(color, 0.75)
    for k in (-0.45, 0.0, 0.45):
        pts = []
        for i in range(16):
            t = i / 15
            pts.append((cx + k * s + math.sin(t * 7 + k * 5) * s * 0.09, by - s * 0.55 - t * s * 1.05))
        d.line(pts, fill=sc, width=max(3, int(s * 0.045)))
    # 筷子
    d.line([(cx + s * 0.55, by - s * 0.20), (cx + s * 1.55, by - s * 0.95)], fill=darken(color, 0.25), width=max(3, int(s * 0.045)))
    d.line([(cx + s * 0.62, by - s * 0.12), (cx + s * 1.68, by - s * 0.78)], fill=darken(color, 0.25), width=max(3, int(s * 0.045)))


def prop_lantern(d, w, h, color, x, y, r, line_color=None):
    cx, cy = x * w, y * h
    rr = r * w
    lc = line_color if line_color is not None else color
    d.line([(cx, cy - rr * 2.4), (cx, cy - rr)], fill=lc, width=max(2, int(rr * 0.10)))
    d.ellipse([cx - rr, cy - rr * 0.95, cx + rr, cy + rr * 0.95], fill=color)
    d.line([(cx - rr * 0.35, cy - rr * 0.9), (cx - rr * 0.35, cy + rr * 0.9)], fill=darken(color, 0.18), width=max(1, int(rr * 0.08)))
    d.line([(cx + rr * 0.35, cy - rr * 0.9), (cx + rr * 0.35, cy + rr * 0.9)], fill=darken(color, 0.18), width=max(1, int(rr * 0.08)))
    d.line([(cx, cy + rr * 0.95), (cx, cy + rr * 1.9)], fill=lc, width=max(2, int(rr * 0.14)))


def prop_house(d, w, h, wall, roof, x, base, width, height, window="#ffd58a", lit=True):
    cx, by = x * w, base * h
    ww, hh = width * w, height * h
    d.rectangle([cx - ww * 0.40, by - hh * 0.70, cx + ww * 0.40, by], fill=wall)
    d.polygon([(cx - ww * 0.52, by - hh * 0.66), (cx + ww * 0.52, by - hh * 0.66),
               (cx, by - hh * 1.10)], fill=roof)
    if lit:
        ww2 = ww * 0.16
        wh2 = hh * 0.22
        for dx in (-0.18, 0.10):
            wx = cx + dx * ww
            wy = by - hh * 0.46
            d.rectangle([wx, wy, wx + ww2, wy + wh2], fill=window)


def prop_bus(d, w, h, color, x, base, size, glass="#e8f1f5"):
    cx, by = x * w, base * h
    s = size * h
    d.rounded_rectangle([cx - s * 1.15, by - s * 0.62, cx + s * 1.15, by - s * 0.04], radius=max(4, int(s * 0.12)), fill=color)
    for i in range(4):
        gx = cx - s * 0.95 + i * s * 0.48
        d.rounded_rectangle([gx, by - s * 0.52, gx + s * 0.36, by - s * 0.30], radius=max(2, int(s * 0.04)), fill=glass)
    for dx in (-0.68, 0.68):
        r = s * 0.13
        d.ellipse([cx + dx * s - r, by - s * 0.16 - r, cx + dx * s + r, by - s * 0.16 + r], fill=darken(color, 0.45))
        d.ellipse([cx + dx * s - r * 0.45, by - s * 0.16 - r * 0.45, cx + dx * s + r * 0.45, by - s * 0.16 + r * 0.45], fill=glass)


def prop_bike(d, w, h, color, x, base, size):
    cx, by = x * w, base * h
    s = size * h
    r = s * 0.30
    for dx in (-0.48, 0.48):
        d.ellipse([cx + dx * s - r, by - r * 2, cx + dx * s + r, by], outline=color, width=max(3, int(s * 0.045)))
    d.line([(cx - s * 0.48, by - r), (cx - s * 0.10, by - r * 2.05), (cx + s * 0.30, by - r * 2.0), (cx + s * 0.48, by - r)], fill=color, width=max(3, int(s * 0.045)))
    d.line([(cx - s * 0.10, by - r * 2.05), (cx + s * 0.05, by - r), (cx - s * 0.48, by - r)], fill=color, width=max(3, int(s * 0.045)))
    d.line([(cx + s * 0.30, by - r * 2.0), (cx + s * 0.22, by - r * 2.5)], fill=color, width=max(3, int(s * 0.05)))
    d.line([(cx + s * 0.08, by - r * 2.55), (cx + s * 0.36, by - r * 2.55)], fill=color, width=max(3, int(s * 0.05)))
    d.ellipse([cx - s * 0.30, by - r * 2.55, cx - s * 0.08, by - r * 2.35], fill=color)


def prop_panda(d, w, h, white, black, x, base, size):
    cx, by = x * w, base * h
    s = size * h
    # 身体
    d.ellipse([cx - s * 0.62, by - s * 0.85, cx + s * 0.62, by], fill=white)
    # 后腿
    for dx in (-0.42, 0.22):
        d.ellipse([cx + dx * s, by - s * 0.24, cx + dx * s + s * 0.30, by], fill=black)
    # 前臂
    for dx in (-0.68, 0.36):
        d.ellipse([cx + dx * s, by - s * 0.62, cx + dx * s + s * 0.32, by - s * 0.18], fill=black)
    # 头
    hr = s * 0.42
    hy = by - s * 1.05
    d.ellipse([cx - hr, hy - hr, cx + hr, hy + hr], fill=white)
    # 耳朵
    for dx in (-0.34, 0.34):
        er = s * 0.16
        ex = cx + dx * s
        ey = hy - hr * 0.80
        d.ellipse([ex - er, ey - er, ex + er, ey + er], fill=black)
    # 黑眼圈 + 眼睛
    for dx in (-0.16, 0.16):
        ex = cx + dx * s
        d.ellipse([ex - s * 0.13, hy - s * 0.14, ex + s * 0.13, hy + s * 0.12], fill=black)
        d.ellipse([ex - s * 0.045, hy - s * 0.05, ex + s * 0.045, hy + s * 0.035], fill=white)
    # 鼻子
    d.ellipse([cx - s * 0.06, hy + s * 0.10, cx + s * 0.06, hy + s * 0.20], fill=black)


def prop_surfboard(d, w, h, color, x, base, height, lean=0.25):
    bx, by = x * w, base * h
    hh = height * h
    pts = []
    for i in range(0, 33):
        t = i / 32
        ang = math.pi * t
        rx = math.sin(ang) * hh * 0.17
        ry = hh * 0.5 * (1 - math.cos(ang))
        # 旋转倾斜
        px = (rx * math.cos(lean) - (ry - hh * 0.5) * math.sin(lean))
        py = (rx * math.sin(lean) + (ry - hh * 0.5) * math.cos(lean))
        pts.append((bx + px, by - hh * 0.5 + py))
    d.polygon(pts, fill=color)
    d.line([(bx - math.sin(lean) * hh * 0.42, by - hh * 0.5 + math.cos(lean) * hh * 0.42),
            (bx + math.sin(lean) * hh * 0.42, by - hh * 0.5 - math.cos(lean) * hh * 0.42)],
           fill=lighten(color, 0.35), width=max(2, int(hh * 0.025)))


def prop_willow(d, w, h, color, x, base, height, seed=5):
    rnd = random.Random(seed)
    bx, by = x * w, base * h
    hh = height * h
    pts = [(bx, by)]
    for i in range(1, 13):
        t = i / 12
        pts.append((bx + math.sin(t * 1.6) * hh * 0.12, by - hh * 0.60 * t))
    d.line(pts, fill=color, width=max(5, int(hh * 0.055)))
    top = pts[-1]
    # 稀疏冠幅：更像垂柳而非圆冠树
    for k in range(6):
        ox = rnd.uniform(-0.16, 0.16) * hh
        oy = rnd.uniform(-0.10, 0.04) * hh
        rr = rnd.uniform(0.10, 0.16) * hh
        d.ellipse([top[0] + ox - rr, top[1] + oy - rr * 0.7, top[0] + ox + rr, top[1] + oy + rr * 0.55], fill=color)
    # 垂柳丝
    for i in range(20):
        sx = top[0] + rnd.uniform(-0.24, 0.28) * hh
        ln = rnd.uniform(0.34, 0.66) * hh
        curl = rnd.uniform(-0.07, 0.07) * hh
        lp = [(sx, top[1] + rnd.uniform(-0.06, 0.08) * hh),
              (sx + curl * 0.5, top[1] + ln * 0.5),
              (sx + curl, top[1] + ln)]
        d.line(lp, fill=color, width=max(1, int(hh * 0.011)))
        for k in range(1, 5):
            lx = sx + curl * k / 4
            ly = top[1] + ln * k / 4
            d.ellipse([lx - 3, ly - 5, lx + 3, ly + 5], fill=color)


def prop_lotus(d, w, h, color, x, y, r, center=None):
    cx, cy = x * w, y * h
    rr = r * w
    petals = [(-70, -20), (-40, 10), (10, 60), (-110, -55), (55, 110)]
    for a0, a1 in petals:
        d.pieslice([cx - rr, cy - rr * 0.85, cx + rr, cy + rr * 0.85], a0, a1, fill=color)
    if center is not None:
        d.ellipse([cx - rr * 0.14, cy - rr * 0.10, cx + rr * 0.14, cy + rr * 0.14], fill=center)


def prop_road(d, w, h, color, pts, width):
    """弯曲公路：pts = [(fx, fy), ...]，width 为像素宽。"""
    d.line([(x * w, y * h) for x, y in pts], fill=color, width=width, joint="curve")
    # 中线
    dash = lighten(color, 0.45)
    for i in range(len(pts) - 1):
        x0, y0 = pts[i][0] * w, pts[i][1] * h
        x1, y1 = pts[i + 1][0] * w, pts[i + 1][1] * h
        for k in range(3):
            t0 = k / 3
            t1 = t0 + 0.16
            d.line([(x0 + (x1 - x0) * t0, y0 + (y1 - y0) * t0), (x0 + (x1 - x0) * t1, y0 + (y1 - y0) * t1)],
                   fill=dash, width=max(2, width // 8))


# ---------------------------------------------------------------------------
# 文字与版式
# ---------------------------------------------------------------------------

def load_font(path, size):
    try:
        return ImageFont.truetype(path, size)
    except OSError:
        return ImageFont.truetype(FONT_SIMHEI, size)


def draw_caption(img, tag, title, subtitle, w, h, scale=1.0, align="left"):
    """底部渐暗压条 + 顶部标签胶囊 + 标题 / 副标题（带柔和阴影，保证在任何底色上都清晰）。"""
    scrim = Image.new("RGBA", img.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(scrim)
    band = int(h * 0.44)
    for i in range(band):
        t = i / band
        alpha = int(165 * (t ** 1.5))
        sd.line([(0, h - band + i), (w, h - band + i)], fill=(8, 14, 24, alpha))
    img.paste(scrim, (0, 0), scrim)

    d = ImageDraw.Draw(img)
    pad = int(w * 0.045)
    title_size = int(h * 0.105 * scale)
    sub_size = int(h * 0.046 * scale)
    tag_size = int(h * 0.034 * scale)
    if title_size < 22:
        title_size = 22
    f_title = load_font(FONT_BOLD, title_size)
    f_sub = load_font(FONT_REG, sub_size)
    f_tag = load_font(FONT_BOLD, tag_size)
    # 自适应字号：长标题 / 长副标题不超出画布
    max_text_w = w - pad * 2
    while title_size > 20 and d.textlength(title, font=f_title) > max_text_w:
        title_size -= 2
        f_title = load_font(FONT_BOLD, title_size)
    while sub_size > 13 and subtitle and d.textlength(subtitle, font=f_sub) > max_text_w:
        sub_size -= 1
        f_sub = load_font(FONT_REG, sub_size)

    # 顶部标签胶囊
    if tag:
        tw = d.textlength(tag, font=f_tag)
        ph = int(tag_size * 1.9)
        px0 = pad
        py0 = int(h * 0.065)
        pill = Image.new("RGBA", img.size, (0, 0, 0, 0))
        pd = ImageDraw.Draw(pill)
        pd.rounded_rectangle([px0, py0, px0 + tw + tag_size * 1.4, py0 + ph], radius=ph // 2, fill=(255, 255, 255, 56))
        img.paste(pill, (0, 0), pill)
        d = ImageDraw.Draw(img)
        d.text((px0 + tag_size * 0.7, py0 + ph * 0.16), tag, font=f_tag, fill=(245, 248, 252))

    # 标题 + 副标题
    if align == "center":
        tx = (w - d.textlength(title, font=f_title)) / 2
    elif align == "right":
        tx = w - pad - d.textlength(title, font=f_title)
    else:
        tx = pad
    sub_y = h - int(h * 0.085)
    sub_h = int(sub_size * 1.35)
    title_y = sub_y - sub_h - title_size - int(h * 0.012)
    if not subtitle:
        title_y = h - int(h * 0.10) - title_size - int(h * 0.04)
        sub_y = title_y
    for dx, dy, col in ((0, max(2, h // 220), (8, 12, 20)), (0, 0, (255, 255, 255))):
        d.text((tx + dx, title_y + dy), title, font=f_title, fill=col)
    if subtitle:
        if align == "center":
            sx = (w - d.textlength(subtitle, font=f_sub)) / 2
        else:
            sx = pad
        d.text((sx, sub_y + max(1, h // 320)), subtitle, font=f_sub, fill=(16, 20, 28))
        d.text((sx, sub_y), subtitle, font=f_sub, fill=(236, 240, 246))

    # 底部细线点缀
    d.line([(pad, h - int(h * 0.052)), (pad + int(w * 0.085), h - int(h * 0.052))], fill=(236, 240, 246), width=max(2, h // 200))


# ---------------------------------------------------------------------------
# 场景渲染
# ---------------------------------------------------------------------------

def render_scene(cfg):
    w, h = cfg.get("size", (800, 500))
    img = vgrad(w, h, cfg["sky"])
    d = ImageDraw.Draw(img)

    if cfg.get("clouds"):
        soft_clouds(img, w, h, cfg["clouds"], cfg.get("cloud_color", "#ffffff"), cfg.get("cloud_strength", 70))
        d = ImageDraw.Draw(img)

    if cfg.get("glow"):
        gx, gy, gr, gcol, gstr = cfg["glow"]
        soft_glow(img, gx * w, gy * h, gr * h, gcol, gstr)
        d = ImageDraw.Draw(img)
    if cfg.get("sun"):
        sx, sy, sr, scol = cfg["sun"]
        sc = C(scol) if isinstance(scol, str) else scol
        d.ellipse([sx * w - sr * h, sy * h - sr * h, sx * w + sr * h, sy * h + sr * h], fill=sc)

    horizon = cfg.get("horizon")

    # 地貌层（远景 → 近景）
    for layer in cfg.get("layers", []):
        # 支持两种写法：手动像素峰，或归一化峰 (fx, fheight, fwidth)
        base_y = layer["base"] * h
        if layer["type"] == "ridge":
            draw_ridge(d, w, base_y, layer.get("amp", 0.08) * h, C(layer["color"]),
                       layer.get("seed", 1), layer.get("freq", 1.5), bottom=base_y + (2 if horizon else 0))
        elif layer["type"] == "peaks":
            peaks = []
            for pk in layer["peaks"]:
                fx, fh, fw = pk
                peaks.append((fx * w, fh * h, fw * w))
            snow = C(layer["snow"]) if layer.get("snow") else None
            draw_peaks(d, w, base_y, peaks, C(layer["color"]), snow=snow, bottom=base_y + (2 if horizon else 0))

    # 水面反光
    if cfg.get("water"):
        wt = cfg["water"]
        sx = wt.get("sun_x", cfg.get("glow", (0.5, 0, 0, "#fff", 0))[0])
        if wt.get("reflection", True):
            draw_sun_reflection(d, w, h, horizon * h, sx, C(wt.get("reflection_color", "#ffe9bd")))
        draw_water_glints(d, w, h, horizon * h, sx, C(wt.get("glint_color", "#d8f4ff")),
                          seed=wt.get("seed", 7), count=wt.get("count", 110))

    # 云海 / 雾气（压在远山腰上）
    if cfg.get("mist"):
        for band in cfg["mist"]:
            soft_mist(img, w, h, [band[:4]], band[4] if len(band) > 4 else "#ffffff",
                      band[5] if len(band) > 5 else 95)
        d = ImageDraw.Draw(img)

    # 剪影道具
    for prop in cfg.get("props", []):
        kind = prop[0]
        kw = dict(prop[1])
        fn = PROPS[kind]
        fn(d, w, h, **kw)

    if cfg.get("birds"):
        draw_birds(d, w, h, cfg["birds"], C(cfg.get("bird_color", "#2b3a4a")), cfg.get("bird_size", 1.0))

    # 细节：底部轻微压暗，让整套卡片风格统一
    if cfg.get("vignette", True):
        vg = Image.new("RGBA", img.size, (0, 0, 0, 0))
        vd = ImageDraw.Draw(vg)
        vd.rectangle([0, int(h * 0.86), w, h], fill=(10, 14, 22, 40))
        img.paste(vg, (0, 0), vg)
        d = ImageDraw.Draw(img)

    draw_caption(img, cfg.get("tag", ""), cfg["title"], cfg.get("subtitle", ""), w, h,
                 scale=cfg.get("text_scale", 1.0), align=cfg.get("align", "left"))
    return img


PROPS = {
    "palm": prop_palm,
    "pagoda": prop_pagoda,
    "citywall": prop_citywall,
    "roof": prop_roof,
    "island": prop_island,
    "sailboat": prop_sailboat,
    "bamboo": prop_bamboo,
    "raft": prop_raft,
    "umbrella": prop_umbrella,
    "person": prop_person,
    "hotpot": prop_hotpot,
    "lantern": prop_lantern,
    "house": prop_house,
    "bus": prop_bus,
    "bike": prop_bike,
    "panda": prop_panda,
    "surfboard": prop_surfboard,
    "willow": prop_willow,
    "lotus": prop_lotus,
    "road": prop_road,
}


# ---------------------------------------------------------------------------
# 各主题场景定义（36 张：8 目的地 + 4 轮播 + 19 攻略封面 + 5 头像）
# ---------------------------------------------------------------------------

def scene_sanya_base(wide=False):
    size = (1200, 420) if wide else (800, 500)
    w, h = size
    return {
        "size": size,
        "sky": [(0.0, "#1f6fb5"), (0.28, "#63b4e3"), (0.50, "#bfe6f2"), (0.585, "#ffe9c4"),
                (0.60, "#27a3b6"), (0.82, "#117e97"), (1.0, "#0a5470")],
        "glow": (0.78, 0.30, 0.34, "#fff1c4", 130),
        "sun": (0.78, 0.30, 0.052, "#fffbe6"),
        "horizon": 0.60,
        "clouds": [(0.20, 0.22, 0.16, 0.045), (0.52, 0.16, 0.12, 0.035), (0.86, 0.24, 0.10, 0.03)],
        "layers": [
            {"type": "peaks", "base": 0.60, "color": "#4d92ad",
             "peaks": [(0.20, 0.055, 0.13), (0.33, 0.032, 0.09), (0.06, 0.026, 0.07)]},
            {"type": "peaks", "base": 0.60, "color": "#2f7c95",
             "peaks": [(0.62, 0.028, 0.08), (0.70, 0.018, 0.06)]},
        ],
        "water": {"sun_x": 0.78, "glint_color": "#cdf2fb", "reflection_color": "#ffe7b0"},
        "props": [
            ("island", {"x": 0.30, "base": 0.605, "width": 0.26, "height": 0.045, "color": "#1f6c7e"}),
            ("sailboat", {"x": 0.60, "base": 0.685, "size": 0.085, "color": "#f4fbff", "sail": "#ffffff"}),
            ("palm", {"x": 0.10, "base": 1.03, "height": 0.98, "lean": 0.22, "color": "#0d3a3f"}),
            ("palm", {"x": 0.90, "base": 1.04, "height": 0.82, "lean": -0.20, "color": "#0d3a3f"}),
            ("palm", {"x": 0.98, "base": 1.04, "height": 0.58, "lean": -0.12, "color": "#124a4c"}),
        ],
        "birds": [(0.42, 0.20, 1.0), (0.47, 0.16, 0.8), (0.52, 0.22, 0.7)],
        "bird_color": "#f7fbff",
    }


def scene_lijiang():
    return {
        "sky": [(0.0, "#1b4a83"), (0.32, "#5f9fd6"), (0.58, "#d7ecf9"), (0.66, "#e8f3f8"), (0.72, "#b9d0dd"), (1.0, "#46586a")],
        "glow": (0.24, 0.22, 0.26, "#fff6dc", 90),
        "horizon": None,
        "clouds": [(0.62, 0.22, 0.16, 0.035), (0.86, 0.30, 0.10, 0.028)],
        "layers": [
            {"type": "peaks", "base": 0.72, "snow": "#f6fbff", "color": "#6f8ea6",
             "peaks": [(0.26, 0.38, 0.16), (0.46, 0.50, 0.19), (0.66, 0.36, 0.15), (0.84, 0.27, 0.12), (0.08, 0.20, 0.10)]},
            {"type": "ridge", "base": 0.82, "amp": 0.055, "color": "#3f5a6d", "seed": 12, "freq": 1.1},
            {"type": "ridge", "base": 0.90, "amp": 0.035, "color": "#2a3c4c", "seed": 21, "freq": 1.4},
        ],
        "props": [
            ("roof", {"x": 0.10, "base": 0.95, "width": 0.20, "height": 0.11, "color": "#222b36", "wall": "#33404d"}),
            ("roof", {"x": 0.30, "base": 0.98, "width": 0.24, "height": 0.13, "color": "#1e2530", "wall": "#2d3946"}),
            ("roof", {"x": 0.53, "base": 0.95, "width": 0.19, "height": 0.105, "color": "#232c38", "wall": "#34414f"}),
            ("roof", {"x": 0.74, "base": 0.98, "width": 0.23, "height": 0.125, "color": "#1e2530", "wall": "#2c3845"}),
            ("roof", {"x": 0.92, "base": 0.95, "width": 0.18, "height": 0.10, "color": "#222b36", "wall": "#33404d"}),
            ("lantern", {"x": 0.22, "y": 0.74, "r": 0.018, "color": "#ffb45e", "line_color": "#1e2530"}),
            ("lantern", {"x": 0.64, "y": 0.72, "r": 0.018, "color": "#ffb45e", "line_color": "#1e2530"}),
            ("lantern", {"x": 0.86, "y": 0.75, "r": 0.016, "color": "#ffc46e", "line_color": "#1e2530"}),
        ],
        "birds": [(0.72, 0.30, 0.9), (0.78, 0.26, 0.7)],
        "bird_color": "#3d5871",
    }


def scene_xiamen_base(wide=False):
    size = (1200, 420) if wide else (800, 500)
    return {
        "size": size,
        "sky": [(0.0, "#35497f"), (0.22, "#8a6fa8"), (0.40, "#f0957c"), (0.54, "#ffd39c"), (0.585, "#ffb47c"),
                (0.60, "#3f86a4"), (0.82, "#2b6687"), (1.0, "#173f5c")],
        "glow": (0.60, 0.50, 0.40, "#ffd9a2", 150),
        "sun": (0.60, 0.505, 0.060, "#fff3d0"),
        "horizon": 0.60,
        "clouds": [(0.20, 0.30, 0.18, 0.045), (0.82, 0.24, 0.14, 0.04), (0.46, 0.20, 0.10, 0.03)],
        "cloud_color": "#ffe2cc",
        "layers": [
            {"type": "peaks", "base": 0.60, "color": "#6d5f8a",
             "peaks": [(0.12, 0.060, 0.12), (0.26, 0.036, 0.08), (0.90, 0.045, 0.09)]},
        ],
        "water": {"sun_x": 0.60, "glint_color": "#ffe1bd", "reflection_color": "#ffd7a0", "count": 130},
        "props": [
            ("island", {"x": 0.85, "base": 0.605, "width": 0.24, "height": 0.040, "color": "#3d4468"}),
            ("sailboat", {"x": 0.36, "base": 0.70, "size": 0.10, "color": "#2b3a55", "sail": "#fff4e2"}),
            ("sailboat", {"x": 0.56, "base": 0.645, "size": 0.055, "color": "#3b4c68", "sail": "#ffe9d2"}),
            ("roof", {"x": 0.14, "base": 1.02, "width": 0.22, "height": 0.13, "color": "#5c2c3a", "wall": "#7a3c44"}),
            ("roof", {"x": 0.31, "base": 1.04, "width": 0.17, "height": 0.10, "color": "#4f2533", "wall": "#6b333c"}),
            ("palm", {"x": 0.06, "base": 1.04, "height": 0.62, "lean": 0.10, "color": "#301a2a"}),
        ],
        "birds": [(0.30, 0.24, 1.0), (0.36, 0.20, 0.8), (0.71, 0.28, 0.8)],
        "bird_color": "#3a2b45",
    }


def scene_chengdu_base(wide=False):
    size = (1200, 420) if wide else (800, 500)
    w, h = size
    return {
        "size": size,
        "sky": [(0.0, "#6fa893"), (0.34, "#a9d3bb"), (0.58, "#e6f2df"), (0.68, "#c9dfc4"), (0.80, "#7fb18f"), (1.0, "#335c4a")],
        "glow": (0.70, 0.24, 0.30, "#fffbe8", 110),
        "sun": (0.70, 0.24, 0.040, "#fffdf0"),
        "horizon": None,
        "clouds": [(0.30, 0.26, 0.20, 0.04), (0.80, 0.34, 0.16, 0.035)],
        "layers": [
            {"type": "ridge", "base": 0.62, "amp": 0.10, "color": "#94bfa9", "seed": 31, "freq": 1.1},
            {"type": "ridge", "base": 0.72, "amp": 0.075, "color": "#6da089", "seed": 32, "freq": 1.3},
            {"type": "ridge", "base": 0.84, "amp": 0.05, "color": "#467a63", "seed": 33, "freq": 1.5},
        ],
        "mist": [(0.0, 1.0, 0.58, 0.045, "#ffffff", 80), (0.1, 0.8, 0.70, 0.04, "#ffffff", 70)],
        "props": [
            ("bamboo", {"x": 0.06, "base": 1.04, "height": 0.92, "lean": 0.03, "color": "#1f4a39", "seed": 1}),
            ("bamboo", {"x": 0.11, "base": 1.05, "height": 0.78, "lean": -0.02, "color": "#28594a", "seed": 2}),
            ("bamboo", {"x": 0.15, "base": 1.04, "height": 0.64, "lean": 0.04, "color": "#2c6150", "seed": 3}),
            ("roof", {"x": 0.86, "base": 0.98, "width": 0.20, "height": 0.13, "color": "#2d3a3a", "wall": "#5d4a44"}),
            ("roof", {"x": 0.72, "base": 1.00, "width": 0.15, "height": 0.10, "color": "#334242", "wall": "#6b5348"}),
            ("lantern", {"x": 0.80, "y": 0.78, "r": 0.018, "color": "#ff9f5a", "line_color": "#2d3a3a"}),
            ("lantern", {"x": 0.93, "y": 0.80, "r": 0.016, "color": "#ffab66", "line_color": "#2d3a3a"}),
        ],
        "birds": [(0.44, 0.24, 0.9), (0.50, 0.20, 0.7)],
        "bird_color": "#3e6656",
    }


def scene_qingdao():
    return {
        "sky": [(0.0, "#1c66a8"), (0.28, "#63b2e0"), (0.50, "#cfebf6"), (0.575, "#f3e7cf"),
                (0.60, "#2f97b2"), (0.82, "#18708d"), (1.0, "#0c4660")],
        "glow": (0.22, 0.26, 0.28, "#ffffff", 90),
        "sun": (0.22, 0.26, 0.042, "#ffffff"),
        "horizon": 0.60,
        "clouds": [(0.62, 0.20, 0.18, 0.04), (0.90, 0.28, 0.12, 0.03)],
        "layers": [
            {"type": "peaks", "base": 0.60, "color": "#4b8ba3",
             "peaks": [(0.52, 0.040, 0.10), (0.44, 0.026, 0.07)]},
        ],
        "water": {"sun_x": 0.50, "glint_color": "#d6f3fc", "reflection_color": "#ffffff", "count": 90},
        "props": [
            ("sailboat", {"x": 0.48, "base": 0.70, "size": 0.085, "color": "#1d3d55", "sail": "#ffffff"}),
            ("sailboat", {"x": 0.66, "base": 0.66, "size": 0.05, "color": "#2a506b", "sail": "#f2fbff"}),
            ("roof", {"x": 0.15, "base": 1.02, "width": 0.24, "height": 0.15, "color": "#b2472f", "wall": "#d9a27a"}),
            ("roof", {"x": 0.36, "base": 1.04, "width": 0.20, "height": 0.125, "color": "#9c3b29", "wall": "#c98f6c"}),
            ("roof", {"x": 0.55, "base": 1.02, "width": 0.17, "height": 0.11, "color": "#b2472f", "wall": "#d6a07e"}),
            ("roof", {"x": 0.83, "base": 1.04, "width": 0.22, "height": 0.14, "color": "#a3412c", "wall": "#cf9572"}),
            ("palm", {"x": 0.72, "base": 1.03, "height": 0.50, "lean": 0.10, "color": "#123d47"}),
        ],
        "birds": [(0.60, 0.26, 1.0), (0.67, 0.22, 0.8), (0.74, 0.28, 0.7)],
        "bird_color": "#ffffff",
    }


def scene_xian_base(wide=False):
    size = (1200, 420) if wide else (800, 500)
    return {
        "size": size,
        "sky": [(0.0, "#2b2347"), (0.24, "#7c3f62"), (0.44, "#d46f52"), (0.60, "#f7b569"), (0.68, "#f2a25e"),
                (0.76, "#c77747"), (1.0, "#2f2230")],
        "glow": (0.50, 0.60, 0.42, "#ffe0a3", 160),
        "sun": (0.50, 0.61, 0.058, "#fff1c8"),
        "horizon": None,
        "clouds": [(0.18, 0.36, 0.18, 0.035), (0.82, 0.30, 0.16, 0.03)],
        "cloud_color": "#ffd7b0",
        "cloud_strength": 90,
        "layers": [
            {"type": "ridge", "base": 0.72, "amp": 0.04, "color": "#7a4a4b", "seed": 41, "freq": 1.1},
        ],
        "props": [
            ("pagoda", {"x": 0.84, "base": 0.86, "height": 0.42, "width": 0.15, "tiers": 5, "color": "#2c1c28"}),
            ("citywall", {"x0": -0.02, "x1": 1.02, "base": 0.95, "height": 0.20, "merlons": 22,
                          "color": "#2a1a26", "gate_x": 0.46, "gate_color": "#c77747"}),
            ("lantern", {"x": 0.20, "y": 0.62, "r": 0.022, "color": "#ffb057", "line_color": "#2a1a26"}),
            ("lantern", {"x": 0.34, "y": 0.62, "r": 0.022, "color": "#ff9a4a", "line_color": "#2a1a26"}),
            ("lantern", {"x": 0.58, "y": 0.62, "r": 0.022, "color": "#ffb057", "line_color": "#2a1a26"}),
            ("lantern", {"x": 0.72, "y": 0.62, "r": 0.022, "color": "#ff9a4a", "line_color": "#2a1a26"}),
        ],
        "birds": [(0.26, 0.30, 0.9), (0.32, 0.26, 0.7)],
        "bird_color": "#3a2030",
    }


def scene_hangzhou():
    return {
        "sky": [(0.0, "#8fb6c9"), (0.30, "#d8e7e8"), (0.52, "#f7efe2"), (0.585, "#f3e2d2"),
                (0.60, "#b7d0c5"), (0.82, "#7fad9d"), (1.0, "#487569")],
        "glow": (0.72, 0.34, 0.28, "#fff7e6", 110),
        "sun": (0.72, 0.34, 0.040, "#fffaf0"),
        "horizon": 0.60,
        "clouds": [(0.24, 0.24, 0.20, 0.04), (0.56, 0.30, 0.14, 0.03)],
        "layers": [
            {"type": "ridge", "base": 0.60, "amp": 0.085, "color": "#93b3b4", "seed": 51, "freq": 1.2},
            {"type": "ridge", "base": 0.62, "amp": 0.05, "color": "#6f9795", "seed": 52, "freq": 1.7},
        ],
        "water": {"sun_x": 0.72, "glint_color": "#f7f3e8", "reflection_color": "#fff3dd", "count": 80},
        "mist": [(0.0, 1.0, 0.585, 0.028, "#ffffff", 120)],
        "props": [
            ("pagoda", {"x": 0.80, "base": 0.60, "height": 0.23, "width": 0.085, "tiers": 5, "color": "#3c5a5c"}),
            ("willow", {"x": 0.12, "base": 1.02, "height": 0.80, "color": "#254a43", "seed": 5}),
            ("lotus", {"x": 0.42, "y": 0.88, "r": 0.045, "color": "#f59aa8", "center": "#ffe08a"}),
            ("lotus", {"x": 0.52, "y": 0.93, "r": 0.036, "color": "#f7b3bd", "center": "#ffe08a"}),
            ("lotus", {"x": 0.66, "y": 0.90, "r": 0.040, "color": "#f59aa8", "center": "#ffe08a"}),
            ("lotus", {"x": 0.76, "y": 0.95, "r": 0.030, "color": "#f7b3bd", "center": "#ffe08a"}),
        ],
        "birds": [(0.40, 0.26, 0.9), (0.46, 0.22, 0.7)],
        "bird_color": "#4d6c6b",
    }


def scene_guilin():
    return {
        "sky": [(0.0, "#9cc6d8"), (0.28, "#d9ebe2"), (0.52, "#f2f2e2"), (0.585, "#ecebdc"),
                (0.60, "#8fb8a8"), (0.82, "#5d948b"), (1.0, "#346a67")],
        "glow": (0.30, 0.30, 0.24, "#fff8e2", 90),
        "horizon": 0.60,
        "clouds": [(0.70, 0.20, 0.18, 0.035), (0.20, 0.26, 0.12, 0.03)],
        "layers": [
            {"type": "peaks", "base": 0.60, "color": "#8fb0a5",
             "peaks": [(0.12, 0.20, 0.055), (0.24, 0.30, 0.06), (0.36, 0.16, 0.05), (0.52, 0.24, 0.055), (0.68, 0.15, 0.05), (0.84, 0.22, 0.06)]},
            {"type": "peaks", "base": 0.60, "color": "#5f9188",
             "peaks": [(0.06, 0.15, 0.05), (0.18, 0.22, 0.055), (0.44, 0.14, 0.045), (0.60, 0.20, 0.05), (0.76, 0.26, 0.055), (0.94, 0.18, 0.05)]},
            {"type": "peaks", "base": 0.61, "color": "#3c726c",
             "peaks": [(0.30, 0.09, 0.04), (0.90, 0.11, 0.045)]},
        ],
        "water": {"sun_x": 0.30, "glint_color": "#eef7ea", "reflection_color": "#f6f4df", "count": 70},
        "mist": [(0.0, 1.0, 0.58, 0.03, "#ffffff", 130), (0.15, 0.75, 0.65, 0.025, "#ffffff", 90)],
        "props": [
            ("raft", {"x": 0.56, "base": 0.80, "size": 0.11, "color": "#2a4340", "person_color": "#1f3331"}),
            ("raft", {"x": 0.84, "base": 0.71, "size": 0.055, "color": "#3a5550", "person_color": "#2b403d"}),
            ("bamboo", {"x": 0.04, "base": 1.04, "height": 0.60, "lean": 0.05, "color": "#21443f", "seed": 8}),
        ],
        "birds": [(0.42, 0.24, 1.0), (0.48, 0.20, 0.8), (0.53, 0.26, 0.7)],
        "bird_color": "#3f5e5a",
    }


def article_sanya_family():
    cfg = scene_sanya_base()
    cfg.update({
        "title": "三亚亲子五日游",
        "subtitle": "亚龙湾 · 蜈支洲岛 · 亲子酒店实测",
        "tag": "攻略 · 亲子",
        "clouds": [(0.22, 0.18, 0.18, 0.045), (0.60, 0.14, 0.14, 0.035)],
        "props": [
            ("island", {"x": 0.74, "base": 0.605, "width": 0.22, "height": 0.04, "color": "#1f6c7e"}),
            ("sailboat", {"x": 0.86, "base": 0.66, "size": 0.05, "color": "#2b4f63", "sail": "#ffffff"}),
            ("umbrella", {"x": 0.20, "base": 0.99, "r": 0.11, "color": "#ff8d6b", "pole_color": "#5b3327"}),
            ("person", {"x": 0.34, "base": 1.01, "size": 0.20, "color": "#2e4a5c"}),
            ("person", {"x": 0.42, "base": 1.02, "size": 0.13, "color": "#3d6175"}),
            ("palm", {"x": 0.92, "base": 1.04, "height": 0.78, "lean": -0.16, "color": "#0d3a3f"}),
        ],
    })
    return cfg


def article_chengdu_food():
    return {
        "sky": [(0.0, "#3d1818"), (0.30, "#7c2a22"), (0.58, "#c9502f"), (0.80, "#ef8a45"), (1.0, "#5b1e18")],
        "glow": (0.50, 0.34, 0.44, "#ffd08a", 130),
        "horizon": None,
        "clouds": [],
        "layers": [],
        "mist": [(0.0, 1.0, 0.30, 0.06, "#ffcf8f", 55, 30)],
        "props": [
            ("lantern", {"x": 0.12, "y": 0.14, "r": 0.030, "color": "#ffb04a", "line_color": "#3d1818"}),
            ("lantern", {"x": 0.24, "y": 0.10, "r": 0.024, "color": "#ff9d3c", "line_color": "#3d1818"}),
            ("lantern", {"x": 0.86, "y": 0.12, "r": 0.028, "color": "#ffb04a", "line_color": "#3d1818"}),
            ("lantern", {"x": 0.74, "y": 0.08, "r": 0.020, "color": "#ff9d3c", "line_color": "#3d1818"}),
            ("hotpot", {"x": 0.46, "base": 0.93, "size": 0.36, "color": "#2a1414", "steam_color": "#ffd9b0", "accent": "#ffb347"}),
        ],
        "title": "成都三日吃货地图",
        "subtitle": "宽窄巷子 · 玉林路 · 火锅串串",
        "tag": "攻略 · 美食",
    }


def article_qingdao_oldtown():
    cfg = scene_qingdao()
    cfg.update({
        "title": "青岛老城区漫步",
        "subtitle": "栈桥 · 八大关 · 啤酒屋",
        "tag": "攻略 · 古城",
        "props": [
            ("sailboat", {"x": 0.72, "base": 0.665, "size": 0.06, "color": "#23465e", "sail": "#ffffff"}),
            ("pagoda", {"x": 0.60, "base": 0.90, "height": 0.30, "width": 0.075, "tiers": 3, "color": "#7e3126"}),
            ("roof", {"x": 0.12, "base": 1.03, "width": 0.26, "height": 0.16, "color": "#b2472f", "wall": "#e0ab84"}),
            ("roof", {"x": 0.34, "base": 1.05, "width": 0.20, "height": 0.13, "color": "#9c3b29", "wall": "#cf9572"}),
            ("roof", {"x": 0.52, "base": 1.03, "width": 0.16, "height": 0.11, "color": "#b2472f", "wall": "#d9a27a"}),
            ("roof", {"x": 0.86, "base": 1.05, "width": 0.24, "height": 0.15, "color": "#a3412c", "wall": "#d6a07e"}),
            ("palm", {"x": 0.73, "base": 1.04, "height": 0.52, "lean": 0.10, "color": "#123d47"}),
        ],
    })
    return cfg


def article_xian_citywall():
    cfg = scene_xian_base()
    cfg.update({
        "title": "西安城墙骑行",
        "subtitle": "永宁门 · 回民街夜游",
        "tag": "攻略 · 古城",
        "props": [
            ("pagoda", {"x": 0.84, "base": 0.86, "height": 0.42, "width": 0.15, "tiers": 5, "color": "#2c1c28"}),
            ("citywall", {"x0": -0.02, "x1": 1.02, "base": 0.95, "height": 0.20, "merlons": 22,
                          "color": "#2a1a26", "gate_x": 0.46, "gate_color": "#c77747"}),
            ("bike", {"x": 0.18, "base": 0.985, "size": 0.15, "color": "#1c1019"}),
            ("lantern", {"x": 0.30, "y": 0.62, "r": 0.022, "color": "#ffb057", "line_color": "#2a1a26"}),
            ("lantern", {"x": 0.60, "y": 0.62, "r": 0.022, "color": "#ff9a4a", "line_color": "#2a1a26"}),
        ],
    })
    return cfg


def article_xiamen_gulangyu():
    cfg = scene_xiamen_base()
    cfg.update({
        "title": "厦门鼓浪屿两天一夜",
        "subtitle": "文艺小巷 · 海边民宿",
        "tag": "攻略 · 海岛",
        "props": [
            ("island", {"x": 0.80, "base": 0.605, "width": 0.28, "height": 0.050, "color": "#3d4468"}),
            ("house", {"x": 0.76, "base": 0.648, "width": 0.075, "height": 0.045, "wall": "#5d3b55", "roof": "#3b2740", "window": "#ffd58a", "lit": True}),
            ("house", {"x": 0.86, "base": 0.648, "width": 0.065, "height": 0.038, "wall": "#553450", "roof": "#35223a", "window": "#ffd58a", "lit": True}),
            ("sailboat", {"x": 0.34, "base": 0.70, "size": 0.10, "color": "#2b3a55", "sail": "#fff4e2"}),
            ("roof", {"x": 0.10, "base": 1.02, "width": 0.22, "height": 0.13, "color": "#5c2c3a", "wall": "#7a3c44"}),
            ("palm", {"x": 0.24, "base": 1.03, "height": 0.60, "lean": 0.12, "color": "#301a2a"}),
        ],
    })
    return cfg


def article_lijiang_ancient():
    cfg = scene_lijiang()
    cfg.update({
        "title": "丽江古城慢生活",
        "subtitle": "束河古镇 · 大研花巷",
        "tag": "攻略 · 古城",
    })
    return cfg


def article_hangzhou_westlake():
    cfg = scene_hangzhou()
    cfg.update({
        "title": "杭州西湖环湖徒步",
        "subtitle": "断桥 · 苏堤 · 雷峰塔",
        "tag": "攻略 · 徒步",
    })
    return cfg


def article_guilin_river():
    cfg = scene_guilin()
    cfg.update({
        "title": "桂林漓江竹筏",
        "subtitle": "杨堤 · 九马画山 · 阳朔",
        "tag": "攻略 · 山水",
    })
    return cfg


def article_sanya_houhai():
    return {
        "sky": [(0.0, "#1673b8"), (0.28, "#4fb3df"), (0.52, "#c9eff5"), (0.585, "#e9fbf8"),
                (0.60, "#1fa8b2"), (0.80, "#0f8394"), (1.0, "#07566b")],
        "glow": (0.22, 0.24, 0.30, "#fffbe0", 130),
        "sun": (0.22, 0.24, 0.050, "#fffdf0"),
        "horizon": 0.60,
        "clouds": [(0.60, 0.18, 0.20, 0.04), (0.86, 0.28, 0.14, 0.035)],
        "layers": [],
        "water": {"sun_x": 0.22, "glint_color": "#e2fbff", "reflection_color": "#fff5cc", "count": 130},
        "props": [
            # 大浪
            ("island", {"x": 0.80, "base": 0.64, "width": 0.50, "height": 0.03, "color": "#0f7f92"}),
            ("surfboard", {"x": 0.50, "base": 0.99, "height": 0.56, "lean": 0.32, "color": "#ffd15c"}),
            ("surfboard", {"x": 0.66, "base": 0.95, "height": 0.40, "lean": -0.26, "color": "#ff8f6b"}),
            ("palm", {"x": 0.90, "base": 1.04, "height": 0.70, "lean": -0.18, "color": "#0a3b44"}),
            ("sailboat", {"x": 0.88, "base": 0.665, "size": 0.05, "color": "#14506a", "sail": "#ffffff"}),
        ],
        "title": "三亚后海村冲浪",
        "subtitle": "新手冲浪 · 赶海 · 小众海湾",
        "tag": "攻略 · 小众",
    }


def article_qingcheng_hike():
    return {
        "sky": [(0.0, "#3f7d76"), (0.30, "#7fb5a2"), (0.56, "#d5ead5"), (0.68, "#a9cdb0"), (0.82, "#5f927a"), (1.0, "#254a3d")],
        "glow": (0.30, 0.26, 0.28, "#fff9df", 100),
        "sun": (0.30, 0.26, 0.036, "#fffbe8"),
        "horizon": None,
        "clouds": [(0.66, 0.22, 0.18, 0.035)],
        "layers": [
            {"type": "peaks", "base": 0.76, "color": "#6d9d88",
             "peaks": [(0.20, 0.22, 0.14), (0.46, 0.28, 0.16), (0.74, 0.20, 0.13)]},
            {"type": "ridge", "base": 0.84, "amp": 0.06, "color": "#3f735f", "seed": 61, "freq": 1.4},
            {"type": "ridge", "base": 0.93, "amp": 0.04, "color": "#244f42", "seed": 62, "freq": 1.8},
        ],
        "mist": [(0.0, 1.0, 0.72, 0.035, "#ffffff", 90), (0.2, 0.9, 0.80, 0.03, "#ffffff", 70)],
        "props": [
            ("bamboo", {"x": 0.06, "base": 1.04, "height": 0.92, "lean": 0.04, "color": "#1c4638", "seed": 11}),
            ("bamboo", {"x": 0.12, "base": 1.04, "height": 0.72, "lean": -0.03, "color": "#255a48", "seed": 12}),
            ("bamboo", {"x": 0.94, "base": 1.05, "height": 0.86, "lean": -0.04, "color": "#1c4638", "seed": 13}),
            ("bamboo", {"x": 0.88, "base": 1.04, "height": 0.64, "lean": 0.03, "color": "#255a48", "seed": 14}),
            ("pagoda", {"x": 0.62, "base": 0.90, "height": 0.20, "width": 0.075, "tiers": 3, "color": "#2c5a49"}),
            ("person", {"x": 0.40, "base": 1.0, "size": 0.22, "color": "#163229"}),
        ],
        "birds": [(0.50, 0.22, 0.9), (0.56, 0.18, 0.7)],
        "bird_color": "#2c5346",
        "title": "青城山徒步吸氧",
        "subtitle": "前山古道 · 两日慢行",
        "tag": "攻略 · 徒步",
    }


def article_qingdao_seafood():
    return {
        "sky": [(0.0, "#123a56"), (0.26, "#2d6f8c"), (0.48, "#7fb6c2"), (0.575, "#f3d9b4"),
                (0.60, "#2f8fa3"), (0.82, "#1c6c84"), (1.0, "#0f4459")],
        "glow": (0.76, 0.46, 0.38, "#ffe0ae", 140),
        "sun": (0.76, 0.47, 0.052, "#fff2d2"),
        "horizon": 0.60,
        "clouds": [(0.24, 0.26, 0.18, 0.04), (0.56, 0.20, 0.12, 0.03)],
        "cloud_color": "#ffe4c8",
        "layers": [
            {"type": "peaks", "base": 0.60, "color": "#3f6e85",
             "peaks": [(0.10, 0.045, 0.10), (0.22, 0.028, 0.08)]},
        ],
        "water": {"sun_x": 0.76, "glint_color": "#ffe9c8", "reflection_color": "#ffd9a6", "count": 110},
        "props": [
            ("sailboat", {"x": 0.86, "base": 0.665, "size": 0.06, "color": "#123449", "sail": "#ffeccf"}),
            ("hotpot", {"x": 0.34, "base": 0.97, "size": 0.26, "color": "#1b2c3a", "steam_color": "#dff4fb", "accent": "#ff9d6b"}),
            ("person", {"x": 0.62, "base": 1.02, "size": 0.20, "color": "#0e2c3d"}),
        ],
        "birds": [(0.50, 0.22, 1.0), (0.57, 0.18, 0.8), (0.64, 0.24, 0.7)],
        "bird_color": "#fff3e2",
        "title": "青岛海鲜市场避坑指南",
        "subtitle": "团岛市场 · 加工店推荐",
        "tag": "攻略 · 美食",
    }


def article_huashan_sunrise():
    return {
        "sky": [(0.0, "#1d2a55"), (0.22, "#5a4a7e"), (0.40, "#c96a5c"), (0.54, "#f6a85c"), (0.62, "#ffd28a"),
                (0.70, "#f0b06a"), (1.0, "#4a3a45")],
        "glow": (0.56, 0.58, 0.44, "#ffd68e", 180),
        "sun": (0.56, 0.585, 0.060, "#fff4cf"),
        "horizon": None,
        "clouds": [],
        "layers": [
            {"type": "peaks", "base": 0.78, "color": "#6d5a6c",
             "peaks": [(0.10, 0.24, 0.09), (0.28, 0.16, 0.08), (0.80, 0.22, 0.10), (0.96, 0.30, 0.10)]},
            {"type": "peaks", "base": 0.92, "color": "#2c2433",
             "peaks": [(0.16, 0.26, 0.09), (0.44, 0.14, 0.12), (0.86, 0.30, 0.10)]},
        ],
        "mist": [(0.0, 1.0, 0.80, 0.06, "#ffe2c0", 150, 24), (0.0, 1.0, 0.87, 0.05, "#ffd9b0", 130, 24)],
        "props": [
            ("person", {"x": 0.30, "base": 0.905, "size": 0.17, "color": "#1e1826"}),
            ("person", {"x": 0.345, "base": 0.905, "size": 0.15, "color": "#241d2d"}),
        ],
        "birds": [(0.66, 0.30, 0.9), (0.72, 0.26, 0.7)],
        "bird_color": "#3a2c3c",
        "title": "华山夜爬看日出",
        "subtitle": "玉泉院 · 东峰观日台",
        "tag": "攻略 · 摄影",
    }


def article_xiamen_cycling():
    return {
        "sky": [(0.0, "#2a7cb8"), (0.28, "#79c1e4"), (0.52, "#d6eff6"), (0.585, "#f7ead2"),
                (0.60, "#2ba0b4"), (0.82, "#14809a"), (1.0, "#0a5772")],
        "glow": (0.80, 0.30, 0.28, "#fff6d8", 110),
        "sun": (0.80, 0.30, 0.042, "#fffbe8"),
        "horizon": 0.60,
        "clouds": [(0.22, 0.20, 0.18, 0.04), (0.54, 0.26, 0.12, 0.03)],
        "layers": [
            {"type": "peaks", "base": 0.60, "color": "#4f8fa6",
             "peaks": [(0.42, 0.036, 0.10), (0.56, 0.022, 0.07)]},
        ],
        "water": {"sun_x": 0.80, "glint_color": "#d9f6fd", "reflection_color": "#fff2d6", "count": 90},
        "props": [
            ("sailboat", {"x": 0.70, "base": 0.66, "size": 0.065, "color": "#1c4158", "sail": "#ffffff"}),
            ("island", {"x": 0.90, "base": 0.605, "width": 0.18, "height": 0.03, "color": "#236f80"}),
            ("road", {"pts": [(0.0, 1.02), (0.28, 0.90), (0.56, 0.86), (0.82, 0.92), (1.0, 1.0)], "width": 84, "color": "#5c6670"}),
            ("bike", {"x": 0.38, "base": 0.965, "size": 0.13, "color": "#16222e"}),
            ("palm", {"x": 0.94, "base": 1.03, "height": 0.72, "lean": -0.18, "color": "#0b3a44"}),
        ],
        "birds": [(0.34, 0.22, 1.0), (0.40, 0.18, 0.8)],
        "bird_color": "#ffffff",
        "title": "厦门环岛路骑行",
        "subtitle": "曾厝垵 · 音乐广场 · 海风",
        "tag": "攻略 · 自驾骑行",
    }


def article_chengdu_panda():
    return {
        "sky": [(0.0, "#3d7458"), (0.28, "#75ad84"), (0.54, "#cfe8c8"), (0.66, "#b4d6ad"), (0.82, "#6da377"), (1.0, "#2a5341")],
        "glow": (0.32, 0.22, 0.30, "#fffbe0", 110),
        "horizon": None,
        "clouds": [(0.66, 0.18, 0.18, 0.035)],
        "layers": [
            {"type": "ridge", "base": 0.70, "amp": 0.08, "color": "#84b492", "seed": 71, "freq": 1.2},
            {"type": "ridge", "base": 0.82, "amp": 0.055, "color": "#4f8763", "seed": 72, "freq": 1.5},
        ],
        "mist": [(0.0, 1.0, 0.70, 0.03, "#ffffff", 80)],
        "props": [
            ("bamboo", {"x": 0.07, "base": 1.04, "height": 0.95, "lean": 0.03, "color": "#1d4c3a", "seed": 21}),
            ("bamboo", {"x": 0.13, "base": 1.04, "height": 0.80, "lean": -0.02, "color": "#28604c", "seed": 22}),
            ("bamboo", {"x": 0.20, "base": 1.05, "height": 0.66, "lean": 0.04, "color": "#2c6a54", "seed": 23}),
            ("bamboo", {"x": 0.90, "base": 1.04, "height": 0.92, "lean": -0.03, "color": "#1d4c3a", "seed": 24}),
            ("bamboo", {"x": 0.83, "base": 1.04, "height": 0.70, "lean": 0.03, "color": "#28604c", "seed": 25}),
            ("panda", {"x": 0.58, "base": 0.99, "size": 0.44, "white": "#f5f7f2", "black": "#1b2420"}),
        ],
        "title": "成都熊猫基地早鸟攻略",
        "subtitle": "月亮产房 · 清晨看熊猫",
        "tag": "攻略 · 亲子",
    }


def article_sanya_resort():
    return {
        "sky": [(0.0, "#3a3f7a"), (0.24, "#8c5b8e"), (0.42, "#e58a6e"), (0.56, "#ffc78e"), (0.585, "#ffb277"),
                (0.60, "#3d7d98"), (0.80, "#2a5e7c"), (1.0, "#173d58")],
        "glow": (0.30, 0.48, 0.42, "#ffd2a0", 150),
        "sun": (0.30, 0.485, 0.056, "#fff0cc"),
        "horizon": 0.60,
        "clouds": [(0.64, 0.26, 0.18, 0.04), (0.88, 0.34, 0.12, 0.03)],
        "cloud_color": "#ffd8c0",
        "layers": [
            {"type": "peaks", "base": 0.60, "color": "#5c4a78",
             "peaks": [(0.86, 0.04, 0.10), (0.96, 0.028, 0.06)]},
        ],
        "water": {"sun_x": 0.30, "glint_color": "#ffdcb8", "reflection_color": "#ffd0a0", "count": 110},
        "props": [
            ("island", {"x": 0.90, "base": 0.605, "width": 0.20, "height": 0.03, "color": "#2f3a5c"}),
            ("house", {"x": 0.72, "base": 0.80, "width": 0.22, "height": 0.18, "wall": "#41304a", "roof": "#2c2038", "window": "#ffd58a", "lit": True}),
            ("house", {"x": 0.88, "base": 0.80, "width": 0.16, "height": 0.13, "wall": "#3a2b44", "roof": "#281d33", "window": "#ffd58a", "lit": True}),
            ("palm", {"x": 0.10, "base": 1.04, "height": 1.00, "lean": 0.20, "color": "#231a30"}),
            ("palm", {"x": 0.24, "base": 1.05, "height": 0.76, "lean": 0.12, "color": "#2a2037"}),
            ("umbrella", {"x": 0.44, "base": 0.99, "r": 0.085, "color": "#ffb37a", "pole_color": "#2a2037"}),
        ],
        "title": "三亚亚龙湾度假酒店实测",
        "subtitle": "私家沙滩 · 亲子泳池",
        "tag": "攻略 · 民宿酒店",
    }


def article_draft_chuanxi():
    return {
        "sky": [(0.0, "#2c4a63"), (0.28, "#5d8a9a"), (0.52, "#c8ddd8"), (0.62, "#dfe8e0"), (0.74, "#8baea8"), (1.0, "#2e4a50")],
        "glow": (0.70, 0.30, 0.26, "#fffbe8", 90),
        "horizon": None,
        "clouds": [(0.26, 0.22, 0.20, 0.04), (0.62, 0.32, 0.16, 0.035)],
        "layers": [
            {"type": "peaks", "base": 0.76, "snow": "#f2f8f6", "color": "#7997a3",
             "peaks": [(0.16, 0.30, 0.13), (0.40, 0.40, 0.15), (0.66, 0.30, 0.13), (0.88, 0.22, 0.11)]},
            {"type": "ridge", "base": 0.84, "amp": 0.055, "color": "#476b70", "seed": 81, "freq": 1.3},
            {"type": "ridge", "base": 0.94, "amp": 0.04, "color": "#2a4a4f", "seed": 82, "freq": 1.7},
        ],
        "mist": [(0.0, 1.0, 0.76, 0.04, "#ffffff", 100), (0.1, 0.8, 0.86, 0.035, "#ffffff", 80)],
        "props": [
            ("road", {"pts": [(0.30, 1.04), (0.44, 0.93), (0.58, 0.88), (0.72, 0.90), (0.82, 0.99)], "width": 46, "color": "#2f3e44"}),
            ("roof", {"x": 0.12, "base": 0.98, "width": 0.13, "height": 0.075, "color": "#26363b", "wall": "#4b5a58"}),
            ("roof", {"x": 0.92, "base": 0.97, "width": 0.12, "height": 0.07, "color": "#26363b", "wall": "#4b5a58"}),
            ("bus", {"x": 0.62, "base": 0.90, "size": 0.085, "color": "#1c2c32", "glass": "#d7e8ea"}),
        ],
        "birds": [(0.50, 0.24, 0.9), (0.56, 0.20, 0.7)],
        "bird_color": "#34525a",
        "title": "川西自驾环线五日规划中",
        "subtitle": "康定 · 新都桥 · 稻城亚丁",
        "tag": "攻略 · 草稿",
    }


def article_pending_shapowei():
    return {
        "sky": [(0.0, "#5d7fb0"), (0.26, "#a3b8d4"), (0.46, "#f3c9b0"), (0.56, "#ffd9b8"), (0.585, "#6693a8"),
                (0.60, "#447f96"), (0.82, "#33647a"), (1.0, "#1f3f52")],
        "glow": (0.26, 0.46, 0.34, "#ffe2c4", 120),
        "sun": (0.26, 0.47, 0.045, "#fff3dc"),
        "horizon": 0.60,
        "clouds": [(0.60, 0.24, 0.18, 0.04), (0.84, 0.18, 0.12, 0.03)],
        "cloud_color": "#ffe6d4",
        "layers": [
            {"type": "ridge", "base": 0.60, "amp": 0.035, "color": "#6f86a4", "seed": 91, "freq": 1.3},
        ],
        "water": {"sun_x": 0.26, "glint_color": "#ffe4c8", "reflection_color": "#ffd8b8", "count": 80},
        "props": [
            ("sailboat", {"x": 0.40, "base": 0.72, "size": 0.09, "color": "#27384f", "sail": "#ffe9d2"}),
            ("sailboat", {"x": 0.58, "base": 0.66, "size": 0.055, "color": "#32465e", "sail": "#fff1e0"}),
            ("house", {"x": 0.14, "base": 1.00, "width": 0.22, "height": 0.20, "wall": "#b56a5c", "roof": "#7a3f46", "window": "#ffe0a3", "lit": True}),
            ("house", {"x": 0.32, "base": 1.01, "width": 0.17, "height": 0.15, "wall": "#c27a66", "roof": "#84474d", "window": "#ffe0a3", "lit": True}),
            ("house", {"x": 0.84, "base": 1.00, "width": 0.20, "height": 0.18, "wall": "#a85f57", "roof": "#733b44", "window": "#ffe0a3", "lit": True}),
            ("lantern", {"x": 0.50, "y": 0.72, "r": 0.016, "color": "#ffc172", "line_color": "#2b3a4c"}),
        ],
        "birds": [(0.70, 0.24, 0.9), (0.76, 0.20, 0.7)],
        "bird_color": "#3d4d63",
        "title": "厦门沙坡尾艺术西区",
        "subtitle": "老渔港 · 涂鸦墙 · 咖啡馆",
        "tag": "攻略 · 待审核",
    }


def article_rejected_tour():
    return {
        "sky": [(0.0, "#3e5266"), (0.30, "#7d93a6"), (0.56, "#c3d0d6"), (0.66, "#b3c1c8"), (0.80, "#7c8e98"), (1.0, "#3b4a55")],
        "glow": (0.72, 0.32, 0.24, "#fff6e0", 70),
        "horizon": None,
        "clouds": [(0.30, 0.26, 0.20, 0.04)],
        "cloud_color": "#e8eef2",
        "layers": [
            {"type": "ridge", "base": 0.72, "amp": 0.05, "color": "#8a9ba7", "seed": 101, "freq": 1.2},
            {"type": "ridge", "base": 0.82, "amp": 0.04, "color": "#6a7c88", "seed": 102, "freq": 1.5},
        ],
        "props": [
            ("road", {"pts": [(0.50, 0.75), (0.48, 0.86), (0.42, 1.0)], "width": 30, "color": "#4a5560"}),
            ("road", {"pts": [(0.0, 0.96), (0.34, 0.93), (0.60, 0.94), (1.0, 0.98)], "width": 70, "color": "#4f5b66"}),
            ("bus", {"x": 0.58, "base": 0.945, "size": 0.20, "color": "#2c3a46", "glass": "#dbe6ea"}),
            ("roof", {"x": 0.10, "base": 0.98, "width": 0.13, "height": 0.075, "color": "#3a4954", "wall": "#596873"}),
            ("roof", {"x": 0.24, "base": 0.98, "width": 0.10, "height": 0.06, "color": "#3a4954", "wall": "#596873"}),
        ],
        "birds": [(0.30, 0.26, 0.9), (0.36, 0.22, 0.7)],
        "bird_color": "#47586a",
        "title": "某低价一日游购物团体验",
        "subtitle": "示例封面 · 正文含广告已驳回",
        "tag": "攻略 · 已驳回",
    }


def article_offshelf_homestay():
    return {
        "sky": [(0.0, "#2e2a55"), (0.24, "#6c4a82"), (0.42, "#c27593"), (0.55, "#f0a98f"), (0.585, "#dfa088"),
                (0.60, "#42647f"), (0.82, "#2e4a68"), (1.0, "#1a2e48")],
        "glow": (0.74, 0.40, 0.36, "#ffd4b4", 140),
        "sun": (0.74, 0.41, 0.050, "#fff1d8"),
        "horizon": 0.60,
        "clouds": [(0.26, 0.26, 0.18, 0.04), (0.56, 0.18, 0.12, 0.03)],
        "cloud_color": "#ffd9c8",
        "layers": [
            {"type": "ridge", "base": 0.60, "amp": 0.055, "color": "#5a4a7a", "seed": 111, "freq": 1.1},
        ],
        "water": {"sun_x": 0.74, "glint_color": "#ffd9c0", "reflection_color": "#ffc9a8", "count": 90},
        "props": [
            ("house", {"x": 0.24, "base": 0.92, "width": 0.26, "height": 0.22, "wall": "#5a3d55", "roof": "#3d2a45", "window": "#ffd58a", "lit": True}),
            ("house", {"x": 0.44, "base": 0.90, "width": 0.18, "height": 0.15, "wall": "#52364e", "roof": "#37253f", "window": "#ffcf7a", "lit": True}),
            ("willow", {"x": 0.88, "base": 1.03, "height": 0.72, "color": "#2b2a45", "seed": 9}),
            ("lantern", {"x": 0.60, "y": 0.70, "r": 0.020, "color": "#ffbf72", "line_color": "#2d2440"}),
            ("lantern", {"x": 0.10, "y": 0.68, "r": 0.018, "color": "#ffb269", "line_color": "#2d2440"}),
        ],
        "birds": [(0.66, 0.26, 0.9), (0.72, 0.22, 0.7)],
        "bird_color": "#3a2f52",
        "title": "某网红民宿实拍",
        "subtitle": "示例封面 · 图片侵权已下架",
        "tag": "攻略 · 已下架",
    }


def banner_sanya():
    cfg = scene_sanya_base(wide=True)
    cfg.update({
        "title": "三亚 · 热带海岛度假",
        "subtitle": "亚龙湾 · 蜈支洲岛 · 后海村，一次玩够",
        "tag": "精选专题",
        "text_scale": 1.22,
    })
    return cfg


def banner_chengdu():
    return {
        "size": (1200, 420),
        "sky": [(0.0, "#3b1d22"), (0.26, "#7d3326"), (0.50, "#c85a33"), (0.72, "#ef9a5a"), (0.86, "#f6c186"), (1.0, "#5e2a26")],
        "glow": (0.70, 0.34, 0.40, "#ffd69a", 150),
        "sun": (0.70, 0.345, 0.048, "#fff2d0"),
        "horizon": None,
        "clouds": [(0.24, 0.28, 0.18, 0.04), (0.52, 0.20, 0.12, 0.03)],
        "cloud_color": "#ffd9b4",
        "layers": [
            {"type": "ridge", "base": 0.74, "amp": 0.07, "color": "#7a3c34", "seed": 121, "freq": 1.1},
            {"type": "ridge", "base": 0.84, "amp": 0.05, "color": "#57292a", "seed": 122, "freq": 1.5},
        ],
        "mist": [(0.0, 1.0, 0.66, 0.035, "#ffd9b0", 60)],
        "props": [
            ("bamboo", {"x": 0.05, "base": 1.04, "height": 0.90, "lean": 0.04, "color": "#2c1a1e", "seed": 31}),
            ("bamboo", {"x": 0.10, "base": 1.05, "height": 0.72, "lean": -0.02, "color": "#3a2226", "seed": 32}),
            ("roof", {"x": 0.86, "base": 1.0, "width": 0.18, "height": 0.12, "color": "#2a181c", "wall": "#5b2e2c"}),
            ("roof", {"x": 0.72, "base": 1.02, "width": 0.14, "height": 0.09, "color": "#2f1b1f", "wall": "#66352f"}),
            ("lantern", {"x": 0.62, "y": 0.52, "r": 0.022, "color": "#ffb057", "line_color": "#3b1d22"}),
            ("lantern", {"x": 0.94, "y": 0.44, "r": 0.020, "color": "#ff9a4a", "line_color": "#3b1d22"}),
            ("hotpot", {"x": 0.36, "base": 0.99, "size": 0.20, "color": "#281417", "steam_color": "#ffd9b0", "accent": "#ffb347"}),
        ],
        "birds": [(0.50, 0.28, 0.9), (0.56, 0.24, 0.7)],
        "bird_color": "#3d1f22",
        "title": "成都 · 烟火美食之都",
        "subtitle": "火锅 · 熊猫 · 青城山，慢下来才叫成都",
        "tag": "精选专题",
        "text_scale": 1.22,
    }


def banner_xiamen():
    cfg = scene_xiamen_base(wide=True)
    cfg.update({
        "title": "厦门 · 文艺海岛慢生活",
        "subtitle": "鼓浪屿 · 环岛路 · 沙坡尾，海风与老别墅",
        "tag": "精选专题",
        "text_scale": 1.22,
    })
    return cfg


def banner_xian():
    cfg = scene_xian_base(wide=True)
    cfg.update({
        "title": "西安 · 十三朝古都",
        "subtitle": "城墙 · 兵马俑 · 回民街，一城看尽长安",
        "tag": "精选专题",
        "text_scale": 1.22,
    })
    return cfg


# 头像：200×200，主题渐变 + 昵称首字 + 轻装饰（≤ 20 KB）
AVATARS = {
    "avatar-xiaohai": {"char": "海", "colors": ("#1e6fb0", "#57c4d8"), "accent": "#d8f6ff"},
    "avatar-muzi": {"char": "木", "colors": ("#2b7a5a", "#8fd39a"), "accent": "#e6fbe8"},
    "avatar-lele": {"char": "乐", "colors": ("#c85a3a", "#f6b26b"), "accent": "#fff0d8"},
    "avatar-fengzi": {"char": "风", "colors": ("#4a4f9e", "#9aa6e6"), "accent": "#e8ebff"},
    "avatar-youyou": {"char": "悠", "colors": ("#8a4a8f", "#e39ac2"), "accent": "#ffe6f3"},
}


def render_avatar(spec):
    size = 200
    c1, c2 = C(spec["colors"][0]), C(spec["colors"][1])
    img = Image.new("RGB", (size, size))
    d = ImageDraw.Draw(img)
    for y in range(size):
        t = y / (size - 1)
        col = lerp(c1, c2, t)
        d.line([(0, y), (size, y)], fill=col)
    # 左上柔光圆 + 右下深色弧，形成层次
    soft_glow(img, size * 0.28, size * 0.24, size * 0.62, "#ffffff", 110, blur=18)
    overlay = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    od = ImageDraw.Draw(overlay)
    od.ellipse([size * 0.52, size * 0.58, size * 1.20, size * 1.26], fill=darken(c1, 0.30) + (120,))
    od.ellipse([-size * 0.20, size * 0.70, size * 0.52, size * 1.42], fill=darken(c1, 0.20) + (80,))
    overlay = overlay.filter(ImageFilter.GaussianBlur(10))
    img.paste(overlay, (0, 0), overlay)
    d = ImageDraw.Draw(img)
    # 细外圈
    d.ellipse([6, 6, size - 6, size - 6], outline=lighten(c2, 0.55), width=3)
    f = load_font(FONT_BOLD, 104)
    ch = spec["char"]
    tw = d.textlength(ch, font=f)
    bbox = d.textbbox((0, 0), ch, font=f)
    th = bbox[3] - bbox[1]
    tx = (size - tw) / 2
    ty = (size - th) / 2 - bbox[1]
    d.text((tx, ty + 4), ch, font=f, fill=darken(c1, 0.35))
    d.text((tx, ty), ch, font=f, fill=spec["accent"])
    # 底部小横线装饰
    d.line([(size * 0.38, size * 0.84), (size * 0.62, size * 0.84)], fill=spec["accent"], width=4)
    return img


SCENES = {
    # 目的地（8）
    "dest-sanya": lambda: {**scene_sanya_base(), "title": "三亚", "subtitle": "热带海岛度假天堂 · 亚龙湾 · 蜈支洲岛 · 后海村", "tag": "DESTINATION · 海南"},
    "dest-lijiang": lambda: {**scene_lijiang(), "title": "丽江", "subtitle": "雪山下的古城与慢生活 · 束河 · 大研", "tag": "DESTINATION · 云南"},
    "dest-xiamen": lambda: {**scene_xiamen_base(), "title": "厦门", "subtitle": "文艺海岛与大学校园 · 鼓浪屿 · 环岛路 · 沙坡尾", "tag": "DESTINATION · 福建"},
    "dest-chengdu": lambda: {**scene_chengdu_base(), "title": "成都", "subtitle": "烟火气十足的美食之都 · 火锅 · 熊猫 · 雪山", "tag": "DESTINATION · 四川"},
    "dest-qingdao": lambda: {**scene_qingdao(), "title": "青岛", "subtitle": "红瓦绿树 碧海蓝天 · 老城 · 啤酒 · 海鲜", "tag": "DESTINATION · 山东"},
    "dest-xian": lambda: {**scene_xian_base(), "title": "西安", "subtitle": "十三朝古都 · 城墙 · 兵马俑 · 回民街", "tag": "DESTINATION · 陕西"},
    "dest-hangzhou": lambda: {**scene_hangzhou(), "title": "杭州", "subtitle": "上有天堂 下有苏杭 · 西湖十景 · 龙井茶山", "tag": "DESTINATION · 浙江"},
    "dest-guilin": lambda: {**scene_guilin(), "title": "桂林", "subtitle": "山水甲天下 · 漓江竹筏 · 阳朔田园", "tag": "DESTINATION · 广西"},
    # 轮播（4）
    "banner-sanya": banner_sanya,
    "banner-chengdu": banner_chengdu,
    "banner-xiamen": banner_xiamen,
    "banner-xian": banner_xian,
    # 攻略封面（19）
    "sanya-family": article_sanya_family,
    "chengdu-food": article_chengdu_food,
    "qingdao-oldtown": article_qingdao_oldtown,
    "xian-citywall": article_xian_citywall,
    "xiamen-gulangyu": article_xiamen_gulangyu,
    "lijiang-ancient": article_lijiang_ancient,
    "hangzhou-westlake": article_hangzhou_westlake,
    "guilin-river": article_guilin_river,
    "sanya-houhai": article_sanya_houhai,
    "qingcheng-hike": article_qingcheng_hike,
    "qingdao-seafood": article_qingdao_seafood,
    "huashan-sunrise": article_huashan_sunrise,
    "xiamen-cycling": article_xiamen_cycling,
    "chengdu-panda": article_chengdu_panda,
    "sanya-resort": article_sanya_resort,
    "draft-chuanxi": article_draft_chuanxi,
    "pending-shapowei": article_pending_shapowei,
    "rejected-tour": article_rejected_tour,
    "offshelf-homestay": article_offshelf_homestay,
}


def encode_jpeg(img, limit_kb):
    """按质量从高到低尝试，直到字节数不超过 limit_kb。"""
    for q in range(86, 29, -4):
        buf = io.BytesIO()
        img.save(buf, "JPEG", quality=q, optimize=True, progressive=True, subsampling=2)
        data = buf.getvalue()
        if len(data) <= limit_kb * 1024:
            return data, q
    raise RuntimeError("无法在质量下限内压到目标体积")


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    results = {}
    total = 0
    for name, builder in SCENES.items():
        img = render_scene(builder())
        data, q = encode_jpeg(img, MAX_SINGLE_KB)
        path = os.path.join(OUT_DIR, name + ".jpg")
        with open(path, "wb") as f:
            f.write(data)
        # 自检：真实 JPEG 头
        assert data[:3] == b"\xff\xd8\xff", name
        results[name + ".jpg"] = (len(data), q, img.size)
        total += len(data)

    for name, spec in AVATARS.items():
        img = render_avatar(spec)
        data, q = encode_jpeg(img, AVATAR_MAX_KB)
        path = os.path.join(OUT_DIR, name + ".jpg")
        with open(path, "wb") as f:
            f.write(data)
        assert data[:3] == b"\xff\xd8\xff", name
        results[name + ".jpg"] = (len(data), q, img.size)
        total += len(data)

    print(f"输出目录：{OUT_DIR}")
    for name in sorted(results):
        size, q, dim = results[name]
        print(f"  {name:28s} {dim[0]}x{dim[1]:<4d} {size / 1024:6.1f} KB  q={q}")
    print(f"合计 {len(results)} 张，总大小 {total / 1024:.1f} KB（上限 {MAX_TOTAL_KB} KB）")
    if total > MAX_TOTAL_KB * 1024:
        print("ERROR: 总大小超限", file=sys.stderr)
        sys.exit(1)


if __name__ == "__main__":
    main()