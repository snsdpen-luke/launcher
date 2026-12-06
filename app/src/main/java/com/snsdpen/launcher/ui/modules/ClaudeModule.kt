package com.snsdpen.launcher.ui.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snsdpen.launcher.model.Face
import com.snsdpen.launcher.model.ModuleEvent
import com.snsdpen.launcher.model.ModuleScope
import com.snsdpen.launcher.model.ModuleSpec
import com.snsdpen.launcher.model.Span
import com.snsdpen.launcher.ui.GridGap
import com.snsdpen.launcher.ui.LocalPalette
import com.snsdpen.launcher.ui.openOutside

const val REF_CLAUDE = "claude"

/** Claude アプリ(Android)。Claude Code もこのアプリの中で開く */
private const val ClaudePkg = "com.anthropic.claude"
/** Claude Duet(Anthropic の別アプリ。中の名前は aibo) */
private const val DuetPkg = "com.anthropic.aibo"

/** Claude の地の色(押せる所の目印。どの配色でも白文字が読める濃さ) */
private val ClaudeOrange = Color(0xFFC96442)

/**
 * CLAUDE ページ(旧 TASK)の大きなボタン 3 つ(2026-12-06 剛さん): 左半分に主役の「Claude Code」、右半分に「Claude Duet」と「Claude」を上下に。
 * 車の中でも触るので、1 回押せば開く・文字は大きく。押している間は色が変わる
 */
val ClaudeSpec = ModuleSpec(
    kind = REF_CLAUDE,
    name = "CLAUDE",
    defaultSize = { face -> if (face == Face.COVER_WIDE) Span(26, 3) else Span(16, 4) },
    minSize = { Span(6, 2) },
    content = { ClaudeButtons(it) },
)

@Composable
private fun ClaudeButtons(scope: ModuleScope) {
    val context = LocalContext.current
    fun openCode() = openOutside(context, android.net.Uri.parse("https://claude.ai/code"))
    fun launch(pkg: String): Boolean {
        val i = context.packageManager.getLaunchIntentForPackage(pkg)
            ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED) ?: return false
        return runCatching { context.startActivity(i) }.isSuccess
    }
    fun openApp() { if (!launch(ClaudePkg)) openOutside(context, android.net.Uri.parse("https://claude.ai")) }
    fun openDuet() { launch(DuetPkg) }
    val hasDuet = androidx.compose.runtime.remember { context.packageManager.getLaunchIntentForPackage(DuetPkg) != null }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(GridGap)) {
        BigButton("Claude Code", "プロジェクトと作業", main = true, scope = scope, modifier = Modifier.weight(1f).fillMaxHeight(), onClick = ::openCode)
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(GridGap)) {
            if (hasDuet) BigButton("Claude Duet", null, main = false, scope = scope, modifier = Modifier.weight(1f).fillMaxWidth(), onClick = ::openDuet)
            BigButton("Claude", if (hasDuet) null else "チャット", main = false, scope = scope, modifier = Modifier.weight(1f).fillMaxWidth(), onClick = ::openApp)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun BigButton(title: String, sub: String?, main: Boolean, scope: ModuleScope, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val bg = when {
        main && pressed -> ClaudeOrange.copy(alpha = 0.7f)
        main -> ClaudeOrange
        pressed -> p.fg.copy(alpha = 0.22f)
        else -> p.fg.copy(alpha = 0.09f)
    }
    val ink = if (main) Color.White else p.fg
    val tap = if (scope.editMode) Modifier else Modifier.combinedClickable(
        interactionSource = source, indication = null,
        onClick = onClick, onLongClick = { scope.emit(ModuleEvent.EnterEdit) },
    )
    Box(modifier.background(bg).then(tap).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
        Column {
            Text(title, color = ink, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (sub != null && scope.span.h >= 3) Text(sub, color = ink.copy(alpha = 0.8f), fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1)
        }
    }
}
