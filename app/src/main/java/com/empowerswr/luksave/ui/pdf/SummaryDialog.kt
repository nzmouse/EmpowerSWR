package com.empowerswr.luksave.ui.pdf

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** What the worker does after the last card. */
enum class SummaryNext { CONDITIONS, SIGN, DONE }

/**
 * The contract summary as a step-through: ONE big point per screen with an icon, large text, Back / Next and "3 of 7".
 * Bislama first (English via the flag buttons when the summary has English). The last card leads into the next step of signing.
 * The Bislama/English words in the buttons are drafts for the Translation Assistant to check.
 */
@Composable
fun SummaryDialog(
    summary: ContractSummary.Summary,
    next: SummaryNext,
    lang: ContractSummary.Lang,
    onLangChange: (ContractSummary.Lang) -> Unit,
    onFinish: (SummaryNext) -> Unit,
    onDismiss: () -> Unit
) {
    val bi = lang == ContractSummary.Lang.BI
    val nextTitle = when (next) {
        SummaryNext.CONDITIONS -> if (bi) "Nekis: jekem ol kondisen" else "Next: check the conditions"
        SummaryNext.SIGN -> if (bi) "Nekis: sainem" else "Next: sign"
        SummaryNext.DONE -> if (bi) "Yu finisim lukluk" else "You have read the summary"
    }
    val nextLine = when (next) {
        SummaryNext.CONDITIONS -> if (bi) "Yu mas ridim mo tikim ol kondisen bifo yu sainem." else "Read and tick the conditions before you sign."
        SummaryNext.SIGN -> if (bi) "Taem yu rere, sainem kontrak." else "When you are ready, sign the contract."
        SummaryNext.DONE -> null
    }
    val finishLabel = when (next) {
        SummaryNext.CONDITIONS -> if (bi) "Jekem ol kondisen" else "Check conditions"
        SummaryNext.SIGN -> if (bi) "Sainem" else "Sign"
        SummaryNext.DONE -> if (bi) "Finis" else "Done"
    }
    val cards = remember(summary, lang, next) { ContractSummary.cards(summary, lang, nextTitle, nextLine) }
    var index by remember { mutableStateOf(0) }
    if (index > cards.lastIndex) index = cards.lastIndex
    val card = cards.getOrNull(index)
    val last = index >= cards.lastIndex
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (bi) "Samari blong kontrak" else "Contract summary",
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                            color = onPrimary, modifier = Modifier.weight(1f)
                        )
                        CompositionLocalProvider(LocalContentColor provides onPrimary) {
                            SummaryLangToggle(
                                lang = lang,
                                onLangChange = onLangChange,
                                showEnglish = ContractSummary.hasEnglish(summary),
                                onClose = onDismiss,
                                closeDescription = if (bi) "Klosem" else "Close"
                            )
                        }
                    }
                    if (cards.isNotEmpty()) {
                        Text(
                            if (bi) "${index + 1} long ${cards.size}" else "${index + 1} of ${cards.size}",
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                            color = onPrimary, modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { if (cards.isEmpty()) 0f else (index + 1f) / cards.size },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                        color = onPrimary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    )
                }

                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (card != null) {
                        Box(
                            Modifier.size(96.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(iconFor(card.icon), null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Spacer(Modifier.height(16.dp))
                        if (card.title.isNotBlank()) {
                            Text(card.title, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                        if (card.big != null) {
                            Spacer(Modifier.height(14.dp))
                            Text(card.big, fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.primary)
                        }
                        if (card.mapLat != null && card.mapLon != null) {
                            Spacer(Modifier.height(12.dp))
                            SummaryJourneyMap(lat = card.mapLat, lon = card.mapLon, town = card.mapTown, modifier = Modifier.fillMaxWidth())
                        }
                        if (card.lines.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            card.lines.forEach { line ->
                                val align = if (line.center || card.isNext) TextAlign.Center else TextAlign.Start
                                val size = when {
                                    line.large -> 32.sp
                                    line.bold -> 24.sp
                                    else -> 21.sp
                                }
                                val lh = when {
                                    line.large -> 38.sp
                                    line.bold -> 30.sp
                                    else -> 29.sp
                                }
                                Text(
                                    line.text,
                                    fontSize = size,
                                    lineHeight = lh,
                                    fontWeight = if (line.bold) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    textAlign = align
                                )
                            }
                        }
                        if (card.blocks.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            SummaryBlocks(card.blocks)
                        }
                        if (card.rows.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            SummaryDeductionsTable(card.cols, card.rows)
                        }
                    }
                }

                Surface(tonalElevation = 3.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(
                        Modifier.fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (index > 0) index-- },
                            enabled = index > 0,
                            modifier = Modifier.weight(1f).height(60.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (bi) "Bak" else "Back", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { if (last) onFinish(next) else index++ },
                            modifier = Modifier.weight(2f).height(60.dp)
                        ) {
                            Text(if (last) finishLabel else if (bi) "Nekis" else "Next", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryBlocks(blocks: List<ContractSummary.Block>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (b in blocks) {
            when (b.type) {
                "heading" -> Text(b.text.orEmpty(), fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                "bullets" -> {
                    if (b.text != null) {
                        Text(b.text, fontSize = 21.sp, lineHeight = 28.sp, fontWeight = if (b.bold) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.fillMaxWidth())
                    }
                    b.items.forEach { item ->
                        Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 2.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("•", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            Text(item, fontSize = 21.sp, lineHeight = 29.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
                else -> Text(
                    b.text.orEmpty(),
                    fontSize = 21.sp,
                    lineHeight = 29.sp,
                    fontWeight = if (b.bold) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SummaryDeductionsTable(cols: List<String>, rows: List<ContractSummary.CardRow>) {
    val totalBg = MaterialTheme.colorScheme.surfaceVariant
    Column(Modifier.fillMaxWidth()) {
        if (cols.size >= 2) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(cols[0], Modifier.weight(2f), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(cols.getOrElse(1) { "" }, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.End)
                Text(cols.getOrElse(2) { "" }, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.End)
            }
            HorizontalDivider(thickness = 2.dp)
        }
        rows.forEachIndexed { i, r ->
            val w = if (r.bold) FontWeight.Bold else FontWeight.Normal
            if (r.bold) HorizontalDivider(thickness = 2.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (r.bold) totalBg else MaterialTheme.colorScheme.surface)
                    .padding(vertical = 9.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(r.label, Modifier.weight(2f), fontSize = 18.sp, lineHeight = 23.sp, fontWeight = w)
                Text(r.a.orEmpty(), Modifier.weight(1f), fontSize = 18.sp, fontWeight = w, textAlign = TextAlign.End)
                Text(r.b.orEmpty(), Modifier.weight(1f), fontSize = 18.sp, fontWeight = w, textAlign = TextAlign.End)
            }
            HorizontalDivider(thickness = if (r.bold) 2.dp else 1.dp)
        }
    }
}

private fun iconFor(name: String): ImageVector = when (name) {
    "employer" -> Icons.Default.Business
    "farm" -> Icons.Default.Agriculture
    "place" -> Icons.Default.Place
    "calendar" -> Icons.Default.CalendarMonth
    "length" -> Icons.Default.HourglassBottom
    "clock" -> Icons.Default.Schedule
    "money" -> Icons.Default.Payments
    "deductions" -> Icons.AutoMirrored.Filled.ReceiptLong
    "conditions" -> Icons.Default.Checklist
    "phone" -> Icons.Default.SupportAgent
    "health" -> Icons.Default.HealthAndSafety
    "rights" -> Icons.Default.Gavel
    "next" -> Icons.AutoMirrored.Filled.ArrowForward
    else -> Icons.Default.Info
}

/** Compact book-icon chip. Tap opens the step-through, or a short reason dialog if it could not be loaded. Words stay off the status strip so the next-step text (e.g. Tap Sign) is visible. */
@Composable
fun SummaryEntryChip(
    load: ContractSummary.Load,
    lang: ContractSummary.Lang,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bi = lang == ContractSummary.Lang.BI
    val ready = load is ContractSummary.Load.Ready
    val loading = load is ContractSummary.Load.Loading || load is ContractSummary.Load.Idle
    val desc = when {
        ready -> if (bi) "Samari" else "Summary"
        loading -> if (bi) "Lodim samari" else "Loading summary"
        else -> if (bi) "Samari i no gat" else "Summary not available"
    }
    Box(
        modifier
            .clickable(onClick = onClick)
            .size(40.dp),
        contentAlignment = Alignment.Center
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        else Icon(
            Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = desc,
            modifier = Modifier.size(22.dp),
            tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
