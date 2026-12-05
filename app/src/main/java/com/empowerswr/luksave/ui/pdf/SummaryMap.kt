package com.empowerswr.luksave.ui.pdf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Offline map of Australia (and Vanuatu in the same frame) so the worker can see the journey.
 * Equirectangular projection; pin is the farm's lat/lon from summary.json. No network.
 */
@Composable
fun SummaryJourneyMap(
    lat: Double,
    lon: Double,
    town: String?,
    modifier: Modifier = Modifier
) {
    val land = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
    val sea = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    val outline = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
    val pinColor = Color(0xFFC62828)
    val label = town?.takeIf { it.isNotBlank() }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.55f)) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(1.55f).padding(4.dp)) {
                drawRect(sea)
                fun xy(lonV: Double, latV: Double): Offset {
                    val x = ((lonV - LON_MIN) / (LON_MAX - LON_MIN) * size.width).toFloat()
                    val y = ((LAT_MAX - latV) / (LAT_MAX - LAT_MIN) * size.height).toFloat()
                    return Offset(x, y)
                }
                fun poly(pts: List<Pair<Double, Double>>, fill: Color) {
                    if (pts.size < 3) return
                    val p = Path()
                    val first = xy(pts[0].first, pts[0].second)
                    p.moveTo(first.x, first.y)
                    for (i in 1 until pts.size) {
                        val o = xy(pts[i].first, pts[i].second)
                        p.lineTo(o.x, o.y)
                    }
                    p.close()
                    drawPath(p, fill)
                    drawPath(p, outline, style = Stroke(width = size.minDimension * 0.006f))
                }
                poly(AUSTRALIA, land)
                poly(TASMANIA, land)
                for (island in VANUATU) poly(island, land)
                if (lon in LON_MIN..LON_MAX && lat in LAT_MIN..LAT_MAX) {
                    val pin = xy(lon, lat)
                    val r = size.minDimension * 0.028f
                    // Teardrop pin
                    val pinPath = Path().apply {
                        moveTo(pin.x, pin.y)
                        quadraticTo(pin.x - r * 1.6f, pin.y - r * 2.2f, pin.x, pin.y - r * 3.4f)
                        quadraticTo(pin.x + r * 1.6f, pin.y - r * 2.2f, pin.x, pin.y)
                        close()
                    }
                    drawPath(pinPath, pinColor)
                    drawCircle(Color.White, radius = r * 0.45f, center = Offset(pin.x, pin.y - r * 2.15f))
                }
            }
        }
        if (label != null) {
            Spacer(Modifier.height(4.dp))
            Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
}

// Frame includes western Australia through Vanuatu, so the journey is visible.
private const val LON_MIN = 112.0
private const val LON_MAX = 171.0
private const val LAT_MIN = -45.0
private const val LAT_MAX = -9.0

// Simplified mainland outline (lon, lat), clockwise from the west.
internal val AUSTRALIA: List<Pair<Double, Double>> = listOf(
    114.0 to -21.8, 113.6 to -24.8, 114.0 to -28.0, 114.9 to -31.8, 115.6 to -33.6,
    116.8 to -35.0, 120.0 to -34.0, 123.5 to -33.8, 126.5 to -32.4, 130.0 to -31.6,
    132.8 to -32.2, 135.8 to -34.9, 137.6 to -36.2, 139.7 to -37.4, 141.0 to -38.3,
    144.9 to -38.5, 146.4 to -39.0, 147.6 to -38.0, 149.7 to -37.6, 150.2 to -35.7,
    151.3 to -33.8, 153.1 to -31.3, 153.5 to -28.2, 153.1 to -26.4, 151.4 to -23.6,
    149.5 to -22.3, 146.8 to -19.1, 145.3 to -15.0, 143.6 to -12.6, 142.6 to -10.7,
    141.6 to -12.7, 141.6 to -15.5, 139.5 to -17.4, 136.9 to -15.7, 136.0 to -13.8,
    134.0 to -12.0, 132.0 to -11.4, 130.4 to -12.4, 129.0 to -14.6, 126.0 to -13.8,
    125.0 to -15.5, 122.8 to -16.7, 120.0 to -19.6, 116.8 to -20.6, 114.8 to -21.8
)

internal val TASMANIA: List<Pair<Double, Double>> = listOf(
    144.7 to -40.7, 146.0 to -40.9, 148.3 to -40.8, 148.3 to -42.4, 147.0 to -43.6,
    145.9 to -43.6, 144.7 to -43.2, 144.6 to -41.6
)

// Small island blobs: Santo, Malekula, Efate, Tanna / Aneityum.
internal val VANUATU: List<List<Pair<Double, Double>>> = listOf(
    listOf(166.7 to -14.6, 167.3 to -14.6, 167.3 to -15.7, 166.7 to -15.7),
    listOf(167.3 to -16.0, 167.8 to -16.0, 167.8 to -16.6, 167.3 to -16.6),
    listOf(168.1 to -17.5, 168.6 to -17.5, 168.6 to -17.9, 168.1 to -17.9),
    listOf(169.1 to -19.3, 169.5 to -19.3, 169.5 to -19.7, 169.1 to -19.7),
    listOf(169.6 to -20.1, 169.9 to -20.1, 169.9 to -20.3, 169.6 to -20.3)
)
