#!/usr/bin/env python3
"""
يرسم صور معاينة الويدجت (تظهر في قائمة الويدجت على أندرويد 11 وأقدم،
وأندرويد 12+ يعرض المعاينة الحيّة من widget_*_preview.xml).

التشغيل من جذر المستودع:  python3 scripts/render-widget-previews.py
يحتاج Pillow مع دعم raqm لتشكيل الحروف العربية.
"""
from PIL import Image, ImageDraw, ImageFont, features

assert features.check("raqm"), "Pillow needs raqm for Arabic shaping"

RES = "app/src/main/res"
FONT = "app/src/main/assets/fonts/year_of_handicrafts_bold.otf"
D = 3  # كثافة xxhdpi: كل 1dp = 3 بكسل

GOLD = (197, 168, 128)
GOLD_LIGHT = (232, 205, 160)
GOLD_DARK = (156, 125, 84)
TEXT = (248, 250, 252)
MUTED = (148, 163, 184)
CHIP = (31, 38, 48)
DARK = (13, 17, 23)


def font(sp):
    return ImageFont.truetype(FONT, int(sp * D))


def dp(v):
    return int(round(v * D))


def text(draw, xy, s, sp, fill, anchor="mm"):
    draw.text(xy, s, font=font(sp), fill=fill, anchor=anchor, direction="rtl", language="ar")


def card(w, h):
    """خلفية الويدجت: تدرّج داكن وتوهج ذهبي علوي وحدّ ذهبي رفيع."""
    W, H = dp(w), dp(h)
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    grad = Image.new("RGBA", (W, H))
    gd = ImageDraw.Draw(grad)
    for y in range(H):
        t = y / max(H - 1, 1)
        c = tuple(int(a + (b - a) * t) for a, b in zip((26, 32, 42), DARK))
        glow = max(0.0, 1 - y / (H * 0.55)) * 0.12
        c = tuple(int(cc + (g - cc) * glow) for cc, g in zip(c, GOLD))
        gd.line([(0, y), (W, y)], fill=c + (242,))
    mask = Image.new("L", (W, H), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, W - 1, H - 1], radius=dp(26), fill=255)
    img.paste(grad, (0, 0), mask)
    ImageDraw.Draw(img).rounded_rectangle(
        [1, 1, W - 2, H - 2], radius=dp(26), outline=GOLD + (64,), width=max(2, D)
    )
    return img


def paste_logo(img, path, box):
    logo = Image.open(path).convert("RGBA")
    x0, y0, x1, y1 = box
    logo.thumbnail((x1 - x0, y1 - y0), Image.LANCZOS)
    img.alpha_composite(logo, (x1 - logo.width, y0 + (y1 - y0 - logo.height) // 2))


def progress(draw, x0, y, x1, frac, color=GOLD):
    draw.rounded_rectangle([x0, y, x1, y + dp(4)], radius=dp(2), fill=(255, 255, 255, 31))
    # التقدم يبدأ من اليمين (عربي)
    draw.rounded_rectangle([x1 - int((x1 - x0) * frac), y, x1, y + dp(4)], radius=dp(2), fill=color)


def remaining():
    w, h = 300, 140
    img = card(w, h)
    d = ImageDraw.Draw(img, "RGBA")
    pad = dp(14)
    W = dp(w)
    # الرأس
    paste_logo(img, f"{RES}/drawable-nodpi/widget_logo_remaining.png", (W - pad - dp(78), dp(10), W - pad, dp(38)))
    text(d, (pad, dp(16)), "المتبقي على", 9, GOLD, anchor="lm")
    text(d, (pad, dp(31)), "شهر رمضان", 14, TEXT, anchor="lm")
    # الخانات
    top, bottom = dp(50), dp(92)
    gap = dp(6)
    cw = (W - 2 * pad - 2 * gap) / 3
    items = [("56", "يوم", True), ("9", "ساعة", False), ("41", "دقيقة", False)]
    for i, (v, label, gold) in enumerate(items):
        x1 = W - pad - i * (cw + gap)
        x0 = x1 - cw
        if gold:
            d.rounded_rectangle([x0, top, x1, bottom], radius=dp(16), fill=GOLD + (40,), outline=GOLD + (153,), width=D)
        else:
            d.rounded_rectangle([x0, top, x1, bottom], radius=dp(16), fill=CHIP + (179,), outline=(255, 255, 255, 31), width=D)
        cx, cy = (x0 + x1) / 2, (top + bottom) / 2
        # الرقم يمينًا والاسم يساره في سطر واحد
        nw = d.textlength(v, font=font(20))
        lw = d.textlength(label, font=font(10), direction="rtl", language="ar")
        start = cx + (nw + dp(5) + lw) / 2
        text(d, (start, cy), v, 20, GOLD_LIGHT if gold else TEXT, anchor="rm")
        text(d, (start - nw - dp(5), cy), label, 10, GOLD if gold else MUTED, anchor="rm")
    progress(d, pad, dp(108), W - pad, 0.62)
    text(d, (W / 2, dp(124)), "1 رمضان 1448 هـ  |  8 فبراير 2027 م", 9, MUTED)
    img.save(f"{RES}/drawable-nodpi/widget_preview_remaining.png")
    return img


def dhikr():
    w, h = 300, 210
    img = card(w, h)
    d = ImageDraw.Draw(img, "RGBA")
    pad = dp(12)
    W, H = dp(w), dp(h)
    # الرأس: الشعار ثم الفئة ثم الرقم وزر التصفير
    paste_logo(img, f"{RES}/drawable-nodpi/widget_logo_dhikr.png", (W - pad - dp(44), dp(10), W - pad, dp(40)))
    f = font(11)
    tw = d.textlength("أذكار الصباح", font=f, direction="rtl", language="ar")
    px1 = W - pad - dp(44) - dp(8)
    px0 = px1 - tw - dp(20)
    d.rounded_rectangle([px0, dp(11), px1, dp(39)], radius=dp(14), fill=GOLD + (31,), outline=GOLD + (102,), width=D)
    text(d, ((px0 + px1) / 2, dp(25)), "أذكار الصباح", 11, GOLD_LIGHT)
    d.rounded_rectangle([pad, dp(11), pad + dp(28), dp(39)], radius=dp(14), fill=CHIP + (179,), outline=(255, 255, 255, 31), width=D)
    # أيقونة التصفير (سهم دائري مبسّط)
    cx, cy, r = pad + dp(14), dp(25), dp(7)
    d.arc([cx - r, cy - r, cx + r, cy + r], start=40, end=330, fill=GOLD, width=dp(2))
    d.polygon([(cx + r - dp(3), cy - r - dp(1)), (cx + r + dp(3), cy - r + dp(4)), (cx + r - dp(3), cy - r + dp(5))], fill=GOLD)
    text(d, (pad + dp(36), dp(25)), "3 من 24", 10, MUTED, anchor="lm")
    # نص الذكر
    body = font(13)
    lines = [
        "أَصْبَحْنا وَأَصْبَحَ المُلْكُ لله وَالحَمدُ لله،",
        "لا إلهَ إلاّ اللّهُ وَحدَهُ لا شَريكَ لهُ،",
        "لهُ المُلكُ ولهُ الحَمْد،",
        "وهُوَ على كلّ شَيءٍ قدير",
    ]
    y = dp(62)
    for ln in lines:
        d.text((W / 2, y), ln, font=body, fill=TEXT, anchor="mm", direction="rtl", language="ar")
        y += dp(20)
    progress(d, pad, H - dp(10) - dp(56) - dp(12), W - pad, 1 / 3)
    # الأزرار والعدّاد
    by0 = H - dp(10) - dp(56)
    cy = by0 + dp(28)
    cr = dp(28)
    bw = (W - 2 * pad - 2 * cr - 2 * dp(12)) / 2
    for x0, label in ((W - pad - bw, "السابق"), (pad, "التالي")):
        d.rounded_rectangle([x0, cy - dp(19), x0 + bw, cy + dp(19)], radius=dp(14), fill=CHIP + (179,), outline=(255, 255, 255, 31), width=D)
        text(d, (x0 + bw / 2, cy), label, 12, TEXT)
    # دائرة العدّاد بتدرج ذهبي
    circle = Image.new("RGBA", (2 * cr, 2 * cr))
    cd = ImageDraw.Draw(circle)
    for k in range(cr, 0, -1):
        t = 1 - k / cr
        c = tuple(int(a + (b - a) * t) for a, b in zip((168, 138, 94), GOLD_LIGHT))
        cd.ellipse([cr - k, cr - k, cr + k, cr + k], fill=c + (255,))
    cd.ellipse([1, 1, 2 * cr - 2, 2 * cr - 2], outline=(255, 255, 255, 90), width=dp(2))
    img.alpha_composite(circle, (int(W / 2 - cr), int(cy - cr)))
    text(d, (W / 2, cy - dp(5)), "1", 18, DARK)
    text(d, (W / 2, cy + dp(13)), "من 3", 8, DARK + (180,))
    img.save(f"{RES}/drawable-nodpi/widget_preview_dhikr.png")
    return img


if __name__ == "__main__":
    remaining()
    dhikr()
    print("done")
