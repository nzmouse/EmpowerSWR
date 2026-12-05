package com.empowerswr.luksave.ui.pdf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Vanuatu / British flag language buttons (drawn in Compose, no network) and an optional close (X) icon.
 * The current language is larger, with a border and an underline. Bislama is the default in the screens that use this.
 */
@Composable
fun SummaryLangToggle(
    lang: ContractSummary.Lang,
    onLangChange: (ContractSummary.Lang) -> Unit,
    showEnglish: Boolean,
    onClose: (() -> Unit)?,
    closeDescription: String,
    modifier: Modifier = Modifier
) {
    val tint = LocalContentColor.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        FlagLangButton(
            selected = lang == ContractSummary.Lang.BI,
            description = "Bislama",
            onClick = { onLangChange(ContractSummary.Lang.BI) },
            accent = tint
        ) { VanuatuFlag(Modifier.fillMaxSize()) }
        if (showEnglish) {
            FlagLangButton(
                selected = lang == ContractSummary.Lang.EN,
                description = "English",
                onClick = { onLangChange(ContractSummary.Lang.EN) },
                accent = tint
            ) { UnionJackFlag(Modifier.fillMaxSize()) }
        }
        if (onClose != null) {
            IconButton(onClick = onClose, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Default.Close, contentDescription = closeDescription, tint = tint, modifier = Modifier.size(36.dp))
            }
        }
    }
}

@Composable
private fun FlagLangButton(
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    accent: Color,
    flag: @Composable () -> Unit
) {
    val size: Dp = if (selected) 36.dp else 26.dp
    val shape = RoundedCornerShape(3.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .padding(horizontal = 2.dp, vertical = 2.dp)
            .semantics { contentDescription = description }
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier
                .size(width = size * 1.5f, height = size)
                .clip(shape)
                .then(if (selected) Modifier.border(2.dp, accent, shape) else Modifier)
        ) { flag() }
        Spacer(Modifier.height(3.dp))
        Box(
            Modifier
                .width(if (selected) size * 1.5f else 0.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .then(if (selected) Modifier.background(accent) else Modifier)
        )
    }
}

@Composable
fun VanuatuFlag(modifier: Modifier = Modifier) {
    val red = Color(0xFFD21034)
    val green = Color(0xFF009543)
    val gold = Color(0xFFFDCE12)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(red, size = Size(w, h / 2f))
        drawRect(green, topLeft = Offset(0f, h / 2f), size = Size(w, h / 2f))
        val apexX = w * 0.38f
        val midY = h / 2f
        val yPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(apexX, midY)
            lineTo(0f, h)
            moveTo(apexX, midY)
            lineTo(w, midY)
        }
        drawPath(yPath, Color.Black, style = Stroke(width = h * 0.26f, cap = StrokeCap.Butt))
        drawPath(yPath, gold, style = Stroke(width = h * 0.16f, cap = StrokeCap.Butt))
        val tri = Path().apply {
            moveTo(0f, 0f)
            lineTo(w * 0.30f, midY)
            lineTo(0f, h)
            close()
        }
        drawPath(tri, Color.Black)
    }
}

@Composable
fun UnionJackFlag(modifier: Modifier = Modifier) {
    val blue = Color(0xFF012169)
    val red = Color(0xFFC8102E)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(blue)
        val whiteW = h * 0.20f
        val redW = h * 0.10f
        drawLine(Color.White, Offset(0f, 0f), Offset(w, h), strokeWidth = whiteW)
        drawLine(Color.White, Offset(w, 0f), Offset(0f, h), strokeWidth = whiteW)
        drawLine(red, Offset(0f, 0f), Offset(w, h), strokeWidth = redW)
        drawLine(red, Offset(w, 0f), Offset(0f, h), strokeWidth = redW)
        drawRect(Color.White, topLeft = Offset(0f, h * 0.35f), size = Size(w, h * 0.30f))
        drawRect(Color.White, topLeft = Offset(w * 0.38f, 0f), size = Size(w * 0.24f, h))
        drawRect(red, topLeft = Offset(0f, h * 0.40f), size = Size(w, h * 0.20f))
        drawRect(red, topLeft = Offset(w * 0.42f, 0f), size = Size(w * 0.16f, h))
    }
}
