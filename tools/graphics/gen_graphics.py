#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Generator grafik aplikacji.

Tworzy zasoby modułu :core:designsystem:

  * ikony warunków pogodowych — wielobarwne rysunki wektorowe (VectorDrawable) w trzech
    paletach: `_light` na jasne tło, `_dark` na ciemne i `_sky` wprost na dziennym niebie;
  * ikony interfejsu — jednobarwne rysunki wektorowe, barwione w aplikacji kolorem motywu;
  * ikony skrótów aplikacji (przytrzymanie ikony w launcherze) — znak w kółku, gotowy do pokazania;
  * tła nieba — obrazy WebP (gradient + miękkie chmury) dla scen pogodowych, w dzień i w nocy;
    spadający deszcz i śnieg, migoczące gwiazdy, płynące chmury, mgłę, słońce i błyskawice
    rysuje aplikacja (animacja), więc na obrazach ich nie ma.

Wszystko jest rysowane tutaj od zera (pycairo + Pillow), więc grafiki są własne i odtwarzalne:

    python3 tools/graphics/gen_graphics.py             # zapis do zasobów
    python3 tools/graphics/gen_graphics.py --preview D # dodatkowo arkusze podglądu PNG w katalogu D

Kształty definiuje się raz, jako rysowanie na kontekście cairo; z tej samej definicji powstaje
podgląd PNG i dane ścieżek dla VectorDrawable.
"""

import argparse
import math
import os
import random

import cairo
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.normpath(os.path.join(HERE, "..", "..", "core", "designsystem", "src", "main", "res"))
HEADER = "<!-- Wygenerowane przez tools/graphics/gen_graphics.py — nie edytować ręcznie. -->"
TAU = 2 * math.pi


# --------------------------------------------------------------------------- #
# Warstwy rysunku wektorowego
# --------------------------------------------------------------------------- #

class Layer:
    """Jedna ścieżka rysunku: `build(ctx)` buduje kształt, reszta to styl."""

    def __init__(self, build, fill=None, stroke=None, width=0, clip=None):
        # Grubość linii tylko całkowita: narzędzia renderujące podglądy na komputerze czytają
        # atrybuty liczbowe według ustawień regionalnych systemu i przy przecinku dziesiętnym
        # (np. polskich) wartość "2.2" gubią — linia wychodzi włosowata. Urządzeń to nie dotyczy,
        # ale podgląd ma wyglądać tak samo jak aplikacja. Współrzędne ścieżek są od tego wolne.
        if width != int(width):
            raise ValueError("grubość linii musi być liczbą całkowitą, jest %r" % (width,))
        self.build, self.fill, self.stroke, self.width, self.clip = build, fill, stroke, int(width), clip


def rgb(color):
    color = color.lstrip("#")
    if len(color) == 8:  # AARRGGBB
        a, color = int(color[:2], 16) / 255.0, color[2:]
    else:
        a = 1.0
    return tuple(int(color[i:i + 2], 16) / 255.0 for i in (0, 2, 4)) + (a,)


def path_data(build):
    """Ścieżka zbudowana na kontekście cairo jako `pathData` VectorDrawable (M/L/C/Z)."""
    ctx = cairo.Context(cairo.RecordingSurface(cairo.CONTENT_COLOR_ALPHA, None))
    build(ctx)
    num = lambda v: ("%.2f" % v).rstrip("0").rstrip(".")
    parts = []
    for kind, points in ctx.copy_path():
        if kind == cairo.PATH_MOVE_TO:
            parts.append("M%s,%s" % (num(points[0]), num(points[1])))
        elif kind == cairo.PATH_LINE_TO:
            parts.append("L%s,%s" % (num(points[0]), num(points[1])))
        elif kind == cairo.PATH_CURVE_TO:
            parts.append("C%s" % " ".join("%s,%s" % (num(points[i]), num(points[i + 1])) for i in (0, 2, 4)))
        elif kind == cairo.PATH_CLOSE_PATH:
            parts.append("Z")
    return "".join(parts)


def vector_xml(layers, size):
    lines = ['<?xml version="1.0" encoding="utf-8"?>', HEADER,
             '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
             '    android:width="%ddp"' % size, '    android:height="%ddp"' % size,
             '    android:viewportWidth="%d"' % size, '    android:viewportHeight="%d">' % size]
    for layer in layers:
        attrs = ['android:pathData="%s"' % path_data(layer.build)]
        if layer.fill:
            attrs.append('android:fillColor="%s"' % layer.fill)
        if layer.stroke:
            attrs += ['android:strokeColor="%s"' % layer.stroke, 'android:strokeWidth="%d"' % layer.width,
                      'android:strokeLineCap="round"', 'android:strokeLineJoin="round"']
        indent = "    "
        if layer.clip:
            lines += ["    <group>", '        <clip-path android:pathData="%s" />' % path_data(layer.clip)]
            indent = "        "
        lines.append(indent + "<path")
        lines += [indent + "    " + a for a in attrs[:-1]] + [indent + "    " + attrs[-1] + " />"]
        if layer.clip:
            lines.append("    </group>")
    lines.append("</vector>")
    return "\n".join(lines) + "\n"


def draw_layers(ctx, layers):
    """Ten sam rysunek na zwykłym kontekście cairo — do podglądu PNG."""
    ctx.set_line_cap(cairo.LINE_CAP_ROUND)
    ctx.set_line_join(cairo.LINE_JOIN_ROUND)
    for layer in layers:
        ctx.save()
        if layer.clip:
            layer.clip(ctx)
            ctx.clip()
        ctx.new_path()
        layer.build(ctx)
        if layer.fill:
            ctx.set_source_rgba(*rgb(layer.fill))
            ctx.fill_preserve()
        if layer.stroke:
            ctx.set_source_rgba(*rgb(layer.stroke))
            ctx.set_line_width(layer.width)
            ctx.stroke_preserve()
        ctx.new_path()
        ctx.restore()


# --------------------------------------------------------------------------- #
# Elementy ikon warunków (pole 48 × 48)
# --------------------------------------------------------------------------- #

def _circle_cross(c1, c2):
    """Górny punkt przecięcia dwóch okręgów (x, y, r) — „dolinka" między płatami chmury."""
    (x1, y1, r1), (x2, y2, r2) = c1, c2
    d = math.hypot(x2 - x1, y2 - y1)
    a = (r1 * r1 - r2 * r2 + d * d) / (2 * d)
    h = math.sqrt(max(r1 * r1 - a * a, 0.0))
    px, py = x1 + a * (x2 - x1) / d, y1 + a * (y2 - y1) / d
    ox, oy = -(y2 - y1) / d * h, (x2 - x1) / d * h
    return min(((px + ox, py + oy), (px - ox, py - oy)), key=lambda p: p[1])


def cloud(ox, oy, s):
    """Zamknięty obrys chmury (zgodnie z ruchem wskazówek zegara); bazowo 33,5 × 22 w (2..35,5; 0..22)."""
    c1, c2, c3 = (9.0, 15.0, 7.0), (17.5, 9.5, 9.5), (27.5, 14.0, 8.0)
    i12, i23 = _circle_cross(c1, c2), _circle_cross(c2, c3)
    angle = lambda c, p: math.atan2(p[1] - c[1], p[0] - c[0])

    def build(ctx):
        def arc(c, start, end):
            while end < start:
                end += TAU
            ctx.arc(ox + c[0] * s, oy + c[1] * s, c[2] * s, start, end)
        ctx.new_sub_path()
        arc(c1, math.pi / 2, angle(c1, i12))
        arc(c2, angle(c2, i12), angle(c2, i23))
        arc(c3, angle(c3, i23), math.pi / 2)
        ctx.close_path()
    return build


def outside(shape):
    """Obszar przycięcia „wszędzie poza kształtem": prostokąt pola obiegany przeciwnie do kształtu."""
    def build(ctx):
        ctx.move_to(-8, -8)
        ctx.line_to(-8, 56)
        ctx.line_to(56, 56)
        ctx.line_to(56, -8)
        ctx.close_path()
        shape(ctx)
    return build


def sun(cx, cy, r, lobes=12, depth=0.075):
    """Słońce jako tarcza o falistym brzegu."""
    def build(ctx):
        steps = lobes * 10
        for i in range(steps):
            t = TAU * i / steps
            rr = r * (1 + depth * math.cos(lobes * t))
            (ctx.move_to if i == 0 else ctx.line_to)(cx + rr * math.cos(t), cy + rr * math.sin(t))
        ctx.close_path()
    return build


def rays(cx, cy, inner, outer, count=8):
    def build(ctx):
        for i in range(count):
            t = TAU * i / count - math.pi / 2
            ctx.move_to(cx + inner * math.cos(t), cy + inner * math.sin(t))
            ctx.line_to(cx + outer * math.cos(t), cy + outer * math.sin(t))
    return build


def moon(cx, cy, r):
    """Sierp: tarcza z wyciętym przesuniętym okręgiem."""
    inner = (cx + 0.46 * r, cy - 0.30 * r, 0.86 * r)
    d = math.hypot(inner[0] - cx, inner[1] - cy)
    a = (r * r - inner[2] ** 2 + d * d) / (2 * d)
    h = math.sqrt(r * r - a * a)
    px, py = cx + a * (inner[0] - cx) / d, cy + a * (inner[1] - cy) / d
    ox, oy = -(inner[1] - cy) / d * h, (inner[0] - cx) / d * h
    p1, p2 = (px + ox, py + oy), (px - ox, py - oy)

    def build(ctx):
        a1, a2 = math.atan2(p1[1] - cy, p1[0] - cx), math.atan2(p2[1] - cy, p2[0] - cx)
        while a2 < a1:
            a2 += TAU
        ctx.new_sub_path()
        ctx.arc(cx, cy, r, a1, a2)
        b2, b1 = math.atan2(p2[1] - inner[1], p2[0] - inner[0]), math.atan2(p1[1] - inner[1], p1[0] - inner[0])
        while b1 > b2:
            b1 -= TAU
        ctx.arc_negative(inner[0], inner[1], inner[2], b2, b1)
        ctx.close_path()
    return build


def drop(cx, cy, h):
    """Kropla o wysokości h, środek w (cx, cy)."""
    rr = h * 0.36
    top, yc = cy - h / 2, cy + h / 2 - rr

    def build(ctx):
        ctx.move_to(cx, top)
        ctx.curve_to(cx + rr * 0.25, top + h * 0.22, cx + rr, yc - rr * 0.95, cx + rr, yc)
        ctx.arc(cx, yc, rr, 0, math.pi)
        ctx.curve_to(cx - rr, yc - rr * 0.95, cx - rr * 0.25, top + h * 0.22, cx, top)
        ctx.close_path()
    return build


def dot(cx, cy, r):
    def build(ctx):
        ctx.new_sub_path()
        ctx.arc(cx, cy, r, 0, TAU)
        ctx.close_path()
    return build


def flake(cx, cy, r):
    """Płatek: trzy przecinające się kreski."""
    def build(ctx):
        for i in range(3):
            t = math.pi * i / 3 + math.pi / 2
            ctx.move_to(cx - r * math.cos(t), cy - r * math.sin(t))
            ctx.line_to(cx + r * math.cos(t), cy + r * math.sin(t))
    return build


def bolt(cx, cy, s):
    points = [(2.5, -8), (-5, 1.5), (-0.5, 1.5), (-2.5, 8), (5, -2), (0.5, -2)]

    def build(ctx):
        for i, (x, y) in enumerate(points):
            (ctx.move_to if i == 0 else ctx.line_to)(cx + x * s, cy + y * s)
        ctx.close_path()
    return build


def lines(*segments):
    def build(ctx):
        for x1, y1, x2, y2 in segments:
            ctx.move_to(x1, y1)
            ctx.line_to(x2, y2)
    return build


def combine(*builders):
    def build(ctx):
        for b in builders:
            b(ctx)
    return build


def wind_lines(ox, oy, s):
    """Trzy smugi wiatru, dwie zakończone zawijasem."""
    def build(ctx):
        ctx.move_to(ox, oy + 8 * s)
        ctx.line_to(ox + 20 * s, oy + 8 * s)
        ctx.arc_negative(ox + 20 * s, oy + 3.5 * s, 4.5 * s, math.pi / 2, -math.pi * 0.85)
        ctx.move_to(ox, oy + 16 * s)
        ctx.line_to(ox + 29 * s, oy + 16 * s)
        ctx.arc(ox + 29 * s, oy + 21 * s, 5 * s, -math.pi / 2, math.pi * 0.8)
        ctx.move_to(ox, oy + 24 * s)
        ctx.line_to(ox + 14 * s, oy + 24 * s)
        ctx.arc(ox + 14 * s, oy + 28 * s, 4 * s, -math.pi / 2, math.pi * 0.75)
    return build


PALETTES = {
    # na jasne tło (biała karta, białe koło na liście, dzienne niebo)
    "light": dict(cloud="#7B7F93", sun="#FBBC04", sun_edge="#F29900", moon="#3470E6", drop="#0958C8",
                  snow="#5E9BFF", bolt="#F9AB00", haze="#8A8FA3", wind="#5F6680", cold="#3D8BFF", na="#9AA0B5"),
    # na ciemne tło (czarna karta, nocne niebo)
    "dark": dict(cloud="#C9CCDA", sun="#FFD04A", sun_edge="#FFB300", moon="#7FA8FF", drop="#5C9BFF",
                 snow="#E3ECFF", bolt="#FFCB45", haze="#B5B9C9", wind="#C9CCDA", cold="#9CC3FF", na="#8E93A8"),
    # wprost na dziennym niebie ekranu szczegółów: kontury w kolorze tekstu nagłówka (#1C1E44) —
    # szarość palety jasnej ginie na niebie deszczowym, pochmurnym, mglistym i śnieżnym
    "sky": dict(cloud="#1C1E44", sun="#FBBC04", sun_edge="#F29900", moon="#3470E6", drop="#0958C8",
                snow="#2457C5", bolt="#F9AB00", haze="#1C1E44", wind="#1C1E44", cold="#1F5FD6", na="#3C4060"),
}

STROKE = 3.0


def weather_icons(p):
    """Słownik nazwa → warstwy dla palety `p`."""
    def outline(shape):
        return Layer(shape, stroke=p["cloud"], width=STROKE)

    def sun_layers(cx, cy, r, behind=None):
        clip = outside(behind) if behind else None
        return [Layer(sun(cx, cy, r), fill=p["sun"], stroke=p["sun_edge"], width=1, clip=clip)]

    def moon_layers(cx, cy, r, behind=None):
        clip = outside(behind) if behind else None
        return [Layer(moon(cx, cy, r), fill=p["moon"], clip=clip)]

    big = cloud(1.5, 11.0, 1.2)            # sama chmura, wyśrodkowana
    high = cloud(4.4, 4.5, 1.05)           # chmura z opadem pod spodem
    low = cloud(10.6, 19.5, 0.97)          # chmura przed słońcem/księżycem
    low_big = cloud(6.6, 15.5, 1.1)        # duże zachmurzenie
    low_high = cloud(11.2, 11.5, 0.93)     # przelotne: słońce + chmura + opad

    drops1 = [Layer(drop(27, 39.5, 9), fill=p["drop"])]
    drops2 = [Layer(combine(drop(18, 38, 8.5), drop(30, 39.5, 8.5)), fill=p["drop"])]
    drops3 = [Layer(combine(drop(14, 37.5, 8), drop(24, 40, 8), drop(34, 37.5, 8)), fill=p["drop"])]
    flakes2 = [Layer(combine(flake(18, 38, 3.4), flake(31, 39.5, 3.4)), stroke=p["snow"], width=2)]
    flakes3 = [Layer(combine(flake(13.5, 37.5, 3.2), flake(24, 40.5, 3.2), flake(34.5, 37.5, 3.2)),
                     stroke=p["snow"], width=2)]

    icons = {
        "clear_day": sun_layers(24, 24, 14.5),
        "clear_night": moon_layers(23, 24, 15.5),
        "partly_cloudy_day": sun_layers(17.5, 16.5, 10.5, behind=low) + [outline(low)],
        "partly_cloudy_night": moon_layers(17, 16.5, 11.5, behind=low) + [outline(low)],
        "mostly_cloudy_day": sun_layers(14.5, 14, 8.5, behind=low_big) + [outline(low_big)],
        "mostly_cloudy_night": moon_layers(14, 14, 9.5, behind=low_big) + [outline(low_big)],
        "cloudy": [outline(big)],
        "fog": [outline(cloud(4.4, 3.5, 1.05)),
                Layer(lines((9, 34, 39, 34), (13, 40.5, 35, 40.5)), stroke=p["haze"], width=STROKE)],
        "drizzle": [outline(high)] + drops1,
        "rain": [outline(high)] + drops2,
        "heavy_rain": [outline(high)] + drops3,
        "showers_day": sun_layers(15, 10.5, 7.5, behind=low_high) + [outline(low_high)]
                       + [Layer(combine(drop(22, 40.5, 8), drop(33, 40.5, 8)), fill=p["drop"])],
        "showers_night": moon_layers(14.5, 10.5, 8.5, behind=low_high) + [outline(low_high)]
                         + [Layer(combine(drop(22, 40.5, 8), drop(33, 40.5, 8)), fill=p["drop"])],
        "thunderstorm": [outline(high), Layer(bolt(23, 37.5, 1.0), fill=p["bolt"]),
                         Layer(drop(35, 38.5, 7.5), fill=p["drop"])],
        "thunderstorm_day": sun_layers(15, 10.5, 7.5, behind=low_high) + [outline(low_high)]
                            + [Layer(bolt(27, 40, 0.85), fill=p["bolt"])],
        "thunderstorm_night": moon_layers(14.5, 10.5, 8.5, behind=low_high) + [outline(low_high)]
                              + [Layer(bolt(27, 40, 0.85), fill=p["bolt"])],
        "snow": [outline(high)] + flakes2,
        "heavy_snow": [outline(high)] + flakes3,
        "snow_showers_day": sun_layers(15, 10.5, 7.5, behind=low_high) + [outline(low_high)]
                            + [Layer(combine(flake(22, 40.5, 3.1), flake(33, 40.5, 3.1)), stroke=p["snow"], width=2)],
        "snow_showers_night": moon_layers(14.5, 10.5, 8.5, behind=low_high) + [outline(low_high)]
                              + [Layer(combine(flake(22, 40.5, 3.1), flake(33, 40.5, 3.1)), stroke=p["snow"], width=2)],
        "sleet": [outline(high), Layer(drop(18, 38.5, 8.5), fill=p["drop"]),
                  Layer(flake(31, 39.5, 3.4), stroke=p["snow"], width=2)],
        "hail": [outline(high), Layer(combine(dot(14.5, 37.5, 2.3), dot(24, 40.5, 2.3), dot(33.5, 37.5, 2.3)),
                                      fill=p["snow"])],
        "wind": [Layer(wind_lines(6, 6, 1.0), stroke=p["wind"], width=STROKE)],
        "hot": [Layer(sun(24, 24, 9.5), fill=p["sun"], stroke=p["sun_edge"], width=1),
                Layer(rays(24, 24, 14.5, 19.5), stroke=p["sun_edge"], width=3)],
        "cold": [Layer(combine(flake(24, 24, 15), dot(24, 24, 2.2)), stroke=p["cold"], width=3)],
        "unknown": [Layer(dot(24, 24, 13), stroke=p["na"], width=STROKE),
                    Layer(lines((17.5, 24, 30.5, 24)), stroke=p["na"], width=STROKE)],
    }
    return icons


# --------------------------------------------------------------------------- #
# Ikony interfejsu (pole 24 × 24, jeden kolor — barwi aplikacja)
# --------------------------------------------------------------------------- #

def ui_icons():
    ink = "#FF000000"
    w = 2.0

    def stroke(build, width=w):
        return Layer(build, stroke=ink, width=width)

    def arc_path(cx, cy, r, a1, a2, negative=False):
        def build(ctx):
            ctx.new_sub_path()
            (ctx.arc_negative if negative else ctx.arc)(cx, cy, r, a1, a2)
        return build

    def rounded_rect(x, y, width, height, r):
        def build(ctx):
            ctx.new_sub_path()
            ctx.arc(x + width - r, y + r, r, -math.pi / 2, 0)
            ctx.arc(x + width - r, y + height - r, r, 0, math.pi / 2)
            ctx.arc(x + r, y + height - r, r, math.pi / 2, math.pi)
            ctx.arc(x + r, y + r, r, math.pi, 1.5 * math.pi)
            ctx.close_path()
        return build

    def eye(ctx):
        ctx.move_to(2.5, 12)
        ctx.curve_to(6, 6.2, 18, 6.2, 21.5, 12)
        ctx.curve_to(18, 17.8, 6, 17.8, 2.5, 12)
        ctx.close_path()

    def pin(ctx):
        ctx.new_sub_path()
        ctx.arc(12, 9.5, 6.5, math.pi * 0.83, math.pi * 0.17)
        ctx.line_to(12, 21.5)
        ctx.close_path()

    def gear(ctx):
        teeth, outer, inner = 8, 9.6, 7.2
        for i in range(teeth * 4):
            t = TAU * i / (teeth * 4) - TAU / (teeth * 8)
            r = outer if i % 4 in (0, 1) else inner
            (ctx.move_to if i == 0 else ctx.line_to)(12 + r * math.cos(t), 12 + r * math.sin(t))
        ctx.close_path()

    def waves(ctx):
        for y in (7.5, 12, 16.5):
            ctx.move_to(3, y)
            ctx.curve_to(6, y - 3.2, 9, y + 3.2, 12, y)
            ctx.curve_to(15, y - 3.2, 18, y + 3.2, 21, y)

    def warning(ctx):
        ctx.move_to(12, 3.5)
        ctx.line_to(21.5, 20)
        ctx.line_to(2.5, 20)
        ctx.close_path()

    def sparkle(cx, cy, r):
        """Czteroramienna iskra — jak na makiecie kafelka trendów."""
        def build(ctx):
            k = r * 0.28
            ctx.move_to(cx, cy - r)
            for x, y in ((cx + k, cy - k), (cx + r, cy), (cx + k, cy + k), (cx, cy + r),
                         (cx - k, cy + k), (cx - r, cy), (cx - k, cy - k)):
                ctx.line_to(x, y)
            ctx.close_path()
        return build

    def play_triangle(ctx):
        ctx.move_to(8, 5.5)
        ctx.line_to(19, 12)
        ctx.line_to(8, 18.5)
        ctx.close_path()

    def ui_cloud(ctx):
        ctx.move_to(6.5, 18.5)
        ctx.line_to(17.5, 18.5)
        ctx.curve_to(20, 18.5, 21.5, 16.8, 21.5, 14.7)
        ctx.curve_to(21.5, 12.7, 20.1, 11.1, 18.1, 10.8)
        ctx.curve_to(17.6, 7.6, 15, 5.5, 11.9, 5.5)
        ctx.curve_to(9.2, 5.5, 6.9, 7.3, 6.2, 9.8)
        ctx.curve_to(4.1, 10.2, 2.5, 12, 2.5, 14.2)
        ctx.curve_to(2.5, 16.6, 4.3, 18.5, 6.5, 18.5)
        ctx.close_path()

    def thermometer(ctx):
        ctx.new_sub_path()
        ctx.arc(12, 5.5, 2.3, math.pi, TAU)
        ctx.line_to(14.3, 13.5)
        ctx.arc(12, 17, 4.2, -math.pi * 0.32, math.pi * 1.32)
        ctx.line_to(9.7, 5.5)
        ctx.close_path()

    half_sun = arc_path(12, 17, 5, math.pi, TAU)
    return {
        "alert": [stroke(warning), stroke(lines((12, 9.5, 12, 14))), Layer(dot(12, 17, 1.25), fill=ink)],
        "trends": [stroke(lines((3, 19.5, 8.5, 14), (8.5, 14, 12.5, 17), (12.5, 17, 18.5, 10.5))),
                   Layer(sparkle(18.5, 5, 3.6), fill=ink)],
        "chevron_left": [stroke(lines((15, 5, 8, 12), (8, 12, 15, 19)))],
        "chevron_right": [stroke(lines((9, 5, 16, 12), (16, 12, 9, 19)))],
        "chevron_up": [stroke(lines((5, 15, 12, 8), (12, 8, 19, 15)))],
        "chevron_down": [stroke(lines((5, 9, 12, 16), (12, 16, 19, 9)))],
        "play": [Layer(play_triangle, fill=ink)],
        "pause": [Layer(rounded_rect(6.5, 5.5, 4, 13, 1.2), fill=ink),
                  Layer(rounded_rect(13.5, 5.5, 4, 13, 1.2), fill=ink)],
        "cloud": [stroke(ui_cloud)],
        "thermometer": [stroke(thermometer), Layer(dot(12, 17, 1.8), fill=ink), stroke(lines((12, 10, 12, 15.5)))],
        "snow": [stroke(flake(12, 12, 8.2)), stroke(lines(
            (9.8, 5.8, 12, 7.6), (14.2, 5.8, 12, 7.6),
            (9.8, 18.2, 12, 16.4), (14.2, 18.2, 12, 16.4),
        ))],
        "road": [stroke(lines(
            (7, 4, 3.5, 20), (17, 4, 20.5, 20),
            (12, 4.5, 12, 7.5), (12, 10.5, 12, 13.5), (12, 16.5, 12, 19.5),
        ))],
        "clock": [stroke(dot(12, 12, 9)), stroke(lines((12, 7, 12, 12), (12, 12, 15.5, 14)))],
        "calendar": [stroke(rounded_rect(4, 5, 16, 15.5, 2.5)), stroke(lines((4, 10, 20, 10), (8, 3, 8, 6.5), (16, 3, 16, 6.5)))],
        "precipitation": [stroke(lines((7.5, 4, 3.5, 12), (13, 4, 6.5, 17), (18.5, 4, 11, 19), (20.5, 11.5, 17, 18.5))),
                          Layer(dot(18.5, 21, 1.3), fill=ink)],
        "wind": [stroke(wind_lines(3, 3.2, 0.53))],
        "sunrise": [stroke(half_sun), stroke(lines((2.5, 17, 21.5, 17), (12, 9.5, 12, 3.5), (9, 6.3, 12, 3.3), (15, 6.3, 12, 3.3),
                                                   (5, 10, 6.6, 11.6), (19, 10, 17.4, 11.6), (6, 20.5, 18, 20.5)))],
        "sunset": [stroke(half_sun), stroke(lines((2.5, 17, 21.5, 17), (12, 3.5, 12, 9.5), (9, 6.7, 12, 9.7), (15, 6.7, 12, 9.7),
                                                  (5, 10, 6.6, 11.6), (19, 10, 17.4, 11.6), (6, 20.5, 18, 20.5)))],
        "uv": [stroke(dot(12, 12, 4.2)), stroke(rays(12, 12, 7.4, 10))],
        "air": [stroke(waves)],
        "visibility": [stroke(eye), Layer(dot(12, 12, 2.9), fill=ink)],
        "humidity": [Layer(drop(12, 12.2, 17.5), fill=ink)],
        "pressure": [stroke(lines((4, 12, 20, 12), (12, 2.5, 12, 8), (9.2, 5.6, 12, 8.4), (14.8, 5.6, 12, 8.4),
                                  (12, 21.5, 12, 16), (9.2, 18.4, 12, 15.6), (14.8, 18.4, 12, 15.6)))],
        "pin": [stroke(pin), stroke(dot(12, 9.5, 2.4))],
        "my_location": [stroke(dot(12, 12, 6.2)), Layer(dot(12, 12, 2.4), fill=ink),
                        stroke(lines((12, 2, 12, 5), (12, 19, 12, 22), (2, 12, 5, 12), (19, 12, 22, 12)))],
        "search": [stroke(dot(10.5, 10.5, 6.3)), stroke(lines((15.2, 15.2, 20.5, 20.5)))],
        "back": [stroke(lines((20, 12, 4.5, 12), (11, 5.5, 4.5, 12), (11, 18.5, 4.5, 12)))],
        "close": [stroke(lines((6, 6, 18, 18), (18, 6, 6, 18)))],
        "add": [stroke(lines((12, 5, 12, 19), (5, 12, 19, 12)))],
        "remove": [stroke(lines((5, 12, 19, 12)))],
        "check": [stroke(lines((5, 12.5, 10, 17.5), (10, 17.5, 19, 7)))],
        "delete": [stroke(lines((4, 7, 20, 7), (9.5, 7, 9.5, 4.5), (9.5, 4.5, 14.5, 4.5), (14.5, 4.5, 14.5, 7),
                                (6.5, 7, 7.5, 20), (7.5, 20, 16.5, 20), (16.5, 20, 17.5, 7),
                                (10.3, 11, 10.3, 16.5), (13.7, 11, 13.7, 16.5)))],
        "settings": [stroke(gear), stroke(dot(12, 12, 3.1))],
        "refresh": [stroke(arc_path(12, 12, 7.5, -math.pi * 0.25, math.pi * 1.5)), stroke(lines((17.3, 2.6, 17.3, 6.9), (17.3, 6.9, 21.5, 6.9)))],
    }


# --------------------------------------------------------------------------- #
# Tła nieba
# --------------------------------------------------------------------------- #

SKY_W, SKY_H = 540, 1200

# gradient: (góra, środek, dół); chmury: lista (liczba, zakres y, zakres rozmiaru, kolor RGBA 0..255, rozmycie)
SCENES = {
    "clear_day": dict(gradient=("#3D97EE", "#7FC0F6", "#C4E2F8"),
                      clouds=[(3, (0.74, 1.0), (140, 240), (255, 255, 255, 120), 40)]),
    "clear_night": dict(gradient=("#040828", "#0E1848", "#263366"), stars=140,
                        clouds=[(2, (0.82, 1.0), (160, 240), (120, 140, 200, 50), 46)]),
    "partly_day": dict(gradient=("#62B2FB", "#9AC8EE", "#C7D2DA"),
                       clouds=[(4, (0.20, 0.52), (120, 210), (255, 255, 255, 140), 30),
                               (6, (0.58, 1.0), (160, 270), (255, 255, 255, 190), 36)]),
    "partly_night": dict(gradient=("#080D33", "#17224E", "#39456E"), stars=70,
                         clouds=[(4, (0.24, 0.56), (120, 210), (120, 136, 184, 90), 32),
                                 (6, (0.60, 1.0), (160, 270), (136, 150, 192, 110), 38)]),
    "cloudy_day": dict(gradient=("#8799AE", "#A9B7C6", "#CBD3DB"),
                       clouds=[(7, (0.04, 0.46), (170, 280), (214, 221, 229, 150), 44),
                               (8, (0.46, 1.0), (180, 300), (238, 241, 245, 170), 48)]),
    "cloudy_night": dict(gradient=("#292933", "#434C55", "#77829E"),
                         clouds=[(7, (0.04, 0.46), (170, 280), (70, 78, 90, 150), 44),
                                 (8, (0.46, 1.0), (180, 300), (140, 150, 172, 120), 48)]),
    "rain_day": dict(gradient=("#74869A", "#97A6B5", "#BFC8D1"),
                     clouds=[(8, (0.0, 0.42), (170, 280), (104, 118, 134, 150), 42),
                             (7, (0.46, 1.0), (180, 290), (206, 213, 220, 130), 48)]),
    "rain_night": dict(gradient=("#191E2B", "#2B3443", "#4A5568"),
                       clouds=[(8, (0.0, 0.42), (170, 280), (46, 53, 66, 170), 42),
                               (7, (0.46, 1.0), (180, 290), (98, 108, 126, 110), 48)]),
    "snow_day": dict(gradient=("#9DB2CA", "#C2D0DF", "#E6ECF3"),
                     clouds=[(7, (0.0, 0.46), (170, 280), (226, 233, 241, 160), 46),
                             (7, (0.5, 1.0), (180, 290), (255, 255, 255, 190), 50)]),
    "snow_night": dict(gradient=("#1C2540", "#333F5D", "#5E6B8A"),
                       clouds=[(7, (0.0, 0.46), (170, 280), (70, 82, 112, 150), 46),
                               (7, (0.5, 1.0), (180, 290), (134, 146, 176, 120), 50)]),
    "fog_day": dict(gradient=("#AEB8C1", "#C8CFD5", "#DFE3E6"),
                    clouds=[(5, (0.12, 0.50), (280, 400), (226, 230, 234, 170), 66),
                            (6, (0.52, 1.0), (300, 420), (244, 246, 248, 190), 70)]),
    "fog_night": dict(gradient=("#282C36", "#3D424C", "#5B616C"),
                      clouds=[(5, (0.12, 0.50), (280, 400), (74, 80, 92, 150), 66),
                              (6, (0.52, 1.0), (300, 420), (112, 118, 130, 150), 70)]),
    "storm_day": dict(gradient=("#5F6B79", "#8691A0", "#B1BAC4"),
                      clouds=[(9, (0.0, 0.44), (180, 290), (70, 80, 94, 170), 40),
                              (7, (0.46, 1.0), (190, 290), (156, 166, 178, 140), 48)]),
    "storm_night": dict(gradient=("#10131B", "#222835", "#3B4353"),
                        clouds=[(9, (0.0, 0.44), (180, 290), (30, 35, 46, 190), 40),
                                (7, (0.46, 1.0), (190, 290), (76, 84, 100, 120), 48)]),
}


def sky_image(name, spec):
    """Gradient nieba, miękkie chmury i drobne detale (gwiazdy, deszcz, śnieg).

    Każda warstwa powstaje jako maska krycia (obraz „L"), która po rozmyciu nakłada jednolity
    kolor na tło — dzięki temu brzegi chmur są miękkie i bez ciemnych obwódek.
    """
    rnd = random.Random("niebo:" + name)       # stałe ziarno — wynik jest powtarzalny
    top, mid, bottom = (tuple(int(c * 255) for c in rgb(color)[:3]) for color in spec["gradient"])

    image = Image.new("RGB", (SKY_W, SKY_H))
    pixels = image.load()
    for y in range(SKY_H):
        t = y / (SKY_H - 1)
        a, b, k = (top, mid, t * 2) if t < 0.5 else (mid, bottom, (t - 0.5) * 2)
        row = tuple(int(round(a[i] + (b[i] - a[i]) * k)) for i in range(3))
        for x in range(SKY_W):
            pixels[x, y] = row

    def overlay(mask, color, opacity, blur):
        """Nakłada kolor przez rozmytą maskę; `opacity` 0..1 to największe krycie warstwy."""
        nonlocal image
        soft = mask.filter(ImageFilter.GaussianBlur(blur)) if blur else mask
        soft = soft.point(lambda v: int(v * opacity))
        image = Image.composite(Image.new("RGB", (SKY_W, SKY_H), color), image, soft)

    # Gwiazdy rysuje i animuje aplikacja (`TwinklingStars`, tyle samo co `stars`). Losowania
    # zostają, żeby chmury wypadły w tych samych miejscach co na obrazach z gwiazdami.
    for _ in range(spec.get("stars", 0)):
        rnd.uniform(0, SKY_W), rnd.uniform(0, SKY_H * 0.7), rnd.uniform(0.7, 1.8)
        rnd.randint(90, 255)

    for count, (y1, y2), (s1, s2), color, blur in spec.get("clouds", []):
        mask = Image.new("L", (SKY_W, SKY_H), 0)
        draw = ImageDraw.Draw(mask)
        for _ in range(count):
            cx, cy, size = rnd.uniform(-60, SKY_W + 60), rnd.uniform(y1, y2) * SKY_H, rnd.uniform(s1, s2)
            for _ in range(rnd.randint(4, 7)):                      # kłąb = kilka elips obok siebie
                px, py = cx + rnd.uniform(-0.55, 0.55) * size, cy + rnd.uniform(-0.16, 0.16) * size
                rx, ry = rnd.uniform(0.28, 0.5) * size, rnd.uniform(0.14, 0.24) * size
                draw.ellipse((px - rx, py - ry, px + rx, py + ry), fill=255)
        overlay(mask, color[:3], color[3] / 255.0, blur)

    detail = Image.new("L", (SKY_W, SKY_H), 0)
    draw = ImageDraw.Draw(detail)
    for _ in range(spec.get("streaks", 0)):                         # smugi deszczu
        x, y, length = rnd.uniform(0, SKY_W + 80), rnd.uniform(0, SKY_H), rnd.uniform(18, 40)
        draw.line((x, y, x - length * 0.28, y + length), fill=rnd.randint(30, 80), width=2)
    for _ in range(spec.get("flakes", 0)):                          # płatki śniegu
        x, y, r = rnd.uniform(0, SKY_W), rnd.uniform(0, SKY_H), rnd.uniform(1.2, 3.2)
        draw.ellipse((x - r, y - r, x + r, y + r), fill=rnd.randint(110, 230))
    overlay(detail, (255, 255, 255), 1.0, 0.8)
    return image


# --------------------------------------------------------------------------- #
# Zapis i podgląd
# --------------------------------------------------------------------------- #

def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(text)


def shortcut_icons():
    """Ikony skrótów aplikacji (przytrzymanie ikony w launcherze), według wytycznych Androida:
    pole 48 dp, kółko 44 dp w kolorze tła ikony aplikacji, biały znak 24 dp pośrodku."""
    background, ink = "#FF1E5E8C", "#FFFFFFFF"
    ox = oy = 12  # znak 24 dp (ten sam co ikona interfejsu „pin") na środku pola 48 dp

    def pin(ctx):
        ctx.new_sub_path()
        ctx.arc(ox + 12, oy + 9.5, 6.5, math.pi * 0.83, math.pi * 0.17)
        ctx.line_to(ox + 12, oy + 21.5)
        ctx.close_path()

    return {
        "location": [Layer(dot(24, 24, 22), fill=background),
                     Layer(pin, stroke=ink, width=2), Layer(dot(ox + 12, oy + 9.5, 2.4), stroke=ink, width=2)],
    }


def contact_sheet(path, icons, size, scale, background, columns=7, tint=None):
    names = sorted(icons)
    cell = int(size * scale) + 16
    rows = (len(names) + columns - 1) // columns
    surface = cairo.ImageSurface(cairo.FORMAT_ARGB32, cell * columns, cell * rows)
    ctx = cairo.Context(surface)
    ctx.set_source_rgba(*rgb(background))
    ctx.paint()
    for i, name in enumerate(names):
        ctx.save()
        ctx.translate((i % columns) * cell + 8, (i // columns) * cell + 8)
        ctx.scale(scale, scale)
        layers = icons[name]
        if tint:
            layers = [Layer(l.build, fill=tint if l.fill else None, stroke=tint if l.stroke else None,
                            width=l.width, clip=l.clip) for l in layers]
        draw_layers(ctx, layers)
        ctx.restore()
    surface.write_to_png(path)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--res", default=RES, help="katalog res modułu :core:designsystem")
    parser.add_argument("--preview", help="katalog na arkusze podglądu PNG (opcjonalnie)")
    args = parser.parse_args()

    count = 0
    for palette_name, palette in PALETTES.items():
        for name, layers in weather_icons(palette).items():
            write(os.path.join(args.res, "drawable", "ic_wx_%s_%s.xml" % (name, palette_name)), vector_xml(layers, 48))
            count += 1
    ui = ui_icons()
    for name, layers in ui.items():
        write(os.path.join(args.res, "drawable", "ic_ui_%s.xml" % name), vector_xml(layers, 24))
        count += 1
    shortcuts = shortcut_icons()
    for name, layers in shortcuts.items():
        write(os.path.join(args.res, "drawable", "ic_shortcut_%s.xml" % name), vector_xml(layers, 48))
        count += 1
    print("ikony: %d plików XML" % count)

    sky_dir = os.path.join(args.res, "drawable-nodpi")
    os.makedirs(sky_dir, exist_ok=True)
    total = 0
    skies = {}
    for name, spec in SCENES.items():
        image = sky_image(name, spec)
        skies[name] = image
        target = os.path.join(sky_dir, "bg_sky_%s.webp" % name)
        image.save(target, "WEBP", quality=82, method=6)
        total += os.path.getsize(target)
    print("tła nieba: %d plików WebP, razem %d kB" % (len(SCENES), total // 1024))

    if args.preview:
        os.makedirs(args.preview, exist_ok=True)
        contact_sheet(os.path.join(args.preview, "wx_light.png"), weather_icons(PALETTES["light"]), 48, 2.5, "#FFFFFF")
        contact_sheet(os.path.join(args.preview, "wx_dark.png"), weather_icons(PALETTES["dark"]), 48, 2.5, "#0E0E0E")
        for sky in ("rain_day", "cloudy_day", "fog_day", "snow_day"):
            contact_sheet(os.path.join(args.preview, "wx_sky_%s.png" % sky), weather_icons(PALETTES["sky"]), 48, 2.5,
                          SCENES[sky]["gradient"][1])
        contact_sheet(os.path.join(args.preview, "ui.png"), ui, 24, 4.0, "#F8F5FE", columns=6, tint="#1C1E44")
        contact_sheet(os.path.join(args.preview, "shortcuts.png"), shortcuts, 48, 3.0, "#F8F5FE", columns=4)
        names = list(SCENES)
        thumb_w, thumb_h = SKY_W // 3, SKY_H // 3
        sheet = Image.new("RGB", (thumb_w * 7, thumb_h * 2), "white")
        for i, name in enumerate(names):
            sheet.paste(skies[name].resize((thumb_w, thumb_h)), ((i // 2) * thumb_w, (i % 2) * thumb_h))
        sheet.save(os.path.join(args.preview, "skies.png"))
        print("podgląd: %s" % args.preview)


if __name__ == "__main__":
    main()
