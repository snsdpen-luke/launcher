package com.snsdpen.launcher.ui.modules

import com.snsdpen.launcher.ui.matte
import com.snsdpen.launcher.ui.cardFace
import com.snsdpen.launcher.ui.cardChip

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snsdpen.launcher.data.Trinity
import com.snsdpen.launcher.model.Face
import com.snsdpen.launcher.model.ModuleEvent
import com.snsdpen.launcher.model.ModuleScope
import com.snsdpen.launcher.model.ModuleSpec
import com.snsdpen.launcher.model.Span
import com.snsdpen.launcher.ui.LocalPalette
import com.snsdpen.launcher.ui.Marker
import com.snsdpen.launcher.ui.WhileResumed

const val REF_PROJECTS = "projects"

/**
 * TASK ページの主役: Claude Code のプロジェクト一覧(2026-12-02 剛さんが選んだ案)。
 * 名前を押すとその下にスレッドが 返信待ち → 作業中 → 未着手 の順で開く(完了は件数だけ)。スレッドを押すと Claude アプリでそのスレッドへ。
 * WebView ではなく自前で描く(グリッドの長押し・ドラッグと指を取り合わない。WORK の部品と見た目を揃える)。
 * 見出しの「秘書」で Trinity の画面を上に重ねて開く。
 * 2026-12-06 から CLAUDE ページの下半分: 行は 1.5 マス、文字はひと回り大きく
 */
val ProjectsSpec = ModuleSpec(
    kind = REF_PROJECTS,
    name = "PROJECTS",
    defaultSize = { face -> if (face == Face.COVER_WIDE) Span(26, 13) else Span(16, 22) },
    minSize = { Span(6, 4) },
    content = { ProjectsModule(it) },
)

private val HeaderH = 34.dp
private val WaitOrange = com.snsdpen.launcher.ui.NotifOrange
private val Lanes = listOf("wait" to "返信待ち", "doing" to "作業中", "todo" to "未着手")

/** 開いているプロジェクト。ページを行き来しても閉じないよう、部品の外に置く */
private object Opened { var ids by mutableStateOf(emptySet<String>()) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectsModule(scope: ModuleScope) {
    val p = LocalPalette.current
    val data by Trinity.boards.collectAsState()
    // ページに来たとき・ホームに戻ったときに取り直し、表示中は 5 分ごと
    WhileResumed(com.snsdpen.launcher.ui.LocalRefreshTick.current) {
        while (true) { Trinity.refreshBoards(); kotlinx.coroutines.delay(5 * 60_000L) }
    }
    val edit = scope.editMode
    // CLAUDE の配色では、角の丸い半透明の白い板に載せ、返信待ちは Claude の色
    val Wait = if (p.cards) p.accent else WaitOrange
    val panel = if (p.cards) Modifier
        .padding(top = 8.dp)
        .matte(p.cardFace, 14.dp, 6.dp)   // マットな板(濃淡 + 落ち影)
        .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
        .padding(horizontal = 6.dp, vertical = 4.dp) else Modifier
    // スレッドの行(開いたとき)の高さ。プロジェクトの行は下で、全部が収まる高さに詰める
    val rowH = (scope.cell + com.snsdpen.launcher.ui.GridGap) * 1.25f
    fun tap(m: Modifier, onClick: () -> Unit) = if (edit) m else m.combinedClickable(
        interactionSource = MutableInteractionSource(), indication = null,
        onClick = onClick, onLongClick = { scope.emit(ModuleEvent.EnterEdit) })

    Column(Modifier.fillMaxSize().then(panel)) {
        Row(Modifier.fillMaxWidth().height(HeaderH).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (p.cards) Box(Modifier.size(8.dp).background(p.accent, androidx.compose.foundation.shape.CircleShape)) else Marker(p.fg)
            Spacer(Modifier.width(10.dp))
            // The heading yields first: chips keep their full width, the heading ellipsizes on narrow panels
            Text("プロジェクト", color = p.fg, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (data.at != 0L && data.error != null) Text("Mac に届きません", color = p.fgDim, fontSize = 13.sp, modifier = Modifier.padding(end = 6.dp))
            // 2026-12-06 剛さん「新しいセッションを作る所を、プロジェクトの枠の中に」「新規プロジェクトのボタンも」「秘書のリンクは消してよい」
            // → 新規セッション = claude.ai/code、新規プロジェクト = プロジェクトの一覧(claude.ai/code/projects。作るボタンはその画面にある)。どちらも Claude アプリで開く
            if (!edit) {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                @Composable fun chip(label: String, bg: Color, ink: Color, url: String) = Text(
                    label, color = ink, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, softWrap = false,
                    modifier = tap(Modifier.padding(end = 6.dp).background(bg, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))) {
                        com.snsdpen.launcher.ui.openOutside(ctx, android.net.Uri.parse(url))
                    }.padding(horizontal = 9.dp, vertical = 4.dp),
                )
                chip("＋ セッション", p.accent, Color.White, "https://claude.ai/code")
                chip("＋ プロジェクト", if (p.cards) p.cardChip else p.fg.copy(alpha = 0.12f), p.fg, "https://claude.ai/code/projects")
            }
        }
        if (!Trinity.enabled) { Note("Trinity が未設定です", p.fgDim); return@Column }
        if (data.at == 0L) { Note(if (data.error != null) "Mac に届きません（Tailscale がオンか確かめてください）" else "読み込み中…", p.fgDim); return@Column }
        if (data.boards.isEmpty()) { Note("表示できるプロジェクトがありません", p.fgDim); return@Column }

        // 2026-12-06 剛さん「一覧の文字をもう少し小さく、全部ひとつに収まるように」
        // → 閉じている間は、行の高さを「使える高さ ÷ 件数」まで詰める(下限 20dp、上限は 0.85 マス分)。開けば今まで通り送れる
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val fitH = (maxHeight / data.boards.size).coerceIn(20.dp, maxOf(20.dp, (scope.cell + com.snsdpen.launcher.ui.GridGap) * 0.85f))   // cap < 20dp is possible on small cells: never pass an empty range
        // 2026-12-07 剛さん「開いた時のメイン画面を有効活用したい。メイン専用で」
        // → 右側の大きな枠(SIDE)では、全プロジェクトの「返信待ち」を上にまとめて出す(開かなくても、何に返事が要るか一目で分かる)。その下が一覧
        val big = scope.face == Face.SIDE
        val ctx = androidx.compose.ui.platform.LocalContext.current
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = !edit)) {
            if (big) {
                val waits = data.boards.flatMap { b -> b.threads.filter { it.lane == "wait" }.map { b to it } }.sortedBy { it.second.last }
                Text(if (waits.isEmpty()) "返信待ちはありません" else "返信待ち ${waits.size}", color = if (waits.isEmpty()) p.fgDim else Wait, fontSize = 14.sp,
                    modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 4.dp))
                waits.forEach { (b, t) ->
                    Row(
                        tap(Modifier.fillMaxWidth().heightIn(min = rowH).height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(start = 8.dp, end = 8.dp)) {
                            com.snsdpen.launcher.ui.openOutside(ctx, android.net.Uri.parse("${b.url}?thread=${android.net.Uri.encode(t.id)}"))
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(4.dp).fillMaxHeight().padding(vertical = 4.dp).background(Wait))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text(t.title.ifBlank { "（題なし）" }, color = p.fg, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(b.name + if (t.ask.isNotBlank()) "  ·  " + t.ask else "", color = p.fgDim, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text("›", color = p.fgDim, fontSize = 15.sp, modifier = Modifier.padding(start = 10.dp))
                    }
                }
                Text("すべてのプロジェクト", color = p.fgDim, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 2.dp))
            }
            data.boards.forEach { b ->
                val open = b.id in Opened.ids
                val w = b.threads.count { it.lane == "wait" }
                val d = b.threads.count { it.lane == "doing" }
                Row(
                    tap(Modifier.fillMaxWidth().height(if (big) scope.cell + com.snsdpen.launcher.ui.GridGap else fitH).padding(start = 8.dp, end = 8.dp)) {
                        Opened.ids = if (open) Opened.ids - b.id else Opened.ids + b.id
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(b.name, color = p.fg, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (w > 0) Text("返信待ち $w", color = Wait, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp))
                    else if (d > 0) Text("作業中 $d", color = p.fgDim, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp))
                    Text("›", color = p.fgDim, fontSize = 15.sp, lineHeight = 16.sp, modifier = Modifier.padding(start = 10.dp).rotate(if (open) 90f else 0f))
                }
                if (open) Threads(b, scope, rowH, ::tap)
            }
        }
        }
    }
}

@Composable
private fun Note(text: String, color: Color) =
    Text(text, color = color, fontSize = 15.sp, modifier = Modifier.padding(start = 26.dp, top = 8.dp))

@Composable
private fun Threads(b: Trinity.Board, scope: ModuleScope, rowH: androidx.compose.ui.unit.Dp, tap: (Modifier, () -> Unit) -> Modifier) {
    val p = LocalPalette.current
    val Wait = if (p.cards) p.accent else WaitOrange
    val context = androidx.compose.ui.platform.LocalContext.current
    // Claude アプリがあればブラウザを通さずそこで開く(TASK の Trinity 画面のリンクと同じ)
    fun open(u: String) = com.snsdpen.launcher.ui.openOutside(context, android.net.Uri.parse(u))
    val sorted = b.threads.sortedByDescending { it.last }
    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, bottom = 6.dp)) {
        Lanes.forEach { (lane, label) ->
            val list = sorted.filter { (if (it.lane in setOf("wait", "doing", "todo", "done")) it.lane else "todo") == lane }
            if (list.isEmpty()) return@forEach
            Text("$label ${list.size}", color = if (lane == "wait") Wait else p.fgDim, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
            list.forEach { t ->
                Row(
                    tap(Modifier.fillMaxWidth().heightIn(min = rowH).height(androidx.compose.foundation.layout.IntrinsicSize.Min)) { open("${b.url}?thread=${android.net.Uri.encode(t.id)}") },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(4.dp).fillMaxHeight().padding(vertical = 4.dp).background(if (lane == "wait") Wait else p.fgDim.copy(alpha = 0.5f)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text(t.title.ifBlank { "（題なし）" }, color = p.fg, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (lane == "wait" && t.ask.isNotBlank())
                            Text(t.ask, color = p.fgDim, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        val done = b.threads.count { it.lane == "done" }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (done > 0) Text("完了 $done", color = p.fgDim, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            if (b.url.isNotBlank()) Text(
                "プロジェクトを開く", color = p.fg, fontSize = 15.sp,
                modifier = tap(Modifier, { open(b.url) }).padding(vertical = 12.dp, horizontal = 8.dp),
            )
        }
    }
}
