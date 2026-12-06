package com.snsdpen.launcher.ui.modules

import com.snsdpen.launcher.ui.drawSolid
import androidx.compose.ui.graphics.drawscope.clipRect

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

// 2026-12-06 剛さん「明るさはもっと黄色っぽく、音量は紫とかに」
private val BrightnessShade = Color(0xFFFFD21F)   // 黄
private val VolumeShade = Color(0xFF9B6BFF)       // 紫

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
    // 2026-12-06 剛さん: マットな質感 + 濃淡でメリハリ。地より 1 段暗い溝に、値まで色の帯(左が濃く右が本来の色。同じ色の中の濃淡だけ)
    val glyph = if (isBrightness) "BRIGHTNESS" else "VOLUME"   // 2026-12-06 剛さん「アイコンじゃなくて英語表記で」
    // 溝はバーと同系色の暗い色(真っ黒だと目立つ。2026-12-06 剛さん)
    val base = lerp(lerp(shade, p.backdrop.first(), 0.55f), Color.Black, 0.45f)
    val lip = 0.dp
    val radius = 10.dp
    Box(Modifier.fillMaxSize().then(gesture)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = radius.toPx()
            drawSolid(base, Offset.Zero, size, r)
            val w = size.width * level
            if (w > 0f) clipRect(right = w) {
                drawRoundRect(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(lerp(shade, Color.Black, 0.38f), shade), startX = 0f, endX = w.coerceAtLeast(1f)),
                    size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                )
            }
            val faceH = size.height
            for (k in 1 until 10) {
                val x = size.width * k / 10f
                val len = if (k == 5) 0.30f else 0.16f
                drawRect(Color.White.copy(alpha = 0.18f), topLeft = Offset(x - 0.5.dp.toPx(), faceH * (1f - len)), size = Size(1.dp.toPx(), faceH * len))
            }
            if (w > 0f && level < 1f) drawRect(Color.White.copy(alpha = 0.9f), topLeft = Offset(w - 1.5.dp.toPx(), faceH * 0.2f), size = Size(3.dp.toPx(), faceH * 0.6f))
        }
        Text(glyph, color = Color.White.copy(alpha = 0.92f), fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, letterSpacing = 1.5.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp, bottom = lip))
        Text("${Math.round(level * 100)}", color = Color.White.copy(alpha = 0.92f), fontSize = 22.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, bottom = lip))
    }
}
