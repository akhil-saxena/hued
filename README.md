<p align="center"><img src="publishing/icon-512.png" width="96" alt=""></p>

<h1 align="center">hued</h1>

<p align="center">your life in color</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=app.hued">Google Play</a> ·
  <a href="https://github.com/akhil-saxena/hued/releases/latest">Download</a> ·
  <a href="DESIGN.md">Design</a> ·
  <a href="https://hued--your-life-in-color.web.app/privacy">Privacy</a>
</p>

<p align="center">
  <a href="https://github.com/akhil-saxena/hued/actions/workflows/ci.yml"><img src="https://github.com/akhil-saxena/hued/actions/workflows/ci.yml/badge.svg?branch=main" alt="Build status"></a>
</p>

<p align="center">
  <img src="publishing/screenshots/phone/1-week.png" width="23%" alt="This week's palette, with each color named">
  <img src="publishing/screenshots/phone/3-stripes.png" width="23%" alt="A year as one stripe a week">
  <img src="publishing/screenshots/phone/4-months.png" width="23%" alt="A year month by month">
  <img src="publishing/screenshots/phone/8-dark.png" width="23%" alt="Dark theme">
</p>

hued is an Android app that turns the photos you take into palettes: one for each week, month and year. A quiet winter goes grey, a trip away goes green, and you can see it at a glance.

It has no internet permission. Your photos never leave your phone.

## What it does

- **Palettes.** This week's colors as soon as you open the app, then swipe to month or year.
- **Names.** Every color gets one, from a list of more than 31,000, and every palette gets one short line.
- **Browse.** Find weeks by color, by color name or by month.
- **Year in color.** The color that led it, a stripe for every week, your brightest and softest weeks.
- **Share.** A story or a square card, with as much or as little on it as you like.
- **Wallpaper and widgets.** Let your wallpaper follow your week, or keep a palette on your home screen.
- **Every screen.** Phones, tablets, foldables and Chromebooks, in light and dark.

## Build it

You need JDK 17 and the Android SDK (API 36). The app runs on Android 7.0 and later.

```
git clone https://github.com/akhil-saxena/hued.git
cd hued
./gradlew :app:assembleDebug
```

Debug builds have a "developer tools" page in settings that fills the app with two years of made-up palettes, so you can see it without a photo library.

Run the checks with `./gradlew :app:testDebugUnitTest :app:lintDebug`.

## How it is built

Kotlin and Jetpack Compose, with Room, Hilt, WorkManager and Glance. Colors are read on the device with Android's Palette library. [DESIGN.md](DESIGN.md) describes how the app looks, moves and speaks.

| Folder | What is in it |
|---|---|
| `app/` | The app and its tests |
| `docs/` | The hosted privacy page |
| `licenses/` | Licenses of the bundled font and color names |
| `publishing/` | Play Store text, images and release steps |

Inside `app/src/main/java/app/hued`:

| Package | What is in it |
|---|---|
| `processing/` | Reading photos and building palettes |
| `data/` | The database, settings and repositories |
| `ui/` | Screens, shared components and the theme |
| `widget/`, `wallpaper/`, `notification/` | What hued shows outside the app |

## Contributing

Bug reports and ideas are welcome as [issues](https://github.com/akhil-saxena/hued/issues). For a code change, open an issue first if it is more than a small fix, keep the pull request to one thing, and run the checks before sending it. New screens follow [DESIGN.md](DESIGN.md).

## License

[MIT](LICENSE). hued bundles the [Outfit](licenses/Outfit-OFL.txt) font (SIL Open Font License) and color names from [meodai/color-names](https://github.com/meodai/color-names) ([MIT](licenses/color-names-MIT.txt)).
