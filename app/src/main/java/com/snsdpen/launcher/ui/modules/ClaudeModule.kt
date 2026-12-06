package com.snsdpen.launcher.ui.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snsdpen.launcher.model.Face
import com.snsdpen.launcher.model.ModuleEvent
import com.snsdpen.launcher.model.ModuleScope
import com.snsdpen.launcher.model.ModuleSpec
import com.snsdpen.launcher.model.Span
import com.snsdpen.launcher.notif.DuetItem
import com.snsdpen.launcher.notif.NotifListener
import com.snsdpen.launcher.ui.GridGap
import com.snsdpen.launcher.ui.LocalPalette
import com.snsdpen.launcher.ui.matte
import com.snsdpen.launcher.ui.cardFace
import com.snsdpen.launcher.ui.cardPressed
import com.snsdpen.launcher.ui.cardChip

const val REF_CLAUDE = "claude"

/** Claude の地の色(押せる所の目印。どの配色でも白文字が読める濃さ) */
private val ClaudeOrange = Color(0xFFC96442)
/** Duet の板のグラデーション(左上が明るいテラコッタ → 右下が深い色) */
private val DuetBrush = androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFE08A68), Color(0xFFD97757), Color(0xFFB9573A)))
private val DuetPressed = androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFC97A5C), Color(0xFFB9573A)))
/** 見出しは明朝(Claude の見出しと同じ筋)。本文は Murecho のまま */
private val TitleFont = androidx.compose.ui.text.font.FontFamily.Serif
private fun solid(c: Color) = androidx.compose.ui.graphics.SolidColor(c)

/**
 * CLAUDE ページ(旧 TASK)の上半分(2026-12-06 剛さん「Claude Duet を窓口に。とても押しやすく。返信待ちが見えるように。チャットのボタンは要らない」)。
 * 大きなオレンジの板が Claude Duet: 板を押すとアプリ、中に Duet の通知(返信待ちなど)を並べ、1 件押すとその会話へ。
 * 押している間は色が変わる。Claude Code の帯は 2026-12-06 にやめ、「新しいセッション」はプロジェクト一覧の見出しへ移した
 */
val ClaudeSpec = ModuleSpec(
    kind = REF_CLAUDE,
    name = "CLAUDE",
    defaultSize = { face -> if (face == Face.COVER_WIDE) Span(13, 13) else Span(16, 11) },
    minSize = { Span(6, 4) },
    content = { ClaudeArea(it) },
)

@Composable
private fun ClaudeArea(scope: ModuleScope) {
    val context = LocalContext.current
    val items by NotifListener.duet.collectAsState()
    val activity by NotifListener.duetActivity.collectAsState()
    val last by NotifListener.duetLast.collectAsState()
    remember { NotifListener.loadDuetLast(context); 0 }
    val listening = remember { NotifListener.isEnabled(context) }
    fun openDuet() {
        val i = context.packageManager.getLaunchIntentForPackage(NotifListener.DUET_PKG)
            ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        if (i != null) runCatching { context.startActivity(i) }
    }
    fun openItem(it: DuetItem) {
        val pi = it.open ?: return openDuet()
        val opts = android.app.ActivityOptions.makeBasic().apply {
            if (android.os.Build.VERSION.SDK_INT >= 34)
                setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        }.toBundle()
        if (runCatching { pi.send(context, 0, null, null, null, null, opts) }.isFailure) openDuet()
    }

    val p = LocalPalette.current
    // カードの配色では、カードの間を広めに空けて浮いて見せる
    Column(Modifier.fillMaxSize().padding(top = if (p.cards) 6.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(if (p.cards) 12.dp else GridGap)) {
        // ---- Claude Duet(主役) ----
        Pressable(scope, ::openDuet, Modifier.fillMaxWidth().weight(1f), solid(if (p.cards) p.cardFace else ClaudeOrange), solid(if (p.cards) p.cardPressed else ClaudeOrange.copy(alpha = 0.75f)), radius = if (p.cards) 18.dp else 0.dp, lift = if (p.cards) 10.dp else 0.dp) {
            // 2026-12-06 剛さん「オレンジのベタ塗りがのっぺり。参考画像のようにメリハリを」
            // → 地は生成り(暗い配色は濃いグレー)、文字は黒、オレンジは差し色: 右側に点と線の模様、「開く」の板、返信待ちの数
            val ink = if (p.cards) p.fg else Color.White
            val dim = if (p.cards) p.fgDim else Color.White.copy(alpha = 0.85f)
            if (p.cards) DuetPattern(Color(0xFFD97757), Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 2026-12-06 剛さん「のっぺりし過ぎ。それぞれのアイコンでアクセントを、やり過ぎずに」→ Duet 本物のアイコンを題の左に
                    if (p.cards) scope.apps.firstOrNull { it.packageName == NotifListener.DUET_PKG }?.let {
                        com.snsdpen.launcher.data.AppIcon(app = it, size = 64.dp)
                        Spacer(Modifier.width(14.dp))
                    }
                    Text("Claude Duet", color = ink, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, fontFamily = if (p.cards) TitleFont else null, modifier = Modifier.weight(1f))
                    // 2026-12-06 剛さん「開く の文字はいらない。矢印だけでいい」
                    Text("›", color = if (p.cards) p.fgDim else Color.White, fontSize = 34.sp, lineHeight = 36.sp)
                }
                activity?.let { Text(it, color = dim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)) }
                Spacer(Modifier.height(8.dp))
                when {
                    !listening -> Text("通知へのアクセスを許可すると、ここに Claude からのメッセージが出ます", color = dim, fontSize = 15.sp)
                    // 新しい通知が無い間は、最後に届いたメッセージを見せる(押すと Duet を開く)
                    items.isEmpty() -> {
                        val l = last
                        if (l == null) Text("まだメッセージはありません", color = dim, fontSize = 15.sp)
                        else {
                            val at = java.text.SimpleDateFormat("M/d HH:mm", java.util.Locale.JAPAN).format(java.util.Date(l.time))
                            Text("最新のメッセージ  $at", color = dim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                            DuetRow(l, scope, rowMin = scope.cell * 2, round = p.cards) { openDuet() }
                        }
                    }
                    else -> {
                        Text("新しいメッセージ ${items.size}", color = if (p.cards) p.accent else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), enabled = !scope.editMode), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items.forEach { DuetRow(it, scope, rowMin = scope.cell * 2, round = p.cards) { openItem(it) } }
                        }
                    }
                }
            }
        }
        // Claude Code の帯は 2026-12-06 にやめた(剛さん「なくてもいい」)。新しいセッションはプロジェクト一覧の見出しから
    }
}

/**
 * Duet の板の模様: 点と線(つながり)。板の右側に置き、端で切れる。色は差し色 1 色、塗りは平ら(光沢なし)
 */
@Composable
private fun DuetPattern(color: Color, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        // 右 45% の中の点(x は幅、y は高さに対する割合)
        val pts = listOf(0.64f to 0.84f, 0.75f to 0.58f, 0.87f to 0.88f, 0.95f to 0.50f, 1.03f to 0.74f, 0.82f to 1.08f, 0.71f to 1.06f)
            .map { (x, y) -> androidx.compose.ui.geometry.Offset(x * w, y * h) }
        val edges = listOf(0 to 1, 1 to 2, 1 to 3, 2 to 4, 3 to 4, 2 to 5, 0 to 6, 0 to 2)
        // small cards get a smaller pattern so it never swamps the title
        val k = (h / 200.dp.toPx()).coerceIn(0.55f, 1f)
        val stroke = 5.dp.toPx() * k
        edges.forEach { (a, b) -> drawLine(color, pts[a], pts[b], strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round) }
        val radii = listOf(13, 17, 15, 12, 16, 14, 11)
        pts.forEachIndexed { i, o -> drawCircle(color, radius = radii[i].dp.toPx() * k, center = o) }
    }
}

/** Duet の通知 1 件。白い札にして、オレンジの板の上で押せる所だと分かるように */
@Composable
private fun DuetRow(item: DuetItem, scope: ModuleScope, rowMin: Dp, round: Boolean, onClick: () -> Unit) {
    Pressable(scope, onClick, Modifier.fillMaxWidth().heightIn(min = rowMin), solid(LocalPalette.current.cardChip), solid(LocalPalette.current.cardPressed),
        radius = if (round) 10.dp else 0.dp, lift = if (round) 4.dp else 0.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (item.title.isNotBlank()) Text(item.title, color = LocalPalette.current.fg, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.text.isNotBlank()) Text(item.text, color = LocalPalette.current.fgDim, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Text("›", color = ClaudeOrange, fontSize = 24.sp)
        }
    }
}

/** 押している間だけ色が変わる板。編集中は押せない(長押しで編集へ) */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Pressable(
    scope: ModuleScope, onClick: () -> Unit, modifier: Modifier,
    bg: androidx.compose.ui.graphics.Brush, pressedBg: androidx.compose.ui.graphics.Brush,
    radius: Dp = 0.dp, lift: Dp = 0.dp, content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val tap = if (scope.editMode) Modifier else Modifier.combinedClickable(
        interactionSource = source, indication = null,
        onClick = onClick, onLongClick = { scope.emit(ModuleEvent.EnterEdit) },
    )
    // 2026-12-06 剛さん: マットな板(同系色の濃淡 + やわらかい落ち影)。押している間は影が浅くなり、色が 1 段濃くなる
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(radius)
    if (lift > 0.dp && bg is androidx.compose.ui.graphics.SolidColor) {
        val c = if (pressed) (pressedBg as? androidx.compose.ui.graphics.SolidColor)?.value ?: bg.value else bg.value
        Box(modifier.matte(c, radius, if (pressed) lift / 3 else lift).clip(shape).then(tap)) { content() }
    } else Box(modifier.clip(shape).background(if (pressed) pressedBg else bg).then(tap)) { content() }
}
