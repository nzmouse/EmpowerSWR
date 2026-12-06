package com.empowerswr.luksave.ui.whatsnew

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class Step { CARD, WALKTHROUGH }

/**
 * The whole "What's new" flow: the card, then (if the worker taps Learn more) the full-screen walkthrough.
 * [onFinished] is called once when the worker closes it, from either screen.
 */
@Composable
fun WhatsNewHost(release: WhatsNewRelease, onFinished: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(Step.CARD) }
    when (step) {
        Step.CARD -> WhatsNewCard(
            release = release,
            onLearnMore = { step = Step.WALKTHROUGH },
            onDismiss = onFinished
        )
        Step.WALKTHROUGH -> WhatsNewWalkthrough(release = release, onClose = onFinished)
    }
}

// ------------------------------------------------------------------------------------------------ the card

private fun WhatsNewArt.icon(): ImageVector = when (this) {
    WhatsNewArt.SIGN -> Icons.Default.Description
    WhatsNewArt.SUMMARY -> Icons.AutoMirrored.Filled.MenuBook
    WhatsNewArt.PHOTO -> Icons.Default.CameraAlt
    WhatsNewArt.CONTACT -> Icons.AutoMirrored.Filled.Chat
    WhatsNewArt.SURVEY -> Icons.Default.HowToVote
}

@Composable
private fun artColor(art: WhatsNewArt): Color = when (art) {
    WhatsNewArt.SIGN, WhatsNewArt.PHOTO, WhatsNewArt.SURVEY -> MaterialTheme.colorScheme.primary
    WhatsNewArt.SUMMARY, WhatsNewArt.CONTACT -> MaterialTheme.colorScheme.secondary
}

/** A card that slides up and fades in, with each feature appearing one after the other. */
@Composable
fun WhatsNewCard(release: WhatsNewRelease, onLearnMore: () -> Unit, onDismiss: () -> Unit) {
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    val scope = rememberCoroutineScope()
    // Close with the exit animation first, then tell the caller.
    fun close(after: () -> Unit) {
        visible.targetState = false
        scope.launch {
            delay(260)
            after()
        }
    }

    Dialog(
        onDismissRequest = { close(onDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(tween(300)) + scaleIn(initialScale = 0.85f, animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow)) +
                slideInVertically(tween(450, easing = FastOutSlowInEasing)) { it / 6 },
            exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.9f, animationSpec = tween(220)) + slideOutVertically(tween(220)) { it / 8 }
        ) {
            Card(
                modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column {
                    CardHeader(release)
                    Column(
                        Modifier
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        release.items.forEachIndexed { index, item -> CardItemRow(item, delayMillis = 450 + index * 220L) }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(onClick = { close(onLearnMore) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                            BilingualLabel(WhatsNewNotes.LEARN_MORE)
                        }
                        Button(onClick = { close(onDismiss) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                            BilingualLabel(WhatsNewNotes.GOT_IT)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardHeader(release: WhatsNewRelease) {
    val infinite = rememberInfiniteTransition(label = "sparkle")
    val spin by infinite.animateFloat(
        0f, 360f, infiniteRepeatable(tween(9000, easing = androidx.compose.animation.core.LinearEasing)), label = "spin"
    )
    val pulse by infinite.animateFloat(
        0.9f, 1.12f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)))
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(52.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }.clip(CircleShape).background(Color.White.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White,
                modifier = Modifier.size(30.dp).graphicsLayer { rotationZ = spin }
            )
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(WhatsNewNotes.CARD_TITLE.bi, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(WhatsNewNotes.CARD_TITLE.en, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
            Text("Luksave ${release.label}", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }
    }
}

@Composable
private fun CardItemRow(item: WhatsNewItem, delayMillis: Long) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(delayMillis)
        shown = true
    }
    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(350)) + slideInHorizontally(tween(450, easing = FastOutSlowInEasing)) { it / 3 } + expandHorizontally(tween(300))
    ) {
        Row(verticalAlignment = Alignment.Top) {
            AnimatedFeatureIcon(item.art, startDelay = 120)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title.bi, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(item.short.bi, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text(item.title.en, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(item.short.en, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * The little round icon for one feature. It pops in with a bounce, then keeps a gentle motion of its own:
 * the document tilts, the book bobs, the camera flashes, the chat bubble rings.
 */
@Composable
fun AnimatedFeatureIcon(art: WhatsNewArt, startDelay: Long = 0, size: androidx.compose.ui.unit.Dp = 48.dp) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(startDelay)
        started = true
    }
    val pop by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
        label = "pop"
    )
    val infinite = rememberInfiniteTransition(label = "icon")
    val wave by infinite.animateFloat(
        -1f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "wave"
    )
    val color = artColor(art)
    Box(
        Modifier
            .size(size)
            .graphicsLayer {
                scaleX = pop
                scaleY = pop
                when (art) {
                    WhatsNewArt.SIGN -> rotationZ = wave * 10f
                    WhatsNewArt.SUMMARY -> translationY = wave * 4.dp.toPx()
                    WhatsNewArt.PHOTO -> {
                        val flash = 1f + 0.12f * (1f - abs(wave))
                        scaleX = pop * flash
                        scaleY = pop * flash
                    }
                    WhatsNewArt.CONTACT -> rotationZ = wave * 14f
                    WhatsNewArt.SURVEY -> translationY = -abs(wave) * 5.dp.toPx()
                }
            }
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(art.icon(), contentDescription = null, tint = color, modifier = Modifier.size(size * 0.55f))
    }
}

/** Bislama on top, English small under it, for buttons. */
@Composable
internal fun BilingualLabel(text: Bilingual, bigBi: Boolean = true) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text.bi, fontSize = if (bigBi) 17.sp else 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(text.en, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

// ------------------------------------------------------------------------------------------- the walkthrough

/** Full screen. One page per feature, with an animated picture, page dots, and Skip / Next / Done. */
@Composable
fun WhatsNewWalkthrough(release: WhatsNewRelease, onClose: () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val items = release.items
        val pagerState = rememberPagerState { items.size }
        val scope = rememberCoroutineScope()
        val isLast = pagerState.currentPage == items.lastIndex

        // The background colour slides from one page's colour to the next while swiping.
        val blue = MaterialTheme.colorScheme.primaryContainer
        val green = MaterialTheme.colorScheme.secondaryContainer
        val base = MaterialTheme.colorScheme.background
        fun pageColor(i: Int) = if (items.getOrNull(i)?.art.let { it == WhatsNewArt.SIGN || it == WhatsNewArt.PHOTO || it == WhatsNewArt.SURVEY }) blue else green
        val fraction = pagerState.currentPageOffsetFraction
        val next = if (fraction >= 0f) pagerState.currentPage + 1 else pagerState.currentPage - 1
        val tint = lerp(pageColor(pagerState.currentPage), pageColor(next.coerceIn(0, items.lastIndex)), abs(fraction))

        Surface(Modifier.fillMaxSize(), color = base) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.85f), base)))) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    // top bar: the release name and Skip
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Luksave ${release.label}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("${WhatsNewNotes.CARD_TITLE.bi} / ${WhatsNewNotes.CARD_TITLE.en}", style = MaterialTheme.typography.bodySmall)
                        }
                        AnimatedVisibility(visible = !isLast, enter = fadeIn(), exit = fadeOut()) {
                            TextButton(onClick = onClose) { BilingualLabel(WhatsNewNotes.SKIP, bigBi = false) }
                        }
                    }

                    HorizontalPager(state = pagerState, modifier = Modifier.weight(1f).fillMaxWidth(), pageSpacing = 16.dp) { page ->
                        val item = items[page]
                        // 0 when this page is centred, +-1 when it is a whole page away
                        val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        val away = abs(offset).coerceIn(0f, 1f)
                        WalkthroughPage(item, away = away, offset = offset)
                    }

                    // dots
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(items.size) { i ->
                            val selected = i == pagerState.currentPage
                            val width by animateDpAsState(if (selected) 28.dp else 10.dp, spring(dampingRatio = 0.6f), label = "dotWidth")
                            val color by animateColorAsState(
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, tween(250), label = "dotColor"
                            )
                            Box(
                                Modifier
                                    .padding(horizontal = 4.dp)
                                    .height(10.dp)
                                    .width(width)
                                    .clip(CircleShape)
                                    .background(color)
                                    .semantics { contentDescription = "${i + 1} / ${items.size}" }
                            )
                        }
                    }

                    // bottom buttons: Next, which becomes Done on the last page
                    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                        Button(
                            onClick = {
                                if (isLast) onClose()
                                else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1, animationSpec = tween(500, easing = FastOutSlowInEasing)) }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            AnimatedContent(
                                targetState = isLast,
                                transitionSpec = { (fadeIn(tween(220)) + scaleIn(initialScale = 0.8f)) togetherWith fadeOut(tween(120)) },
                                label = "nextDone"
                            ) { last -> BilingualLabel(if (last) WhatsNewNotes.DONE else WhatsNewNotes.NEXT) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WalkthroughPage(item: WhatsNewItem, away: Float, offset: Float) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val artSize = minOf(maxWidth - 40.dp, maxHeight * 0.5f, 300.dp)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(8.dp))
            // The picture drifts and shrinks a little more than the text as the page leaves (a parallax feel).
            Box(
                Modifier.graphicsLayer {
                    translationX = offset * size.width * 0.25f
                    val s = 1f - 0.25f * away
                    scaleX = s
                    scaleY = s
                    alpha = 1f - away
                }
            ) {
                WhatsNewIllustration(item.art, size = artSize)
            }
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.graphicsLayer { alpha = 1f - away * 1.4f; translationY = away * 40f },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(item.title.bi, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(item.title.en, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Text(item.detail.bi, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(item.detail.en, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
