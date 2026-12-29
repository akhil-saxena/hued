# Play Store screenshots

Screenshots for each version live in `publishing/screenshots/<version>/`.

## Size

Capture at **1080×1920**. Play refuses phone screenshots more than twice as tall as they are
wide, so a 20:9 phone screen (1080×2400) is too tall.

## The 1.2.0 set, in listing order

| File | What it shows | Why it is here |
|---|---|---|
| `01-week.png` | Home: this week's palette filling the screen, colors named on the bands | The whole idea in one picture |
| `04-recap.png` | The year recap's first page | The headline feature of this release |
| `05-stripes.png` | A stripe for every week of the year | The most striking image in the app |
| `02-season.png` | The season tab | Shows the four time scales |
| `06-share.png` | The share preview with story, square and wallpaper | Shows what you can take out of the app |
| `07-widgets.png` | Three widgets on a palette wallpaper | Shows the app outside the app |
| `08-dark.png` | Home in dark mode | Dark mode exists and looks right |

## Capturing a new set

1. Use an emulator or phone set to 1080×1920 with a believable amount of history.
2. Clean the status bar with Android's demo mode:

   ```
   adb shell settings put global sysui_demo_allowed 1
   adb shell am broadcast -a com.android.systemui.demo -e command enter
   adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941
   adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
   ```

3. Capture with `adb exec-out screencap -p > name.png`.
4. Leave demo mode: `adb shell am broadcast -a com.android.systemui.demo -e command exit`.

The 1.2.0 set was captured with generated palettes, not a real photo library. Replace it with
captures from a real library when one is to hand.
