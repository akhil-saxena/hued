# Privacy Policy for hued

**Last updated:** December 30, 2026

## Overview

hued is designed with privacy as a core principle. All image processing happens entirely on your device. Your photos never leave your phone.

## Data Collection

hued does not collect, transmit, or store any personal data on external servers.

Specifically, hued does **not**:
- Upload your photos or any image data to any server
- Use analytics, tracking, or telemetry services
- Require an account or authentication
- Access the internet (no network permissions requested)
- Share any data with third parties
- Use advertising SDKs

## Data Stored on Device

hued stores the following data locally on your device:

- **Color data**: The main colors of each photo (hex color codes), with a reference to where that photo is on your device, the folder it is in and when it was taken. The photo itself is never copied
- **Palette metadata**: Aggregated color palettes per week, month and year, photo counts, poetic descriptions
- **Names and collections**: Names you give a week, month or year, and collections you save (a name, a range of dates, a folder)
- **Processing state**: Checkpoint data to resume scanning after interruption
- **Settings**: Your preferences: colors per palette, band widths, wallpaper, which notifications you want, share card options, and how each widget is set up
- **Folders**: Which folders you allowed hued to read, and which folders inside them you left out

All data is stored in the app’s private storage, which other apps cannot access.

## Photo Access

hued reads photos only from what you allow, and you choose that in Android’s own screens. You can pick one or more folders in the system folder picker; hued then reads only those folders, and needs no photo permission at all. Or you can allow all photos in the system permission dialog. On Android 14 and later that dialog also lets you select individual photos.

You can change this at any time in settings, under photo access, by reopening the same system screens. Folders you remove are forgotten along with the colors read from them.

hued reads image pixels to work out each photo’s main colors. No image data is stored or transmitted. Only the color codes, and a reference to the photo they came from, are saved.

When you tap a color, hued shows small previews of the photos that color was found in. These are read at that moment, shown on screen, and not kept. If you choose to open one, it is handed to the gallery app on your device.

## Notifications

If you allow notifications, hued can tell you when a week, a month or a year of colors is ready. You choose which of the three you get, and they are created on your device. Nothing is sent to or from a server.

## Backup Files

From settings you can save a backup file and restore one. The file is written and read through Android’s file picker, to wherever you choose. It holds what hued has worked out — each photo’s colors with its reference, folder and date, your palettes, names, collections and settings — and no image data.

The file stays on your device unless you move it or save it somewhere that syncs, such as a cloud drive you picked in the file picker. hued itself never uploads it.

## Share Cards and Wallpaper

When you share a palette, hued makes a PNG image containing only colors and text (no photos), or plain text listing its colors. It is shared through Android’s standard share sheet. Images are held briefly on your device and cleared the next time the app opens.

If you switch on the weekly wallpaper, or choose “use as wallpaper”, hued sets your device wallpaper to an image made only of your palette’s colors. Nothing leaves your device.

## Data Deletion

Uninstalling hued removes all stored data. Backup files you saved are yours and stay where you put them until you delete them.

## Children's Privacy

hued does not knowingly collect data from children under 13. The app contains no user-generated content, social features, or data collection.

## Changes to This Policy

Updates to this privacy policy will be reflected in the app and on this page with a new "Last updated" date.

## Contact

If you have questions about this privacy policy, contact: saxena.akhil42@gmail.com
