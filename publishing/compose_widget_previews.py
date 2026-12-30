#!/usr/bin/env python3
"""Draws the pictures the launcher shows for each widget in its picker.

Run from the repository root:  python3 publishing/compose_widget_previews.py

Each preview is the widget as it really looks: colours edge to edge, a dark veil across the foot,
a caption on the left and the hued mark (lowercase, Outfit Regular) on the right.
"""
import os
import random

from PIL import Image, ImageDraw, ImageFont

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FONT = REPO + '/app/src/main/res/font/outfit_regular.otf'
OUT = REPO + '/app/src/main/res/drawable-nodpi'

WEEK = ['#3E6B52', '#27455A', '#C6BAA6', '#CB712D', '#B94367']
MONTH = ['#DCD6C0', '#8B3547', '#34495E', '#C28647', '#44756A']
# A year of weeks: warm in summer, cool in winter, with a few weeks that had no photos.
SEASONS = [['#3B6B8A', '#5B93B5', '#7B6897', '#85B8D4'], ['#72A67E', '#B8A9C9', '#E8C476', '#4A7C59'],
           ['#CB6D51', '#D4A24E', '#4DB8A4', '#E8B89A'], ['#A85A3C', '#C49540', '#8B6F4E', '#7B6897']]
GAP = '#ECEAE6'


def rgb(hex_code):
    return tuple(int(hex_code[i:i + 2], 16) for i in (1, 3, 5))


def preview(name, size, colors, caption):
    width, height = size
    image = Image.new('RGBA', size, (0, 0, 0, 0))
    bands = Image.new('RGBA', size)
    draw = ImageDraw.Draw(bands)
    for index, color in enumerate(colors):
        left = round(index * width / len(colors))
        right = round((index + 1) * width / len(colors))
        draw.rectangle([left, 0, right, height], fill=rgb(color) + (255,))
    # The veil: 60% black, as in the widget, so white text holds on any colour.
    foot = 84
    veil = Image.new('RGBA', size, (0, 0, 0, 0))
    ImageDraw.Draw(veil).rectangle([0, height - foot, width, height], fill=(0, 0, 0, 153))
    bands = Image.alpha_composite(bands, veil)
    draw = ImageDraw.Draw(bands)
    caption_font = ImageFont.truetype(FONT, 34)
    mark_font = ImageFont.truetype(FONT, 40)
    baseline = height - foot / 2
    draw.text((36, baseline), caption, font=caption_font, fill=(255, 255, 255, 255), anchor='lm')
    draw.text((width - 36, baseline), 'hued', font=mark_font, fill=(255, 255, 255, 255), anchor='rm')
    # Rounded corners, as the launcher draws a widget.
    mask = Image.new('L', size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, width - 1, height - 1], radius=56, fill=255)
    image.paste(bands, (0, 0), mask)
    image.save(f'{OUT}/{name}.png')


def year_stripes():
    rng = random.Random(7)
    stripes = []
    for week in range(46):
        season = SEASONS[min(3, week * 4 // 52)]
        stripes.append(GAP if rng.random() < 0.07 else rng.choice(season))
    return stripes


if __name__ == '__main__':
    preview('widget_preview', (568, 282), WEEK, 'this week in color')
    preview('widget_preview_square', (368, 606), WEEK, 'this week')
    preview('widget_preview_month', (768, 282), MONTH, 'this month in color')
    preview('widget_preview_year', (768, 282), year_stripes(), 'the year so far')
    preview('widget_preview_color', (368, 368), ['#CB6D51'], 'terracotta')
