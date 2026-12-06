package com.snsdpen.launcher.ui.modules

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.border

import com.snsdpen.launcher.ui.tile
import com.snsdpen.launcher.ui.drawTile
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snsdpen.launcher.data.readBrightness
import com.snsdpen.launcher.data.readVolume
import com.snsdpen.launcher.model.ModuleEvent
import com.snsdpen.launcher.model.ModuleScope
import com.snsdpen.launcher.model.ModuleSpec
import com.snsdpen.launcher.model.Span
import com.snsdpen.launcher.ui.GridGap
import com.snsdpen.launcher.ui.LocalPalette
import com.snsdpen.launcher.ui.WhileResumed
import com.snsdpen.launcher.ui.stableHash
import kotlinx.coroutines.delay

/**
 * ブロックのスライダー(DRIVE 用): 明るさ(slider:brightness)と音量(slider:volume)。
 * 1 マス 1 ブロック、左から点いている数が今の値。押した位置の段に一発、なぞれば連続。編集中は触れない
 */
val SliderSpec = ModuleSpec(
    kind = "slider",
    name = "SLIDER",
    singleton = false,
    defaultSize = { face -> if (face == com.snsdpen.launcher.model.Face.COVER) Span(16, 2) else Span(8, 2) },
    minSize = { Span(4, 1) },
    exists = { _, id -> id == "brightness" || id == "volume" },
    content = { SliderModule(it) },
)

private val BrightnessShade = Color(0xFFFFB020)   // 琥珀
private val VolumeShade = Color(0xFFFF6A3D)       // 橙寄りの赤(明るさの琥珀と見分けやすく)

@Composable
private fun SliderModule(scope: ModuleScope) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val isBrightness = scope.id == "brightness"
    val shade = if (isBrightness) BrightnessShade else VolumeShade
    val label = if (isBrightness) "BRT" else "VOL"
    // 今の値。表示中は 1 秒ごとに読み直す(音量キーなど外で変わった分)。触っている間は指の値
    var level by remember { mutableStateOf(0.5f) }
    var touching by remember { mutableStateOf(false) }
    WhileResumed(scope.id) {
        while (true) {
            if (!touching) level = if (isBrightness) readBrightness(context) else readVolume(context)
            delay(1000)
        }
    }
    val emit = scope.emit
    val cols = scope.span.w.coerceAtLeast(1)
    val rows = scope.span.h.coerceAtLeast(1)
    fun apply(x: Float, width: Float) {
        if (width <= 0f) return
        val v = (x / width).coerceIn(0f, 1f)
        // 押した所のブロックまで点ける(ブロック単位に丸める)
        level = v
        emit(if (isBrightness) ModuleEvent.SetBrightness(level) else ModuleEvent.SetVolume(level))
    }
    val gesture = if (!scope.editMode) Modifier
        .pointerInput(scope.id) { detectTapGestures { o -> apply(o.x, size.width.toFloat()) } }
        .pointerInput(scope.id) {
            var x = 0f
            detectHorizontalDragGestures(
                onDragStart = { o -> touching = true; x = o.x; apply(x, size.width.toFloat()) },
                onDragEnd = { touching = false },
                onDragCancel = { touching = false },
            ) { change, dx -> change.consume(); x += dx; apply(x, size.width.toFloat()) }
        }
    else Modifier
    // 2026-12-06 剛さん「タイルっぽすぎて面白くない」→ 車の計器のような 1 本のバー。
    // 暗いガラスの溝に、値まで光る帯(左が暗く右が明るい)。目盛りを刻み、先端に光の点。左に記号、右に数字
    val glyph = if (isBrightness) "☀" else "♪"
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    Box(
        Modifier.fillMaxSize()
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Black.copy(alpha = 0.25f))))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .then(gesture),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width * level
            if (w > 0f) {
                drawRect(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(lerp(shade, Color.Black, 0.55f), shade), startX = 0f, endX = w.coerceAtLeast(1f)),
                    size = Size(w, size.height),
                )
                // 帯の上半分に光沢
                drawRect(
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), endY = size.height * 0.55f),
                    size = Size(w, size.height * 0.55f),
                )
                // 先端の光
                drawCircle(
                    androidx.compose.ui.graphics.Brush.radialGradient(listOf(shade.copy(alpha = 0.9f), Color.Transparent), center = Offset(w, size.height / 2), radius = size.height * 0.9f),
                    radius = size.height * 0.9f, center = Offset(w, size.height / 2),
                )
                drawRect(Color.White.copy(alpha = 0.85f), topLeft = Offset(w - 1.5.dp.toPx(), size.height * 0.18f), size = Size(3.dp.toPx(), size.height * 0.64f))
            }
            // 目盛り(10 等分。5 は長く)
            for (k in 1 until 10) {
                val x = size.width * k / 10f
                val len = if (k == 5) 0.30f else 0.16f
                drawRect(Color.White.copy(alpha = 0.22f), topLeft = Offset(x - 0.5.dp.toPx(), size.height * (1f - len)), size = Size(1.dp.toPx(), size.height * len))
            }
        }
        Text(glyph, color = Color.White.copy(alpha = 0.92f), fontSize = 22.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp))
        Text("${Math.round(level * 100)}", color = Color.White.copy(alpha = 0.92f), fontSize = 22.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp))
    }
}
