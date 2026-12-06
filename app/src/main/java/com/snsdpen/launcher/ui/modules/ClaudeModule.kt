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
import com.snsdpen.launcher.ui.openOutside

const val REF_CLAUDE = "claude"

/** Claude の地の色(押せる所の目印。どの配色でも白文字が読める濃さ) */
private val ClaudeOrange = Color(0xFFC96442)

/**
 * CLAUDE ページ(旧 TASK)の上半分(2026-12-06 剛さん「Claude Duet を窓口に。とても押しやすく。返信待ちが見えるように。チャットのボタンは要らない」)。
 * 大きなオレンジの板が Claude Duet: 板を押すとアプリ、中に Duet の通知(返信待ちなど)を並べ、1 件押すとその会話へ。
 * その下の帯が Claude Code(claude.ai/code を Claude アプリで)。押している間は色が変わる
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
    fun openCode() = openOutside(context, android.net.Uri.parse("https://claude.ai/code"))

    val p = LocalPalette.current
    val codeH = (scope.cell + GridGap) * 2 - GridGap
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(GridGap)) {
        // ---- Claude Duet(主役) ----
        Pressable(scope, ::openDuet, Modifier.fillMaxWidth().weight(1f), ClaudeOrange, ClaudeOrange.copy(alpha = 0.75f)) {
            Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Claude Duet", color = Color.White, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("開く ›", color = Color.White, fontSize = 17.sp)
                }
                activity?.let { Text(it, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)) }
                Spacer(Modifier.height(8.dp))
                when {
                    !listening -> Text("通知へのアクセスを許可すると、ここに返信待ちが出ます", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
                    items.isEmpty() -> Text("返信待ちはありません", color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp)
                    else -> {
                        Text("返信待ち ${items.size}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), enabled = !scope.editMode), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items.forEach { DuetRow(it, scope, rowMin = scope.cell * 2) { openItem(it) } }
                        }
                    }
                }
            }
        }
        // ---- Claude Code ----
        Pressable(scope, ::openCode, Modifier.fillMaxWidth().height(codeH), p.fg.copy(alpha = 0.09f), p.fg.copy(alpha = 0.22f)) {
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Claude Code", color = p.fg, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("新しい作業 ›", color = p.fgDim, fontSize = 15.sp)
            }
        }
    }
}

/** Duet の通知 1 件。白い札にして、オレンジの板の上で押せる所だと分かるように */
@Composable
private fun DuetRow(item: DuetItem, scope: ModuleScope, rowMin: Dp, onClick: () -> Unit) {
    Pressable(scope, onClick, Modifier.fillMaxWidth().heightIn(min = rowMin), Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.7f)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (item.title.isNotBlank()) Text(item.title, color = Color(0xFF2B2B2B), fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.text.isNotBlank()) Text(item.text, color = Color(0xFF555555), fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Text("›", color = ClaudeOrange, fontSize = 24.sp)
        }
    }
}

/** 押している間だけ色が変わる板。編集中は押せない(長押しで編集へ) */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Pressable(scope: ModuleScope, onClick: () -> Unit, modifier: Modifier, bg: Color, pressedBg: Color, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val tap = if (scope.editMode) Modifier else Modifier.combinedClickable(
        interactionSource = source, indication = null,
        onClick = onClick, onLongClick = { scope.emit(ModuleEvent.EnterEdit) },
    )
    Box(modifier.background(if (pressed) pressedBg else bg).then(tap)) { content() }
}
