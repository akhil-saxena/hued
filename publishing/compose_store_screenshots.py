"""Builds the store screenshots and the feature graphic.

Each capture in `screenshots/raw/` is set in a dark rounded frame on a soft tint, with a headline
above it and a line of explanation below. Run from anywhere:

    python3 publishing/compose_store_screenshots.py
"""
import os
from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)
RAW = HERE + '/screenshots/raw'
OUT = HERE + '/screenshots'
FONTS = REPO + '/app/src/main/res/font'
INK, MUTED, FRAME = '#2A2826', '#6E6B68', '#2A2826'
CANVAS = '#F8F7F5'
PALETTE = ['#CB6D51', '#3B6B8A', '#4A7C59', '#7B6897', '#C49540']
# Soft tints of the palette, one behind each screenshot.
CLAY, SKY, MOSS, DUSK, SAND = '#F3E3DB', '#DEE8EF', '#E0EADF', '#E8E3EE', '#F3EAD6'


def font(size, weight='regular'):
    return ImageFont.truetype(f'{FONTS}/outfit_{weight}.otf', size)


def clean_status_bar(im, height):
    """Paints over the status bar with the colour just beneath it."""
    im = im.copy()
    colour = im.getpixel((6, height + 4))
    ImageDraw.Draw(im).rectangle((0, 0, im.width, height), fill=colour)
    return im


def rounded(im, radius):
    mask = Image.new('L', im.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, im.width - 1, im.height - 1), radius, fill=255)
    out = Image.new('RGBA', im.size)
    out.paste(im, (0, 0), mask)
    return out


def centred(draw, text, y, fnt, fill, width):
    w = draw.textlength(text, font=fnt)
    draw.text(((width - w) / 2, y), text, font=fnt, fill=fill)


def compose(src, name, title, subtitle, bg, size, status, shot_h, title_y, title_size, sub_size, border, radius):
    W, H = size
    canvas = Image.new('RGB', size, bg)
    d = ImageDraw.Draw(canvas)
    centred(d, title, title_y, font(title_size, 'light'), INK, W)
    shot = clean_status_bar(Image.open(f'{RAW}/{src}.png').convert('RGB'), status)
    shot_w = round(shot.width * shot_h / shot.height)
    shot = rounded(shot.resize((shot_w, shot_h), Image.LANCZOS), radius)
    x = (W - shot_w) // 2
    y = title_y + round(title_size * 1.95)
    # A soft shadow, then the frame, then the screen.
    shadow = Image.new('RGBA', size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle(
        (x - border, y - border + 14, x + shot_w + border, y + shot_h + border + 14),
        radius + border, fill=(42, 40, 38, 40))
    canvas.paste(Image.alpha_composite(canvas.convert('RGBA'), shadow.filter(ImageFilter.GaussianBlur(22))).convert('RGB'))
    d = ImageDraw.Draw(canvas)
    d.rounded_rectangle((x - border, y - border, x + shot_w + border, y + shot_h + border), radius + border, fill=FRAME)
    canvas.paste(shot, (x, y), shot)
    centred(d, subtitle, y + shot_h + border + round(sub_size * 1.2), font(sub_size), MUTED, W)
    os.makedirs(os.path.dirname(f'{OUT}/{name}'), exist_ok=True)
    canvas.save(f'{OUT}/{name}', optimize=True)


# Play allows phone images up to 2:1, so the canvas is 1080x2160 with a 20:9 screen framed inside.
PHONE = dict(size=(1080, 2160), status=66, shot_h=1680, title_y=92, title_size=70, sub_size=36, border=14, radius=52)
phone = [
    ('phone_week',    '1-week.png',    'your week, in color',          'Pulled from the photos you took',               CLAY),
    ('phone_year',    '2-year.png',    'by week, month or year',       'Step back as far as you like',                  MOSS),
    ('phone_stripes', '3-stripes.png', 'a stripe for every week',      'Your year in color, page by page',              SAND),
    ('phone_months',  '4-months.png',  'watch the year change',        'Every month, side by side',                     SKY),
    ('phone_share',   '5-share.png',   'share it your way',            'As a story, a square or a wallpaper',           DUSK),
    ('phone_browse',  '6-browse.png',  'find a week by its color',     'Tap a color to see when it showed up',          SAND),
    ('phone_widgets', '7-widgets.png', 'on your home screen too',      'Widgets for your week, month and year',         CLAY),
    ('phone_dark',    '8-dark.png',    'lovely after dark',            'Light and dark, both looked after',             DUSK),
]

# Tablets are shown on their side, where the palette stands beside its history. The same set serves
# the 7-inch and 10-inch slots.
TABLET = dict(size=(2560, 1600), status=50, shot_h=1200, title_y=76, title_size=88, sub_size=44, border=18, radius=36)
wide = [
    ('week',    '1-week.png',    'your week, beside the ones before', 'Room for all of it on a big screen',  CLAY),
    ('year',    '2-year.png',    'by week, month or year',            'Step back as far as you like',        MOSS),
    ('stripes', '3-stripes.png', 'a stripe for every week',           'Your year in color, page by page',    SAND),
    ('months',  '4-months.png',  'watch the year change',             'Every month, side by side',           SKY),
    ('share',   '5-share.png',   'share it your way',                 'As a story, a square or a wallpaper', DUSK),
]
tablet = [('tab_' + src, *rest) for src, *rest in wide]

CHROMEBOOK = dict(size=(1920, 1080), status=40, shot_h=800, title_y=50, title_size=62, sub_size=32, border=12, radius=20)
chromebook = [('desk_' + src, *rest) for src, *rest in wide]

# Foldables: Play asks for the unfolded screen at 1:1 and at 4:3, and the folded cover screen in
# portrait at 10:16. Each image is exactly that shape.
SQUARE = dict(size=(2000, 2000), status=66, shot_h=1500, title_y=106, title_size=92, sub_size=46, border=18, radius=40)
square = [
    ('sq_week',    'unfolded-1x1-1-week.png',    'unfold for the bigger picture', 'Your week, edge to edge',           CLAY),
    ('sq_stripes', 'unfolded-1x1-2-stripes.png', 'a stripe for every week',       'Your year in color, page by page',  SAND),
    ('sq_months',  'unfolded-1x1-3-months.png',  'watch the year change',         'Every month, side by side',         SKY),
]
FOUR_THREE = dict(size=(2400, 1800), status=66, shot_h=1350, title_y=96, title_size=92, sub_size=46, border=18, radius=40)
four_three = [
    ('f43_week',    'unfolded-4x3-1-week.png',    'your week, beside the ones before', 'Unfold it and both fit',           CLAY),
    ('f43_year',    'unfolded-4x3-2-year.png',    'by week, month or year',            'Step back as far as you like',     MOSS),
    ('f43_stripes', 'unfolded-4x3-3-stripes.png', 'a stripe for every week',           'Your year in color, page by page', SAND),
]
FOLDED = dict(size=(1200, 1920), status=66, shot_h=1480, title_y=90, title_size=66, sub_size=36, border=14, radius=50)
folded = [
    ('cover_week',   'folded-10x16-1-week.png',   'your week on the cover screen', 'Everything fits when the phone is folded', CLAY),
    ('cover_year',   'folded-10x16-2-year.png',   'by week, month or year',        'Step back as far as you like',             MOSS),
    ('cover_months', 'folded-10x16-3-months.png', 'watch the year change',         'Every month, side by side',                SKY),
]


def feature_graphic():
    """1024x500: the wordmark and tagline beside a tall palette strip, like the app's home screen."""
    scale = 2
    W, H = 1024 * scale, 500 * scale
    im = Image.new('RGB', (W, H), CANVAS)
    d = ImageDraw.Draw(im)
    d.text((96 * scale, 150 * scale), 'hued', font=font(132 * scale), fill=INK)
    d.text((100 * scale, 318 * scale), 'your life in color', font=font(34 * scale, 'light'), fill=MUTED)

    names = ['Terracotta', 'Harbour Blue', 'Fern', 'Dusk Violet', 'Amber']
    x0, y0, x1, y1 = 520 * scale, 70 * scale, 944 * scale, 430 * scale
    strip = Image.new('RGB', (x1 - x0, y1 - y0))
    sd = ImageDraw.Draw(strip)
    band = (x1 - x0) / len(PALETTE)
    label = font(15 * scale)
    for i, colour in enumerate(PALETTE):
        sd.rectangle((round(i * band), 0, round((i + 1) * band), y1 - y0), fill=colour)
        # The colour's name, written up the band as in the app.
        text = Image.new('RGBA', (round(sd.textlength(names[i], font=label)) + 4, 22 * scale), (0, 0, 0, 0))
        ImageDraw.Draw(text).text((0, 0), names[i], font=label, fill=(255, 255, 255, 220))
        text = text.rotate(90, expand=True)
        strip.paste(text, (round(i * band + band / 2 - text.width / 2), (y1 - y0) - text.height - 14 * scale), text)
    strip = rounded(strip, 10 * scale)
    im.paste(strip, (x0, y0), strip)
    im.resize((1024, 500), Image.LANCZOS).save(HERE + '/feature-graphic.png', optimize=True)


if __name__ == '__main__':
    groups = (
        ('phone/', PHONE, phone), ('tablet/', TABLET, tablet), ('chromebook/', CHROMEBOOK, chromebook),
        ('foldable/', SQUARE, square), ('foldable/', FOUR_THREE, four_three), ('foldable/', FOLDED, folded),
    )
    count = 0
    for folder, cfg, shots in groups:
        for src, name, title, subtitle, bg in shots:
            compose(src, folder + name, title, subtitle, bg, **cfg)
            count += 1
    feature_graphic()
    print('composed', count, 'screenshots and the feature graphic')
