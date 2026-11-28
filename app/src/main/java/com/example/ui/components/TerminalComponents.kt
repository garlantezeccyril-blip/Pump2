package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.engine.TechnicalEngine
import com.example.domain.model.Candle
import com.example.domain.model.ExchangeFeedStatus
import com.example.domain.model.ScoreBreakdown
import com.example.domain.model.SignalPhase
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanData
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldImpulse
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.RoseDanger
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletAi
import com.example.ui.theme.VioletContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

fun formatPriceUsd(price: Double): String = when {
    price >= 1000.0 -> "$" + String.format(Locale.US, "%,.2f", price)
    price >= 1.0 -> "$" + String.format(Locale.US, "%.4f", price)
    price >= 0.01 -> "$" + String.format(Locale.US, "%.5f", price)
    else -> "$" + String.format(Locale.US, "%.7f", price)
}

fun formatVolumeUsd(vol: Double): String = when {
    vol >= 1_000_000_000.0 -> String.format(Locale.US, "$%.2fB", vol / 1_000_000_000.0)
    vol >= 1_000_000.0 -> String.format(Locale.US, "$%.1fM", vol / 1_000_000.0)
    vol >= 1_000.0 -> String.format(Locale.US, "$%.0fK", vol / 1_000.0)
    else -> String.format(Locale.US, "$%.0f", vol)
}

fun formatPct(value: Double): String = String.format(Locale.US, "%+.2f%%", value)

fun formatTimestampShort(ms: Long): String {
    val sdf = SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE)
    return sdf.format(Date(ms))
}

fun phaseColors(phase: SignalPhase): Pair<Color, Color> = when (phase) {
    SignalPhase.ACCUMULATION -> CyanData to CyanContainer
    SignalPhase.PRE_IMPULSION -> VioletAi to VioletContainer
    SignalPhase.SETUP -> EmeraldImpulse to EmeraldContainer
    SignalPhase.BREAKOUT -> AmberWarning to AmberContainer
    SignalPhase.TROP_TARD -> RoseDanger to RoseContainer
}

fun scoreAccent(score: Double): Color = when {
    score >= 72.0 -> EmeraldImpulse
    score >= 58.0 -> CyanData
    score >= 44.0 -> AmberWarning
    else -> TextSecondary
}

@Composable
fun PhaseBadge(phase: SignalPhase, modifier: Modifier = Modifier) {
    val (fg, bg) = phaseColors(phase)
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Text(
            text = phase.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

@Composable
fun ScoreGaugePill(score: Double, modifier: Modifier = Modifier) {
    val color = scoreAccent(score)
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.13f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = String.format(Locale.US, "%.0f", score),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = color
            )
            Text(
                text = "/100",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(start = 2.dp)
            )
        }
    }
}

@Composable
fun ExchangeStatusStrip(
    statuses: List<ExchangeFeedStatus>,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        statuses.forEach { st ->
            val dotColor = if (st.isOnline) EmeraldImpulse else RoseDanger
            Surface(
                color = ObsidianSurfaceElevated,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(
                    1.dp,
                    if (st.isOnline) ObsidianBorder else RoseDanger.copy(alpha = 0.45f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = st.exchange.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = if (st.isOnline) "${st.pairCount} • ${st.latencyMs}ms" else "Hors ligne",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (st.isOnline) TextSecondary else RoseDanger,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun WeightedScoreBars(
    breakdown: ScoreBreakdown,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        Triple("Force relative vs BTC & marché (30%)", breakdown.relativeStrengthScore, 30.0),
        Triple("Accumulation & OBV/ADL (20%)", breakdown.accumulationObvScore, 20.0),
        Triple("Compression BB/Keltner & ATR (15%)", breakdown.compressionAtrScore, 15.0),
        Triple("Momentum RSI & MACD (15%)", breakdown.momentumScore, 15.0),
        Triple("Tendance EMA 20/50, ADX & Supertrend (10%)", breakdown.trendScore, 10.0),
        Triple("Volume relatif RVOL (10%)", breakdown.rvolScore, 10.0)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianSurface, RoundedCornerShape(14.dp))
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Décomposition du Score Technique",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )
            Text(
                text = "Indice composite (non probabiliste)",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }

        rows.forEach { (label, score, maxWeight) ->
            val ratio = (score / maxWeight).toFloat().coerceIn(0f, 1f)
            val barColor = when {
                ratio >= 0.72f -> EmeraldImpulse
                ratio >= 0.48f -> CyanData
                else -> AmberWarning
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f / %.0f", score, maxWeight),
                        style = MaterialTheme.typography.labelMedium,
                        color = barColor
                    )
                }
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = barColor,
                    trackColor = ObsidianSurfaceElevated
                )
            }
        }
    }
}

@Composable
fun CandlestickIndicatorChart(
    candles: List<Candle>,
    modifier: Modifier = Modifier
) {
    val visible = remember(candles) { candles.takeLast(64) }
    if (visible.size < 5) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(ObsidianSurface, RoundedCornerShape(14.dp))
                .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Données graphiques OHLCV indisponibles pour cette unité.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
        return
    }

    val closes = remember(candles) { candles.map { it.close } }
    val ema20Full = remember(candles) { TechnicalEngine.emaSeries(closes, 20) }
    val ema50Full = remember(candles) { TechnicalEngine.emaSeries(closes, 50) }
    val startOffset = candles.size - visible.size
    val ema20 = ema20Full.subList(startOffset, candles.size)
    val ema50 = ema50Full.subList(startOffset, candles.size)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianSurface, RoundedCornerShape(14.dp))
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Chandeliers & EMA 20 / 50 (${visible.size} dernières bougies)",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LegendDot("EMA20", CyanData)
                LegendDot("EMA50", VioletAi)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
        ) {
            val w = size.width
            val h = size.height
            val priceAreaH = h * 0.78f
            val volAreaTop = h * 0.82f
            val volAreaH = h * 0.18f

            val minLow = min(visible.minOf { it.low }, min(ema20.min(), ema50.min()))
            val maxHigh = max(visible.maxOf { it.high }, max(ema20.max(), ema50.max()))
            val range = (maxHigh - minLow).coerceAtLeast(1e-9)
            val maxVol = visible.maxOf { it.volume }.coerceAtLeast(1e-9)

            fun yForPrice(p: Double): Float {
                val norm = ((p - minLow) / range).toFloat()
                return priceAreaH - (norm * (priceAreaH - 8f)) - 4f
            }

            // Subtle horizontal grid lines
            for (g in 1..3) {
                val gy = (priceAreaH / 4f) * g
                drawLine(
                    color = ObsidianBorder.copy(alpha = 0.45f),
                    start = Offset(0f, gy),
                    end = Offset(w, gy),
                    strokeWidth = 1f
                )
            }

            val step = w / visible.size.toFloat()
            val bodyWidth = (step * 0.60f).coerceIn(2f, 12f)

            visible.forEachIndexed { idx, c ->
                val cx = idx * step + step / 2f
                val isBull = c.close >= c.open
                val candleColor = if (isBull) EmeraldImpulse else RoseDanger

                // Wick
                drawLine(
                    color = candleColor.copy(alpha = 0.85f),
                    start = Offset(cx, yForPrice(c.high)),
                    end = Offset(cx, yForPrice(c.low)),
                    strokeWidth = 1.5f
                )

                // Body
                val openY = yForPrice(c.open)
                val closeY = yForPrice(c.close)
                val topY = min(openY, closeY)
                val rectH = max(2f, kotlin.math.abs(closeY - openY))
                drawRect(
                    color = candleColor,
                    topLeft = Offset(cx - bodyWidth / 2f, topY),
                    size = Size(bodyWidth, rectH)
                )

                // Volume bar
                val volH = ((c.volume / maxVol).toFloat() * volAreaH).coerceAtLeast(1f)
                drawRect(
                    color = candleColor.copy(alpha = 0.35f),
                    topLeft = Offset(cx - bodyWidth / 2f, h - volH),
                    size = Size(bodyWidth, volH)
                )
            }

            // EMA 20 and EMA 50 paths
            val ema20Path = Path()
            val ema50Path = Path()
            visible.indices.forEach { idx ->
                val cx = idx * step + step / 2f
                val y20 = yForPrice(ema20[idx])
                val y50 = yForPrice(ema50[idx])
                if (idx == 0) {
                    ema20Path.moveTo(cx, y20)
                    ema50Path.moveTo(cx, y50)
                } else {
                    ema20Path.lineTo(cx, y20)
                    ema50Path.lineTo(cx, y50)
                }
            }
            drawPath(ema20Path, color = CyanData, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
            drawPath(ema50Path, color = VioletAi, style = Stroke(width = 2.0f, cap = StrokeCap.Round))

            // Separator above volume
            drawLine(
                color = ObsidianBorder.copy(alpha = 0.5f),
                start = Offset(0f, volAreaTop - 3f),
                end = Offset(w, volAreaTop - 3f),
                strokeWidth = 1f
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
fun EquityCurveChart(
    curve: List<Double>,
    modifier: Modifier = Modifier
) {
    if (curve.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(ObsidianSurface, RoundedCornerShape(12.dp))
                .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Courbe de capital indisponible (aucun trade déclenché).",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
        return
    }

    val isPositive = curve.last() >= curve.first()
    val strokeColor = if (isPositive) EmeraldImpulse else RoseDanger

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(150.dp)
            .background(ObsidianSurface, RoundedCornerShape(12.dp))
            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minV = min(curve.min(), 100.0)
            val maxV = max(curve.max(), 100.0)
            val range = (maxV - minV).coerceAtLeast(0.5)

            fun yFor(v: Double): Float {
                return h - (((v - minV) / range).toFloat() * (h - 12f)) - 6f
            }

            // Baseline 100.0
            val baseY = yFor(100.0)
            drawLine(
                color = TextMuted.copy(alpha = 0.5f),
                start = Offset(0f, baseY),
                end = Offset(w, baseY),
                strokeWidth = 1.5f
            )

            val step = w / (curve.size - 1).toFloat()
            val linePath = Path()
            val fillPath = Path()

            curve.forEachIndexed { idx, v ->
                val x = idx * step
                val y = yFor(v)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, h)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(strokeColor.copy(alpha = 0.28f), Color.Transparent)
                )
            )
            drawPath(
                path = linePath,
                color = strokeColor,
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )
        }
    }
}
