# hued — design

How hued looks, moves and speaks, and why. New screens follow this; when a screen and this page
disagree, one of them is wrong and gets fixed.

## What it is for

hued shows you the colours of your own life: a palette for each week, month and year,
drawn from the photos you take. It is something to glance at and feel, not something to operate.

## The feeling

- **The palette is the interface.** Colour comes only from your photos. Everything the app adds —
  text, lines, controls — is ink on paper, so nothing competes with the palette.
- **Quiet.** One idea per screen, one primary action per screen. No badges, no counters that nag,
  no celebration. When something is worth saying it is said in one line.
- **Honest.** The app says what it is doing ("reading your new photos 3 of 10"), what it could
  not do, and where a thing went. It never fails silently and never claims more than it knows
  ("most recent" rather than "this week" when the newest palette is older).
- **Readable by everyone.** Quiet never means faint or small. See the rules below; they are not
  negotiable for the sake of looks.
- **Private, and visibly so.** Access is granted in Android's own screens, and what is granted
  there is exactly what is read. Nothing leaves the phone unless the user shares it.
- **No gradients.** Colour meets colour at a hard edge, on screen and on the wallpaper.

## Type

One family, Outfit, in two working weights. Tokens live in `ui/theme/Type.kt`.

| Role | Token | Size / weight | Used for |
|---|---|---|---|
| Display | `displaySmall` | 30sp Light | period titles ("10–16 August"), big statements |
| Display | `headlineMedium` | 24sp Light | colour names on colour |
| Title | `titleLarge` | 20sp Regular | screen titles |
| Title | `titleMedium` | 17sp Regular | card and dialog titles |
| Body | `bodyLarge` | 16sp Regular | running copy, empty states |
| Body | `bodyMedium` | 15sp Regular | row titles, button labels, values |
| Body | `bodySmall` | 14sp Regular | poetic lines, list labels |
| Label | `labelMedium` | 13sp Regular, tracked | section labels, tabs |
| Label | `labelSmall` | 13sp Regular | hints, counts, colour names |

Rules:

- **Nothing a person reads is smaller than 13sp.**
- **Light is a display weight**: 24sp and up, primary ink only. Anything smaller is Regular.
- Sizes are always `sp`. A container that holds text has a minimum height, never a fixed one, so
  text can grow with the system font size.
- Italic is reserved for the poetic line under a palette.

## The wordmark

The mark is the word **hued**, lowercase, in Outfit Regular with the typeface's own spacing — no
tracking, never capitals, never bold or light. That is what the app icon carries.

- It is drawn from one place, `ui/theme/Wordmark.kt`: `Wordmark()` in layouts, `WordmarkSpec` on
  a canvas (share cards, the year poster) and as a picture for widgets.
- In primary ink on the canvas; in `inkOn` white over a veil on a widget.
- Screen titles are the same weight and spacing, so a title and the mark sit together.

## Colour

Tokens live in `ui/theme/Color.kt`; a unit test (`ThemeContrastTest`) holds them to the rules.

| Role | Light | Dark | Contrast on canvas |
|---|---|---|---|
| Canvas | `#F8F7F5` | `#141312` | — leans a few steps warm or cool with the palette on screen |
| Primary ink | `#2A2826` | `#EDEBE8` | 13.7 : 1 / 15.6 : 1 |
| Muted ink | `#4A4846` (warm `#4B4034`, cool `#34454F`) | `#B8B4AE` | 8.5 : 1 / 9.0 : 1 |
| Faint ink | `#5F5C59` | `#A5A19B` | 6.2 : 1 / 7.2 : 1 |

Rules:

- **Three tiers of ink, told apart by colour, never by opacity.** Do not put `alpha` on text.
  (A disabled control is the one exception.) On the dark scrim behind a share card, use the
  dark theme's inks.
- Every tier keeps **at least 6 : 1 on every tint of the canvas** (WCAG AA asks 4.5 : 1).
- **Text on a palette colour uses `inkOn(colour)`** — black or white, whichever measures higher —
  at full opacity. That holds 4.5 : 1 on any colour.
- Text over photos or an arbitrary strip (the widget) sits on a veil dark enough to hold
  4.5 : 1 even over white.
- **Raised surfaces** — dialogs, menus, sheets — are the canvas colour in the light theme, where
  dimming what is behind sets them apart, and one step lighter (`#1F1D1B`) with a hairline edge
  in the dark theme, where dimming does almost nothing. The dark inks hold 6.5 : 1 or better on it.
- A control's outline is ink at 55% (`OUTLINE_ALPHA`): at least 3 : 1 on the canvas in both themes.
- Every Material colour role is set in `HuedTheme`; none is left to Material's purple defaults.
- There is no accent colour. A primary action is a filled pill in primary ink.
- Lines and outlines are ink at low opacity (hairlines 0.5–0.75dp); opacity is fine for
  decoration, never for anything that has to be read.

## Space and shape

Tokens live in `ui/theme/Spacing.kt`.

- Screen margin **24dp**. Content is held to a readable column on tablets and unfolded phones.
- Between groups **28dp**; between a section label and its content **10dp**.
- Rows are at least **48dp** tall with 12dp above and below their content.
- **Anything that can be tapped is at least 48dp in both directions**, whatever it looks like: a
  pill is drawn 36dp tall inside a 48dp target. If that many targets do not fit in a row, the row
  wraps or scrolls; the targets do not shrink.
- Every screen has to work at 200% font size: text wraps or the row scrolls, nothing is clipped,
  and no container that holds text has a fixed height.
- Gaps open up with the text (`Gap`, `withText`): a little over half as much as the text grows, so
  what belongs together still looks it.
- The one exception is the pill, whose words stop at 140% so that every tab stays in sight.
- For a screen reader: section labels and titles are headings; a control says what it is (button,
  tab, switch) and its state; a picture that means something has a short lowercase description,
  and one that does not has none.
- Corners: **4dp** small strips and thumbnails, **6dp** hero strips, colour blocks and cards,
  **16dp** sheets, dialogs and whole-image previews, **full pill** for every control.
- No shadows and no filled cards. Things are separated by space, then by a hairline.

## Components

- **Palette strip** (`PaletteStrip`): the hero. Each band carries its colour's name, written up
  the band in `inkOn`, when every band has room for its own (`BandLabels`). When one does not —
  many colours, a thin weighted band, a large font — all the names move to a legend under the
  strip: a small swatch and the name, in muted ink.
- **The pill** (`PeriodPill`): week, month, year, and — only once one exists — collections, after
  year. It floats at the foot of home, on the canvas colour with a hairline edge; the chosen tab
  is filled with ink. It slips away while the list is read downwards and is back at the first
  move up, at either end of the list, and always with a screen reader. Tapping the chosen tab
  goes back to the top. It scrolls sideways before it cuts a word off. What is used now and then
  (browse, insights, settings) stays in the header, so there is one thing at the foot, not two.
- **Opening**: the system splash on the canvas colour, then the page with the mark already where
  home has it. No second splash, no tagline, no version.
- **A period's actions** (`PeriodActions`): share, as a pill, and three dots (`MoreMenu`) that hold
  the rest. One action in sight per thing shown; what is wanted now and then waits behind the dots.
  They sit at the right of the palette's line (`LineWithActions`), and under it from 1.5× text.
- **Earlier rows** are dates and colours only. The line, the count and the actions are there once a
  row is opened.
- **Pill button** (`PillButton`): outline by default; one filled pill per screen for the primary
  action. Lowercase label.
- **Screen header** (`ScreenHeader`): title on the left, one pill on the right ("done").
- **Section label** (`SectionLabel` / `SectionHeading`): lowercase, tracked, faint.
- **Rows** (`ui/components/SettingRows.kt`) — every row that sets something is one of these:
  - `SettingRow`: name (and, rarely, a hint of a few words) on the left, a control on the right
    (`HuedSwitch`, `HuedStepper`).
  - `ValueRow`: the current value on the right with a chevron; opens a screen.
  - `ChoiceRow`: the current value on the right; opens a short menu in place. A choice between
    a few options never takes a screen, a dialog, or a block of buttons.
  - `CheckRow`: in or out. Out is struck through, not faded.
- **Progress** (`ProcessingStatus`): one line and a 2dp bar. The first read is the exception: it
  takes the screen, as a palette strip that fills in.
- **Settings** is a short list of subjects, each row showing where it stands, with a small screen
  behind each. The list never scrolls; a subject with more than one control gets its own screen,
  headed by its name and "back".
- **Pickers** are Android's own wherever one exists — folders, photos, dates — so access
  and choices are made in screens people already trust. The app's own picker is the colour
  picker: a sheet of flat swatches, a row per tone and a column per hue. No sliders, no wheels,
  no blends.
- **Text entry** (`HuedTextField`, `TextEntryDialog`): one line in an outlined pill, with a faint
  placeholder that doubles as the example.
- **Chips** on the share overlay: small pills, filled when on, outlined when off.
- **Wallpaper styles**: stripes, bands, blocks, tiles, frames. All flat colour with hard edges —
  never a gradient, a blur or a texture. The layout is `WallpaperLayout`; the preview in settings
  and the wallpaper itself are drawn from it, so the preview is the wallpaper.
- **Widgets** are the colours edge to edge with a dark veil for the caption and the mark; either
  can be switched off per widget. When both do not fit the mark gives way, and a long caption
  takes two lines before it is ever cut short.
- **Dialogs**: only to confirm something slow or irreversible. Title, one sentence, a filled pill
  to go ahead and an outline pill to back out.

## Motion

Motion explains a change; it never decorates.

- **Quick, 140–220ms**: toggles, things leaving.
- **Standard, 260–320ms**: screens arriving (a short slide and fade), rows opening.
- **Slow, 400–600ms**: the canvas changing tint, progress filling in.
- Going deeper slides in from the right; coming back reverses it.
- **Side by side**: week, month, year and collections move with the finger, and the filled part of
  the pill moves with them. A tap takes the same path, in 320ms. Nothing is loaded on arrival.

## Wide windows

Tablets, unfolded phones and desktop windows, by the room there is and not by the device (`PageShape`):

- **Wider than tall, from 720dp**: the palette on the left as tall as the window allows, everything
  else on the right. The pill sits under the palette, clear of the list, and stays.
- **From 600dp otherwise**: one column, the palette across it, rows of palettes two abreast.
- Browse has one, two or three abreast; insights has its colour beside its words. Nothing grows past
  1200dp. Settings and forms stay in one column of 600dp.
- **Keyboard and mouse**: a row, a band or a tab shows an outline (`QuietFocus`), never under a finger.

## Read aloud

- The order is header, tabs, page. The tabs are drawn at the foot but are read before the list.
- A strip whose bands are buttons has no name of its own: each band says its colour.
- A row that opens says whether it is open (`opensAndCloses`).

## Quiet

Before anything is added to a screen, and whenever one is looked at again:

- One thing to do in plain sight; the rest one tap further in.
- Say a thing once. If the label, the colour or another screen already says it, leave it out.
- Home is palettes. It does not invite, ask or remind: notifications are in settings, and a year's
  recap is in that year's menu and in insights. The one thing it says is that photos can't be seen.
- The year so far is on the year tab, not on every tab. Tapping it opens the insights.
- A palette has one line about it. No second remark under it.
- Insights says what no other screen does; months and the brightest week are in the recap.
- A list is for finding; the detail belongs to what is opened.
- At most one note a day. When a week, a month or a year close together, the longest speaks for all.
- A setting that changes how colours look shows it, on the newest week, and takes effect at once.

## Voice

In five lines:

1. **Brief first.** Two or three words for a label; one short sentence anywhere the app speaks.
2. **Lowercase labels, real sentences.** Labels, buttons, titles and values are lowercase. A
   sentence has a capital and a full stop, wherever it appears.
3. **Calm, plain, warm, to you.** Second person, contractions, everyday words. No exclamation
   marks, no emoji, no praise, no guilt.
4. **Say what happened and what to do.** No system words, no blame, never silence after a failure.
5. **One name per thing**, the same on every screen.

In detail:

- **Brief.** A hint is added only when the label cannot carry it, and then it is a few words;
  most rows have none. If a line restates its label, or explains what the screen already shows,
  it goes. A screen that can be empty says one line: "Nothing here yet." and the next step.
- **Lowercase**: buttons, titles, row names, values, section labels, tabs, dialog titles
  (which are short questions: "delete this collection?"), widget names and descriptions, and
  what a screen reader is told. Proper nouns keep their capital ("Monday", "August").
- **Sentences** end with a full stop: empty states, explanations, dialog bodies, toasts and
  notes. A line that says something is under way ends with an ellipsis instead ("Reading your
  photos…"). No trailing colons. No em dashes; an en dash only between two dates.
- **Plain words.** Say what happens, not what the system calls it. Not used: permission,
  process, reprocess, scan, sync, aggregate, exclude, invalid, failed, error. Instead: "hued
  sees…", "reading your photos", "redo", "leave it out", "couldn't…".
- **When something goes wrong**: what happened, then what to do, each a short sentence.
  "Couldn't save the image. Try again." "No weeks like that. Try another color."
- **Buttons.**
  - A dialog's pair is the action's own verb and "cancel": open / cancel, delete / cancel,
    save / cancel, redo / cancel.
  - Leaving a screen: "done" where things were being set, "close" where things were being
    looked at, "back" from a screen one level down, "cancel" from a form.
- **Names for things**, always these:
  - *palette*: the colours of a period. *colors*: what a palette is made of (American spelling,
    because that is what colour tools use).
  - *week, month, year*: the periods. *line*: the short sentence that goes with a palette.
  - *photo access*: what hued may read. *folder*: a place photos are kept. A folder is
    "left out", never excluded.
  - *collection*: a palette made for chosen dates or a folder. Made from a week or month
    ("save as collection") or from its tab. *name*: what the user calls a
    period or a collection.
  - *note*: a notification from hued. *wallpaper*: home screen, lock screen, or both.
- **Numbers and dates.** Digits for every count ("9 weeks", "3 of 10"). Dates as day, month,
  year ("3 Aug 2026", "10–16 August 2026"). On screen, a period in this year leaves the year out
  ("10–16 August"); anything shared or copied keeps it.

## Checklist for a new screen

1. Is the palette, if there is one, the biggest thing on it?
2. Is every piece of text one of the styles above, 13sp or larger, in one of the three inks?
3. Is there at most one filled pill?
4. Are all distances and radii from the tokens?
5. Does every row use a row component, and every small choice a `ChoiceRow`?
6. Does it still work at the largest system font size, and in the dark theme?
7. Does every string follow the voice?
