# hued

**your life in color**

hued is a privacy-first Android app that extracts dominant color palettes from your photo gallery, organized by time period — week, month, or year — and presents them as beautiful, shareable visual summaries.

Every photo you take carries color. Over weeks and months, those colors tell a story you've never seen: muted greys through a quiet winter, vibrant greens from a trip to the coast, warm amber from evenings spent indoors. hued reveals that story.

All processing happens on-device. Your photos never leave your phone.

## Features

- **Instant palette on launch** — this week's palette, zero taps; switch to month or year
- **Color naming** — 31,000+ evocative color names, and one short line for every palette
- **Names and collections** — name a week; make a palette for any dates or one folder, such as a trip
- **Browse by color** — find weeks by hue, by text, or by picking any color
- **Insights and a year recap** — month by month, warm and cool, brightest and quietest weeks
- **Share and export** — story or square cards you can pare down; colors as a hex list, CSS or JSON
- **Wallpaper** — follows your week, on home, lock or both, in five hard-edged styles
- **Widgets** — week, month, year so far, one color; each can be set up
- **Notes** — optional, when a week, a month or a year is ready
- **Backup** — everything hued has worked out, in one file you save yourself
- **Privacy first** — no network permission, no analytics; access is granted in Android's own pickers

## Tech Stack

- Kotlin + Jetpack Compose
- Material 3 (heavily customized — the palette IS the theme)
- Room (local palette cache)
- Hilt (dependency injection)
- WorkManager (new-photo watch + weekly notification)
- Android Palette API (on-device color extraction)
- Glance (home screen widget)

## Design

The design language — type scale, colour roles and contrast rules, spacing, components, motion
and voice — is written down in [DESIGN.md](DESIGN.md).

- **Font:** Outfit (Light for display sizes, Regular for everything read)
- **Canvas:** Neutral off-white `#F8F7F5`, dynamically tinted by palette
- **Philosophy:** design-first app, not an app with design. The palette strip is the interface.

## Building

Open in Android Studio, let Gradle sync, run on device or emulator.

```
./gradlew assembleDebug
```

Requires Android SDK with API 36 target. Min SDK 24.

## License

All rights reserved.
