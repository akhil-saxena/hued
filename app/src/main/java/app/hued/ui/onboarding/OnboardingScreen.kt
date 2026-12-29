package app.hued.ui.onboarding

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import app.hued.ui.components.PillButton
import app.hued.ui.theme.inkOn
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// 5 visually distinct swatches — warm, cool, natural, soft, golden
// dominantIndex per swatch varies position so selection feels organic
private val swatchColors = listOf(
    // Warm terracotta family — dominant top-left
    listOf(Color(0xFFCB6D51), Color(0xFFD4956A), Color(0xFFE8B89A), Color(0xFFA85A3C)),
    // Cool ocean family — dominant bottom-right
    listOf(Color(0xFF5B93B5), Color(0xFF85B8D4), Color(0xFF2C526B), Color(0xFF3B6B8A)),
    // Natural forest family — dominant top-right
    listOf(Color(0xFF72A67E), Color(0xFF4A7C59), Color(0xFF9DC4A5), Color(0xFF3A6145)),
    // Dusty lavender family — dominant bottom-left
    listOf(Color(0xFFB8A9C9), Color(0xFF9882B0), Color(0xFF7B6897), Color(0xFFC4B8D6)),
    // Warm amber family — dominant bottom-right
    listOf(Color(0xFFD4A24E), Color(0xFFE8C476), Color(0xFFBF8A32), Color(0xFFC49540)),
)

// Which cube index is "dominant" per swatch (varies the pick position)
private val dominantIndices = listOf(0, 3, 1, 2, 3)

// The 5 dominant colors form the palette
private val resultPalette = listOf(
    Color(0xFFCB6D51),
    Color(0xFF3B6B8A),
    Color(0xFF4A7C59),
    Color(0xFF7B6897),
    Color(0xFFC49540),
)

private val SWATCH_COUNT = 5
private val SWATCH_SIZE = 56.dp
private val INNER_GAP = 3.dp
private val INNER_RADIUS = 3.dp
private val OUTER_RADIUS = 6.dp

private val resultNames = listOf("Terracotta", "Harbour Blue", "Fern", "Dusk Violet", "Amber")

/**
 * One screen: a short animation shows what hued does (several colours in, one palette out), then
 * the promise, the three things worth knowing, and the button that asks for photo access. Tapping
 * anywhere skips the animation.
 */
@Composable
fun OnboardingScreen(
    onPermissionResult: (granted: Boolean) -> Unit,
    onComplete: () -> Unit,
) {
    val context = LocalContext.current
    var skipped by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }

    // Per-swatch stagger appearance
    val swatchAppeared = remember { List(SWATCH_COUNT) { Animatable(0f) } }
    // Per-swatch: non-dominant fade out
    val nonDominantAlpha = remember { List(SWATCH_COUNT) { Animatable(1f) } }
    // Per-swatch: dominant scale up
    val dominantScale = remember { List(SWATCH_COUNT) { Animatable(1f) } }
    // Per-band: strip band alpha
    val bandAlpha = remember { List(SWATCH_COUNT) { Animatable(0f) } }
    // Swatch row: collapses once every colour has been picked
    val swatchAreaAlpha = remember { Animatable(1f) }
    // Copy + button entrance
    val ctaAlpha = remember { Animatable(0f) }
    val ctaOffsetY = remember { Animatable(24f) }

    // Denying used to leave the user on an unchanged screen with no explanation of why nothing
    // happened.
    var permissionDenied by remember { mutableStateOf(false) }

    val galleryPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        val granted = permissions.values.any { it }
        permissionDenied = !granted
        onPermissionResult(granted)
        onComplete()
    }

    // Restarting on `skipped` cancels the running sequence, so a tap jumps straight to the end.
    LaunchedEffect(skipped) {
        if (skipped) {
            swatchAppeared.forEach { it.snapTo(1f) }
            bandAlpha.forEach { it.snapTo(1f) }
            swatchAreaAlpha.snapTo(0f)
            ctaOffsetY.snapTo(0f)
            ctaAlpha.animateTo(1f, tween(200))
            finished = true
            return@LaunchedEffect
        }

        delay(300)

        // Phase 1: Swatches appear with stagger
        for (i in 0 until SWATCH_COUNT) {
            launch { swatchAppeared[i].animateTo(1f, tween(300, easing = FastOutSlowInEasing)) }
            delay(80)
        }
        delay(350)

        // Phase 2: Select dominant from each swatch, one at a time
        for (i in 0 until SWATCH_COUNT) {
            // Non-dominant cubes fade out, dominant scales up
            launch { nonDominantAlpha[i].animateTo(0.15f, tween(350)) }
            launch { dominantScale[i].animateTo(1.15f, tween(280, easing = FastOutSlowInEasing)) }
            delay(220)

            // Band appears in strip
            launch { bandAlpha[i].animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
            delay(180)

            // Dominant settles back
            launch { dominantScale[i].animateTo(1f, tween(200)) }
            delay(120)
        }

        delay(300)

        // Phase 3: Swatches fade out, copy and button fade/slide in
        launch { swatchAreaAlpha.animateTo(0f, tween(450, easing = FastOutSlowInEasing)) }
        delay(200)
        launch { ctaOffsetY.animateTo(0f, tween(600, easing = FastOutSlowInEasing)) }
        ctaAlpha.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
        finished = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .clickable(
                enabled = !finished,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { skipped = true }
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 20.dp),
        )

        // Centred when there is room; scrolls when there isn't (short or split screens).
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
        // Phase 1-2: the "photos" the palette is drawn from. Stays in the layout while it fades
        // so nothing below it jumps.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(swatchAreaAlpha.value),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until SWATCH_COUNT) {
                SwatchCell(
                    colors = swatchColors[i],
                    dominantIndex = dominantIndices[i],
                    appeared = swatchAppeared[i].value,
                    nonDominantAlpha = nonDominantAlpha[i].value,
                    dominantScale = dominantScale[i].value,
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))

        // The palette they become — the same labelled strip the home screen shows.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(OUTER_RADIUS)),
        ) {
            resultPalette.forEachIndexed { index, color ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .alpha(bandAlpha[index].value)
                        .background(color),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Text(
                        text = resultNames[index],
                        style = MaterialTheme.typography.labelSmall,
                        color = inkOn(color).copy(alpha = 0.86f),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .padding(bottom = 12.dp)
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
                                layout(placeable.height, placeable.width) {
                                    placeable.place(
                                        x = -(placeable.width - placeable.height) / 2,
                                        y = -(placeable.height - placeable.width) / 2,
                                    )
                                }
                            }
                            .rotate(-90f),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(28.dp))

        // Phase 3: promise, the three things worth knowing, and the ask.
        Column(
            modifier = Modifier
                .alpha(ctaAlpha.value)
                .offset { IntOffset(0, ctaOffsetY.value.dp.roundToPx()) },
        ) {
            Text(
                text = stringResource(R.string.tagline),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(16.dp))

            Promise(resultPalette[1], stringResource(R.string.onboarding_point_reads))
            Promise(resultPalette[2], stringResource(R.string.onboarding_point_private))
            Promise(resultPalette[4], stringResource(R.string.onboarding_point_rhythm))

            Spacer(modifier = Modifier.height(28.dp))

            PillButton(
                text = stringResource(R.string.show_me_my_colors),
                onClick = {
                    val permissions = when {
                        Build.VERSION.SDK_INT >= 34 -> arrayOf(
                            Manifest.permission.READ_MEDIA_IMAGES,
                            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                        )
                        Build.VERSION.SDK_INT >= 33 -> arrayOf(
                            Manifest.permission.READ_MEDIA_IMAGES,
                        )
                        else -> arrayOf(
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                        )
                    }
                    galleryPermissionLauncher.launch(permissions)
                },
                color = MaterialTheme.colorScheme.onBackground,
                filled = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (permissionDenied) {
                // After a refusal Android may not show its dialog again, so offer the way to the
                // app's permission page as well.
                Text(
                    text = stringResource(R.string.permission_denied_message),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalHuedTextMuted.current,
                )
                Spacer(modifier = Modifier.height(8.dp))
                PillButton(
                    text = stringResource(R.string.open_app_settings),
                    onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    color = LocalHuedTextMuted.current,
                )
            } else {
                Text(
                    text = stringResource(R.string.dcim_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalHuedTextFaint.current,
                )
            }
        }

        } // scrolling column
        } // BoxWithConstraints
    }
}

/** One line of the onboarding promise, led by a dot in one of the palette's colours. */
@Composable
private fun Promise(dot: Color, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = LocalHuedTextMuted.current,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun SwatchCell(
    colors: List<Color>,
    dominantIndex: Int,
    appeared: Float,
    nonDominantAlpha: Float,
    dominantScale: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .size(SWATCH_SIZE)
            .scale(appeared)
            .alpha(appeared)
            .clip(RoundedCornerShape(OUTER_RADIUS)),
        verticalArrangement = Arrangement.spacedBy(INNER_GAP),
    ) {
        for (row in 0..1) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(INNER_GAP),
            ) {
                for (col in 0..1) {
                    val idx = row * 2 + col
                    val isDominant = idx == dominantIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .then(
                                if (isDominant) Modifier.scale(dominantScale)
                                else Modifier.alpha(nonDominantAlpha)
                            )
                            .clip(RoundedCornerShape(INNER_RADIUS))
                            .background(colors.getOrElse(idx) { Color.Gray }),
                    )
                }
            }
        }
    }
}
