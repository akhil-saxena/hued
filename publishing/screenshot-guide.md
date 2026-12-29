# Play Store screenshots

Each store image is a capture of the app in a dark rounded frame on a soft tint, with a headline
above and a line of explanation below. They are built, along with the feature graphic, by:

```
python3 publishing/compose_store_screenshots.py
```

The script reads `publishing/screenshots/raw/` and writes `phone/`, `tablet/` and `foldable/`
beside it. Headlines, tints and sizes are all in the script. It needs Pillow (`pip install pillow`).

## What Play accepts

- Phone images may be at most twice as tall as they are wide, so a 20:9 screen is framed inside a
  1080x2160 canvas; the raw capture is never uploaded as it is.
- Foldables want the unfolded screen at 1:1 and at 4:3, and the folded cover screen in portrait at
  10:16. The script outputs exactly those shapes.

## Capturing a new raw set

Set the emulator to each size, then capture with `adb exec-out screencap -p > name.png`.

| Prefix | `adb shell wm size` | `adb shell wm density` |
|---|---|---|
| `phone_` | 1080x2400 | reset |
| `tab_` | 1600x2560 | 320 |
| `sq_` | 1840x1840 | 420 |
| `f43_` | 2208x1656 | 420 |
| `cover_` | 1080x2092 | 420 |

Clean the status bar first with Android's demo mode:

```
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
```

Leave it with `-e command exit`, and put the emulator back with `adb shell wm size reset`.

The 1.2.0 set was captured with generated palettes, not a real photo library. Replace it with
captures from a real library when one is to hand.
