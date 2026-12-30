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
  there is exactly what is read. Nothing leaves the phone unless the user sends it: a share, an
  export, a backup file they save themselves.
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
- There is no accent colour. A primary action is a filled pill in primary ink.
- Lines and outlines are ink at low opacity (hairlines 0.5–0.75dp); opacity is fine for
  decoration, never for anything that has to be read.

## Space and shape

Tokens live in `ui/theme/Spacing.kt`.

- Screen margin **24dp**. Content is held to a readable column on tablets and unfolded phones.
- Between groups **28dp**; between a section label and its content **10dp**.
- Rows are at least **48dp** tall with 12dp above and below their content; so is anything tappable.
- Corners: **4dp** small strips and thumbnails, **6dp** hero strips, colour blocks and cards,
  **16dp** sheets, dialogs and whole-image previews, **full pill** for every control.
- No shadows and no filled cards. Things are separated by space, then by a hairline.

## Components

- **Palette strip** (`PaletteStrip`): the hero. Bands may name themselves, upright, in `inkOn`.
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
- **Nudge card** (`NudgeCard`): an outlined invitation with two answers. One at a time, asked once.
- **Progress** (`ProcessingStatus`): one line and a 2dp bar. The first read is the exception: it
  takes the screen, as a palette strip that fills in.
- **Settings** is a short list of subjects, each row showing where it stands, with a small screen
  behind each. The list never scrolls; a subject with more than one control gets its own screen,
  headed by its name and "back".
- **Pickers** are Android's own wherever one exists — folders, photos, files, dates — so access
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
  can be switched off per widget.
- **Dialogs**: only to confirm something slow or irreversible. Title, one sentence, a filled pill
  to go ahead and an outline pill to back out.

## Motion

Motion explains a change; it never decorates.

- **Quick, 140–220ms**: toggles, things leaving.
- **Standard, 260–320ms**: screens arriving (a short slide and fade), rows opening.
- **Slow, 400–600ms**: the canvas changing tint, progress filling in.
- Going deeper slides in from the right; coming back reverses it.

## Voice

- **Brief first.** A label says it in two or three words. A hint is added only when the label
  cannot carry it, and then it is a few words. Anywhere the app speaks in a sentence — an empty
  state, a dialog, a card, a toast — it is one short sentence. If a line restates its label, or
  explains what a glance at the screen already shows, it goes.
- **Labels are lowercase**: buttons, titles, row names, values, section labels, tabs
  ("photo access", "go ahead", "this week"). Proper nouns keep their capital ("Monday").
- **Sentences are sentences**: a capital and a full stop, wherever the app speaks in a full
  sentence — empty states, explanations, dialogs. Toasts are a short sentence without the stop.
- **Hints under a row** are lowercase fragments without a full stop, and rare: most rows have none.
- Plain words, second person, contractions. Say what happens, not what the system calls it:
  "reading your photos", not "processing gallery"; "leave it out", not "exclude".
- No exclamation marks, no emoji, no praise, no guilt. Silence is better than a nudge.
- American spelling in the interface ("color"), because that is what colour tools use.

## Checklist for a new screen

1. Is the palette, if there is one, the biggest thing on it?
2. Is every piece of text one of the styles above, 13sp or larger, in one of the three inks?
3. Is there at most one filled pill?
4. Are all distances and radii from the tokens?
5. Does every row use a row component, and every small choice a `ChoiceRow`?
6. Does it still work at the largest system font size, and in the dark theme?
7. Does every string follow the voice?
