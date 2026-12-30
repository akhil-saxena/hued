package app.hued.ui.share

import app.hued.data.AppSettings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import app.hued.ui.theme.HuedCanvasDark
import app.hued.ui.theme.HuedTextMutedDark
import app.hued.ui.theme.HuedTextPrimaryDark
import app.hued.ui.theme.HuedRadius
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import app.hued.ui.main.PaletteMath
import app.hued.ui.main.copyToClipboard
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.compose.BackHandler
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.hued.R
import app.hued.ui.settings.SettingsEntryPoint
import app.hued.wallpaper.WallpaperOutcome
import app.hued.wallpaper.WallpaperTarget
import dagger.hilt.android.EntryPointAccessors
import app.hued.data.model.TimePeriod
import app.hued.ui.components.PillButton
import app.hued.ui.main.PeriodPaletteUi
import app.hued.ui.theme.HuedCanvasResting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@Composable
fun ShareOverlay(
    palette: PeriodPaletteUi,
    period: TimePeriod,
    isCurrent: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    // The wallpaper format is drawn the way settings would apply it.
    val settings by remember {
        EntryPointAccessors.fromApplication(context.applicationContext, SettingsEntryPoint::class.java)
            .settingsStore().settingsFlow
    }.collectAsState(initial = AppSettings())
    ShareOverlay(
        key = Triple(palette, settings.wallpaperStyle, settings.weightedBands),
        formats = ShareFormat.entries,
        render = { format, dark, options ->
            ShareCardRenderer.renderBitmap(
                context, palette, period, isCurrent, dark, format, options,
                wallpaperStyle = settings.wallpaperStyle,
                weightedWallpaper = settings.weightedBands,
            )
        },
        withOptions = true,
        copyText = PaletteMath.asText(palette.title, palette.colorNames, palette.hexCodes),
        export = { format -> PaletteExport.text(format, palette.title, palette.colorNames, palette.hexCodes) },
        onDismiss = onDismiss,
    )
}

/**
 * Previews an image made by [render] and offers to save it, set it as wallpaper or share it.
 *
 * @param key re-renders when it changes.
 * @param formats the shapes on offer; with more than one, a row of choices appears under the preview.
 * @param withOptions offer the switches for what the card carries (date, line, names, mark, the
 * user's own line). They are remembered between shares, and the preview is the image that is saved.
 * @param copyText when given, a "copy colors" link puts this text on the clipboard.
 * @param export when given, an "export" link offers the palette as a hex list, CSS or JSON and
 * hands the text to the system share sheet (which can also copy it).
 */
@Composable
fun ShareOverlay(
    key: Any?,
    formats: List<ShareFormat> = listOf(ShareFormat.STORY),
    render: (format: ShareFormat, dark: Boolean, options: ShareOptions) -> Bitmap,
    withOptions: Boolean = false,
    copyText: String? = null,
    export: ((ExportFormat) -> String)? = null,
    onDismiss: () -> Unit,
) {
    // System back closes the overlay instead of leaving the app.
    BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var stage by remember { mutableIntStateOf(0) }
    var format by remember { mutableStateOf(formats.first()) }

    // The card follows the app: a dark canvas when the app is dark.
    val dark = isSystemInDarkTheme()

    val store = remember {
        EntryPointAccessors.fromApplication(context.applicationContext, SettingsEntryPoint::class.java).settingsStore()
    }
    // Null until the remembered choices are read, so the card is not drawn twice.
    val savedOptions by store.shareOptionsFlow.collectAsState(initial = null)
    val options = if (withOptions) savedOptions else ShareOptions()
    var editingNote by remember { mutableStateOf(false) }
    val setOptions = { changed: ShareOptions -> scope.launch { store.setShareOptions(changed) }; Unit }

    LaunchedEffect(key, dark, format, options) {
        val current = options ?: return@LaunchedEffect
        bitmap = withContext(Dispatchers.Default) {
            try {
                render(format, dark, current)
            } catch (e: Exception) {
                android.util.Log.e("ShareOverlay", "Failed to render share card", e)
                null
            }
        }
        delay(50)
        stage = 1
    }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (stage >= 1) 0.93f else 0f,
        animationSpec = tween(300),
        label = "scrim",
    )
    val cardScale by animateFloatAsState(
        targetValue = if (stage >= 1) 1f else 0.85f,
        animationSpec = tween(350),
        label = "cardScale",
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (stage >= 1) 1f else 0f,
        animationSpec = tween(300),
        label = "cardAlpha",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim layer — blocks touches from reaching screen below
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
        // Content layer — card + pills
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
        ) {
            // The preview must leave room for the controls under it, so it is sized by whichever
            // runs out first: the width of a phone, or the height of a wide, short display.
            val controlsHeight = 190.dp + (if (withOptions) 48.dp else 0.dp) + (if (editingNote) 56.dp else 0.dp)
            val previewWidth = minOf(maxWidth * 0.72f, 320.dp, (maxHeight - controlsHeight) * 9f / 16f)
            Column(
                modifier = Modifier
                    .scale(cardScale)
                    .alpha(cardAlpha),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The preview takes the shape of the image itself, inside a box that fits every
                // format, so switching between them never moves the buttons underneath.
                Box(
                    modifier = Modifier
                        .width(previewWidth)
                        .aspectRatio(9f / 16f),
                    contentAlignment = Alignment.Center,
                ) {
                    val currentBitmap = bitmap
                    if (currentBitmap != null) {
                        Image(
                            bitmap = currentBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_share_card),
                            modifier = Modifier
                                .aspectRatio(
                                    ratio = currentBitmap.width.toFloat() / currentBitmap.height,
                                    // Taller than the box (a long phone screen): fit by height.
                                    matchHeightConstraintsFirst = currentBitmap.width * 16 < currentBitmap.height * 9,
                                )
                                .clip(RoundedCornerShape(HuedRadius.large)),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(HuedRadius.large))
                                .background(HuedCanvasResting.copy(alpha = 0.3f)),
                        )
                    }
                }

                if (formats.size > 1) {
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        formats.forEach { option ->
                            val selected = option == format
                            Text(
                                text = stringResource(option.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) HuedTextPrimaryDark else HuedTextMutedDark,
                                textDecoration = if (selected) TextDecoration.Underline else null,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(HuedRadius.pill))
                                    .selectable(selected = selected, role = Role.Tab) { format = option }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                } else {
                    Spacer(Modifier.height(10.dp))
                }

                // What the card carries. A wallpaper is only the palette, so it has nothing to switch.
                if (withOptions && options != null && format != ShareFormat.WALLPAPER) {
                    ShareOptionChips(
                        options = options,
                        editingNote = editingNote,
                        onEditNote = { editingNote = !editingNote },
                        onChange = setOptions,
                    )
                }

                Spacer(Modifier.height(10.dp))

                // PNG-encoding a 1080×1920 bitmap and writing it to disk takes well over a frame
                // budget. Doing that in onClick froze the UI on every save/share/wallpaper tap.
                // One primary action, two secondary ones, and a quiet way out underneath.
                // The scrim is near-black in either theme, so the card's controls use the dark theme's inks.
                val onScrim = HuedTextPrimaryDark
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillButton(
                        text = stringResource(R.string.save),
                        onClick = {
                            bitmap?.let { bmp -> scope.launch { saveBitmapToGallery(context, bmp) } }
                        },
                        color = onScrim,
                    )
                    PillButton(
                        text = stringResource(R.string.set_wallpaper),
                        onClick = {
                            bitmap?.let { bmp -> scope.launch { setAsWallpaper(context, bmp) } }
                        },
                        color = onScrim,
                    )
                    PillButton(
                        text = stringResource(R.string.share),
                        onClick = {
                            bitmap?.let { bmp -> scope.launch { shareBitmap(context, bmp) } }
                        },
                        color = onScrim,
                        filled = true,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (copyText != null) {
                        val copied = stringResource(R.string.copied_palette)
                        QuietLink(stringResource(R.string.copy_colors)) {
                            copyToClipboard(context, copyText, copied)
                        }
                    }
                    if (export != null) {
                        var choosing by remember { mutableStateOf(false) }
                        Box {
                            QuietLink(stringResource(R.string.export)) { choosing = true }
                            DropdownMenu(
                                expanded = choosing,
                                onDismissRequest = { choosing = false },
                                shape = RoundedCornerShape(HuedRadius.medium),
                                containerColor = MaterialTheme.colorScheme.background,
                            ) {
                                listOf(
                                    ExportFormat.HEX to R.string.export_hex,
                                    ExportFormat.CSS to R.string.export_css,
                                    ExportFormat.JSON to R.string.export_json,
                                ).forEach { (format, label) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(label),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onBackground,
                                            )
                                        },
                                        onClick = {
                                            choosing = false
                                            shareText(context, export(format))
                                        },
                                    )
                                }
                            }
                        }
                    }
                    QuietLink(stringResource(R.string.close), onDismiss)
                }
            }
        }
    }
}

/** A compact row of switches under the format tabs, and a one-line field for the user's own text. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareOptionChips(
    options: ShareOptions,
    editingNote: Boolean,
    onEditNote: () -> Unit,
    onChange: (ShareOptions) -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Chip(stringResource(R.string.share_option_date), options.showDate) {
                onChange(options.copy(showDate = !options.showDate))
            }
            // The user's own line takes the poetic line's place, so that switch has nothing to do.
            if (options.note.isBlank()) {
                Chip(stringResource(R.string.share_option_line), options.showLine) {
                    onChange(options.copy(showLine = !options.showLine))
                }
            }
            Chip(stringResource(R.string.share_option_names), options.showNames) {
                onChange(options.copy(showNames = !options.showNames))
            }
            Chip(stringResource(R.string.share_option_mark), options.showWordmark) {
                onChange(options.copy(showWordmark = !options.showWordmark))
            }
            Chip(stringResource(R.string.share_option_note), options.note.isNotBlank() || editingNote, onEditNote)
        }
        if (editingNote) {
            Spacer(Modifier.height(8.dp))
            // Held locally while typing, so the caret never jumps when the saved value comes back.
            var text by remember { mutableStateOf(options.note) }
            BasicTextField(
                value = text,
                onValueChange = {
                    text = ShareOptions.cleanNote(it)
                    onChange(options.copy(note = text))
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = HuedTextPrimaryDark,
                    textAlign = TextAlign.Center,
                ),
                cursorBrush = SolidColor(HuedTextPrimaryDark),
                modifier = Modifier
                    .widthIn(min = 220.dp, max = 320.dp)
                    .border(0.75.dp, HuedTextMutedDark, RoundedCornerShape(HuedRadius.pill))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.Center) {
                        if (text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.share_note_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = HuedTextMutedDark,
                            )
                        }
                        field()
                    }
                },
            )
        }
    }
}

/** A small on/off pill: filled when on, an outline when off. */
@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(HuedRadius.pill)
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (on) HuedCanvasDark else HuedTextMutedDark,
        modifier = Modifier
            .clip(shape)
            .then(
                if (on) Modifier.background(HuedTextPrimaryDark)
                else Modifier.border(0.75.dp, HuedTextMutedDark, shape),
            )
            .toggleable(value = on, role = Role.Switch) { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun QuietLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = HuedTextMutedDark,
        modifier = Modifier
            .clip(RoundedCornerShape(HuedRadius.pill))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

private suspend fun shareBitmap(context: Context, bitmap: Bitmap) {
    val uri = withContext(Dispatchers.IO) {
        try {
            val file = writeBitmapToCache(context, bitmap)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            android.util.Log.e("ShareOverlay", "Failed to write share card", e)
            null
        }
    }
    if (uri == null) {
        toast(context, R.string.save_failed)
        return
    }
    try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, null).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    } catch (e: Exception) {
        android.util.Log.e("ShareOverlay", "Failed to share", e)
        toast(context, R.string.save_failed)
    }
}

/** Hands plain text to the system share sheet, which offers every app that takes text, and "copy". */
private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Puts the card on the screen chosen in settings, and says where it went. */
private suspend fun setAsWallpaper(context: Context, bitmap: Bitmap) {
    val entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, SettingsEntryPoint::class.java)
    val target = entryPoint.settingsStore().getCurrent().wallpaperTarget
    val message = when (entryPoint.wallpaperUpdater().apply(bitmap)) {
        WallpaperOutcome.APPLIED -> when (target) {
            WallpaperTarget.HOME -> R.string.wallpaper_set_home
            WallpaperTarget.LOCK -> R.string.wallpaper_set_lock
            WallpaperTarget.BOTH -> R.string.wallpaper_set_both
        }
        WallpaperOutcome.APPLIED_TO_BOTH -> R.string.wallpaper_set_both_instead
        WallpaperOutcome.FAILED -> R.string.wallpaper_failed
    }
    toast(context, message)
}

private suspend fun saveBitmapToGallery(context: Context, bitmap: Bitmap) {
    val ok = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveViaMediaStore(context, bitmap)
            } else {
                saveViaLegacyFile(context, bitmap)
            }
        } catch (e: Exception) {
            android.util.Log.e("ShareOverlay", "Failed to save to gallery", e)
            false
        }
    }
    toast(context, if (ok) R.string.saved_to_gallery else R.string.save_failed)
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
private fun saveViaMediaStore(context: Context, bitmap: Bitmap): Boolean {
    val values = android.content.ContentValues().apply {
        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, shareFileName())
        put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/hued")
        put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = context.contentResolver.insert(
        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values,
    ) ?: return false

    context.contentResolver.openOutputStream(uri)?.use { stream ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
    } ?: return false

    values.clear()
    values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
    context.contentResolver.update(uri, values, null, null)
    return true
}

/**
 * Pre-Android-10 path. RELATIVE_PATH and IS_PENDING only exist from API 29, so on API 23–28 the
 * MediaStore insert above threw and "save" reported failure for every user on those releases.
 */
private fun saveViaLegacyFile(context: Context, bitmap: Bitmap): Boolean {
    @Suppress("DEPRECATION")
    val picturesDir = android.os.Environment.getExternalStoragePublicDirectory(
        android.os.Environment.DIRECTORY_PICTURES,
    )
    val dir = File(picturesDir, "hued")
    if (!dir.exists() && !dir.mkdirs()) return false

    val file = File(dir, shareFileName())
    FileOutputStream(file).use { stream ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
    }
    // Without this the file exists but never shows up in the gallery.
    android.media.MediaScannerConnection.scanFile(
        context, arrayOf(file.absolutePath), arrayOf("image/png"), null,
    )
    return true
}

private fun shareFileName(): String = "hued_palette_${System.currentTimeMillis()}.png"

private suspend fun toast(context: Context, resId: Int) = withContext(Dispatchers.Main) {
    android.widget.Toast.makeText(context, context.getString(resId), android.widget.Toast.LENGTH_SHORT).show()
}

private fun writeBitmapToCache(context: Context, bitmap: Bitmap): File {
    val cachePath = File(context.cacheDir, "share_cards")
    cachePath.mkdirs()
    // A unique name per share: reusing one filename meant a receiving app that had already cached
    // the previous card by URI could re-attach the stale image.
    val file = File(cachePath, shareFileName())
    FileOutputStream(file).use { stream ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
    }
    return file
}
