package com.snsdpen.launcher.ui.modules

import com.snsdpen.launcher.ui.tile
import com.snsdpen.launcher.ui.matte
import com.snsdpen.launcher.ui.drawTile
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snsdpen.launcher.data.AppIcon
import com.snsdpen.launcher.model.Face
import com.snsdpen.launcher.model.ModuleEvent
import com.snsdpen.launcher.model.ModuleScope
import com.snsdpen.launcher.model.ModuleSpec
import com.snsdpen.launcher.model.Span
import com.snsdpen.launcher.model.appKey
import com.snsdpen.launcher.ui.LocalPalette
import com.snsdpen.launcher.ui.Marker

/** アプリ 1 個を直接起動する 1 行。アイコン + 名前(別名があればそれ) */
val PanelSpec = ModuleSpec(
    kind = "panel",
    name = "APP",
    singleton = false,
    defaultSize = { face -> if (face == Face.COVER) Span(8, 2) else Span(6, 2) },
    minSize = { Span(1, 1) },
    exists = { layout, id -> layout.panels.any { it.id == id } },
    onTap = { scope, emit ->
        val def = scope.layout.panels.firstOrNull { it.id == scope.id }
        val app = def?.let { d -> scope.apps.firstOrNull { appKey(it) == d.app } }
        // メイン(開いた時)の左パネルと右側からは、右側に窓で開く。カバーは全画面
        val inPane = scope.face == com.snsdpen.launcher.model.Face.MAIN || scope.face == com.snsdpen.launcher.model.Face.SIDE || com.snsdpen.launcher.ui.POPUP_DEBUG
        if (app != null) emit(if (inPane) ModuleEvent.LaunchInPane(app) else ModuleEvent.Launch(app))
        else scope.id?.let { emit(ModuleEvent.EditPanel(it)) }
    },
    onEdit = { scope, emit -> scope.id?.let { emit(ModuleEvent.EditPanel(it)) } },
    content = { PanelModule(it) },
)

@Composable
private fun PanelModule(scope: ModuleScope) {
    val p = LocalPalette.current
    val def = scope.layout.panels.firstOrNull { it.id == scope.id } ?: return
    val app = scope.apps.firstOrNull { appKey(it) == def.app }
    val name = def.name.ifBlank { app?.label ?: def.app.substringBefore('/').substringAfterLast('.') }
    // 3 行以上の高さなら「生きたタイル」(DRIVE 用): アプリの色の板に、再生中の曲やナビの案内を埋め込む
    // 2026-12-08 剛さん「アプリのアイコンは、2 行 × 2 列以上に拡大したときに背景に色を足して、アイコンも大きく」
    // → 2〜3 列 × 2 行以上は、アプリの色の板に大きなアイコン(名前なし)。横に長い行(4 列以上)と DRIVE・WORK の大きなタイルは今のまま
    if (scope.span.w in 2..3 && scope.span.h >= 2) { IconTile(scope, app); return }
    if (scope.span.h >= 3) { BigTile(scope, app, name); return }
    // 2026-12-06 剛さん「CLAUDE ページの下に関連アプリのアイコンを並べたい。ここは名前を出さなくていい。
    // ある程度小さくすると名前が消えるように」→ CLAUDE ページで幅 4 マス以下にすると、名前なしでアイコンだけ(枠いっぱいの大きさ)
    if (scope.page == com.snsdpen.launcher.model.Page.TASK && scope.span.w <= 4) {
        val n0 = app?.let { scope.notifCounts[it.packageName] } ?: 0
        val notified = n0 > 0 || com.snsdpen.launcher.ui.BLINK_DEBUG
        val blink = com.snsdpen.launcher.ui.blinkAlpha(notified)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Box(Modifier.size(side), contentAlignment = Alignment.Center) {
                if (notified) Box(Modifier.fillMaxSize().tile(com.snsdpen.launcher.ui.NotifOrange.copy(alpha = blink)))
                if (app != null) AppIcon(app = app, size = side * 0.9f) else Marker(p.fgDim)
            }
        }
        return
    }
    // アイコンは 1 マスいっぱい(床のブロックと同じ大きさ)。名前は小さく、アイコンの縦中央に揃える
    Row(
        Modifier.fillMaxSize().padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val n0 = app?.let { scope.notifCounts[it.packageName] } ?: 0
        val notified = n0 > 0 || com.snsdpen.launcher.ui.BLINK_DEBUG
        val blink = com.snsdpen.launcher.ui.blinkAlpha(notified)
        // 未読があるときはアイコンの後ろの 1 マスがオレンジで明滅する(アイコン自体は明滅しない)
        // 2026-12-06 剛さん「アプリを 1.2 倍に」: アイコンはマスより 2 割大きく描く(配置のマスはそのまま)
        val big = scope.cell * AppScale
        Box(Modifier.size(scope.cell).wrapContentSize(unbounded = true), contentAlignment = Alignment.Center) {
            Box(Modifier.size(big), contentAlignment = Alignment.Center) {
                if (notified) Box(Modifier.fillMaxSize().tile(com.snsdpen.launcher.ui.NotifOrange.copy(alpha = blink)))
                if (app != null) AppIcon(app = app, size = big) else Marker(p.fgDim)
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            name,
            color = if (app != null) p.fg else p.fgDim,
            fontSize = 13.sp, lineHeight = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (app == null) Text("MISSING", color = p.fgDim, fontSize = 9.sp)
        val n = app?.let { scope.notifCounts[it.packageName] } ?: 0
        if (n > 0) Text("$n", color = p.accent, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
    }
}


/** アプリの色(既知の物は固定。無ければアイコンの平均色) */
private val BrandColors = mapOf(
    "com.google.android.youtube" to Color(0xFFE62117),
    "com.google.android.apps.youtube.music" to Color(0xFFE62117),
    "com.spotify.music" to Color(0xFF1DB954),
    "com.google.android.apps.maps" to Color(0xFF14919B),   // 青(#1A73E8)はダサいので青緑
)

@Composable
private fun brandColorOf(app: com.snsdpen.launcher.data.AppEntry?, fallback: Color): Color {
    if (app == null) return fallback
    BrandColors[app.packageName]?.let { return it }
    val context = androidx.compose.ui.platform.LocalContext.current
    val avg by androidx.compose.runtime.produceState<Color?>(initialValue = null, app) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val bmp = com.snsdpen.launcher.data.IconCache.get(context, app) ?: return@withContext null
            val px = bmp.toPixelMap()
            var r = 0f; var g = 0f; var b = 0f; var n = 0
            var y = 0
            while (y < px.height) {
                var x = 0
                while (x < px.width) {
                    val c = px[x, y]
                    if (c.alpha > 0.6f) { r += c.red; g += c.green; b += c.blue; n++ }
                    x += 4
                }
                y += 4
            }
            if (n == 0) null else Color(r / n, g / n, b / n)
        }
    }
    return avg ?: fallback
}

/**
 * 生きたタイル。板はアプリの色。左上にアイコンと名前、下に再生中の曲名 / アーティスト / ⏮ ⏯ ⏭、
 * 再生情報が無ければ通知の本文(ナビの案内など)。ジャケットや案内の絵は右側に敷く。板のどこを押しても開く
 */
@Composable
private fun BigTile(scope: ModuleScope, app: com.snsdpen.launcher.data.AppEntry?, name: String) {
    // 2026-12-06 剛さん「アイコンの部分を大きくして、濃い部分を分離。のっぺりした単色部分はサムネイルを乗せる場所に」
    // → 2 枚に分ける: 左は濃い色の正方形の板に大きなアイコン、右はブランド色の板(名前・曲名・ボタン)。
    //   ジャケットや通知の絵があれば右の板いっぱいに敷き、文字は下側の暗い帯の上に
    val p = LocalPalette.current
    val brand = brandColorOf(app, p.accent)
    val ink = if (brand.luminance() > 0.5f) Color(0xFF111111) else Color(0xFFFFFFFF)
    val dim = ink.copy(alpha = 0.78f)
    val media by com.snsdpen.launcher.data.MediaNow.sessions.collectAsStateWithLifecycle()
    val notes by com.snsdpen.launcher.notif.NotifListener.latest.collectAsStateWithLifecycle()
    val pkg = app?.packageName
    val now = pkg?.let { media[it] }
    val note = pkg?.let { notes[it] }
    // 通知へのアクセスが切れていると本文が出ないので、そのことをタイルに出す
    val connected by com.snsdpen.launcher.notif.NotifListener.connected.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val listening = connected || com.snsdpen.launcher.notif.NotifListener.isEnabled(ctx)
    val art = now?.art ?: note?.icon
    val breathT = androidx.compose.animation.core.rememberInfiniteTransition(label = "breath")
    val breathV by breathT.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1800), androidx.compose.animation.core.RepeatMode.Reverse), label = "b")
    val breath = if (now?.playing == true) breathV else 0f
    // 白い文字がはっきり乗るよう、ブランド色を少し深くする(グレーは混ぜない。黒い地の上で色が濁らない)
    val face = lerp(lerp(brand, Color.Black, 0.16f), Color.White, 0.05f * breath)
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(CardRadius)
    // 幅の狭い板(WORK の Chat など)は 1 枚のまま、アイコンは名前の横
    val wide = scope.span.w >= 8
    // 2026-12-06 剛さん「アイコンの周りの濃い板を消して、サムネイルをアイコンの後ろまで延ばす」
    // → 板は 1 枚。絵があればカード全体に敷き、大きなアイコンはその上の左に直接置く(囲みなし)
    Box(Modifier.fillMaxSize().matte(face, CardRadius, 8.dp).clip(shape)) {
        if (art != null) {
            androidx.compose.foundation.Image(
                bitmap = art, contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // 文字を読めるように全体を少し、下側をさらに暗く(光沢ではなく幕)
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.88f)))))
        }
        val textInk = if (art != null) Color.White else ink
        val textDim = textInk.copy(alpha = 0.94f)
        Row(Modifier.fillMaxSize()) {
            // 2026-12-06 剛さん「アイコンが大きすぎる。若干小さくして左上に寄せて」→ 高さの 46%、左上に
            if (wide) Box(Modifier.fillMaxHeight().aspectRatio(0.66f, matchHeightConstraintsFirst = true)) {
                if (app != null) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                    AppIcon(app = app, size = maxHeight * 0.46f, modifier = Modifier.padding(start = 14.dp, top = 12.dp))
                } else Marker(dim)
            }
            androidx.compose.foundation.layout.Column(Modifier.weight(1f).fillMaxHeight().padding(start = if (wide) 2.dp else 10.dp, end = if (wide) 16.dp else 10.dp, top = if (wide) 12.dp else 8.dp, bottom = if (wide) 12.dp else 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!wide && app != null) { AppIcon(app = app, size = scope.cell); Spacer(Modifier.width(8.dp)) }
                    Text(name, color = textInk, fontSize = if (wide) 20.sp else 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().padding(top = 6.dp), contentAlignment = Alignment.BottomStart) {
                    androidx.compose.foundation.layout.Column {
                        when {
                            now != null -> {
                                Text(now.title, color = textInk, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (now.artist.isNotBlank()) Text(now.artist, color = textDim, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            note != null -> {
                                // 幅の狭いタイル(WORK の Chat など)は高さも少ないので、見出しを 1 行にして本文を必ず見せる
                                // (2026-12-07 剛さん「Chat のタイルにメッセージの本文が出なくなった」)
                                if (note.title.isNotBlank()) Text(note.title, color = textInk, fontSize = if (wide) 17.sp else 14.sp, lineHeight = if (wide) 21.sp else 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = if (wide) 2 else 1, overflow = TextOverflow.Ellipsis)
                                if (note.text.isNotBlank()) Text(note.text, color = textDim, fontSize = 13.sp, lineHeight = 16.sp, maxLines = if (wide) 2 else 3, overflow = TextOverflow.Ellipsis)
                            }
                            app == null -> Text("見つかりません", color = textDim, fontSize = 13.sp)
                            !listening -> Text(
                                "通知を読めません。ここを押して通知へのアクセスを許可してください",
                                color = textInk, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                                modifier = if (!scope.editMode) Modifier.clickable { scope.emit(ModuleEvent.OpenNotifAccess) } else Modifier,
                            )
                            // 通知も再生も無いときは、文字の代わりに右上向きの矢印を小さな丸に入れて出す
                            // (2026-12-08 剛さん「タップで開く の文字がダサい」)
                            else -> OpenArrow(textInk)
                        }
                    }
                }
                if (now != null && pkg != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        MediaButton("◀◀", textInk, scope, pkg, "prev")
                        Spacer(Modifier.width(22.dp))
                        MediaButton(if (now.playing) "❚❚" else "▶", textInk, scope, pkg, "toggle")
                        Spacer(Modifier.width(22.dp))
                        MediaButton("▶▶", textInk, scope, pkg, "next")
                    }
                }
            }
        }
    }
}

/** 2×2 以上に広げたアプリ: アプリの色の板の中央に大きなアイコン。未読があれば右上にオレンジの点が明滅 */
@Composable
private fun IconTile(scope: ModuleScope, app: com.snsdpen.launcher.data.AppEntry?) {
    val p = LocalPalette.current
    val brand = brandColorOf(app, p.accent)
    val n = app?.let { scope.notifCounts[it.packageName] } ?: 0
    val notified = n > 0 || com.snsdpen.launcher.ui.BLINK_DEBUG
    val blink = com.snsdpen.launcher.ui.blinkAlpha(notified)
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().matte(lerp(brand, Color.Black, 0.12f), CardRadius, 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(maxWidth, maxHeight) * 0.62f
        if (app != null) AppIcon(app = app, size = side) else Marker(p.fgDim)
        if (notified) Box(
            Modifier.align(Alignment.TopEnd).padding(8.dp).size(12.dp)
                .background(com.snsdpen.launcher.ui.NotifOrange.copy(alpha = blink), androidx.compose.foundation.shape.CircleShape),
        )
    }
}

/** 「開く」の印: 小さな丸の中に右上向きの矢印 */
@Composable
private fun OpenArrow(ink: Color) {
    Box(Modifier.size(28.dp).background(ink.copy(alpha = 0.16f), androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(12.dp)) {
            val w = 1.8.dp.toPx()
            val cap = androidx.compose.ui.graphics.StrokeCap.Round
            drawLine(ink, androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, 0f), w, cap)
            drawLine(ink, androidx.compose.ui.geometry.Offset(size.width * 0.3f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), w, cap)
            drawLine(ink, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(size.width, size.height * 0.7f), w, cap)
        }
    }
}

/** ホームのアプリのアイコンの倍率(マスに対して) */
val AppScale = 1.0f   // 1.2 は縦に並んだアイコンが重なったので戻した(2026-12-06)

/** DRIVE のカードの角(SOFT のカードより少し控えめ) */
private val CardRadius = 14.dp
private val CardLip = 6.dp

private fun Modifier.androidx_shadow(shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.shadow(10.dp, shape, clip = false, ambientColor = Color(0x66000000), spotColor = Color(0x88000000))

/** タイル内の再生ボタン。編集中は押せない(clickable ごと外す) */
@Composable
private fun MediaButton(glyph: String, ink: Color, scope: ModuleScope, pkg: String, action: String) {
    val emit = scope.emit
    val tap = if (!scope.editMode) Modifier.clickable(
        interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
        indication = null,
    ) { emit(ModuleEvent.MediaControl(pkg, action)) } else Modifier
    Text(glyph, color = ink, fontSize = 18.sp, lineHeight = 20.sp, modifier = tap.padding(horizontal = 6.dp, vertical = 2.dp))
}


/** タイルの「拍」の状態: 各ブロックの明るさの上乗せ。BigTile が 1 つ持ち、板と絵の両方が読む */
private class TilePulse(n: Int) {
    val cur = FloatArray(n)
    val target = FloatArray(n)
    var frame by androidx.compose.runtime.mutableStateOf(0)
}

/**
 * 再生中は 0.48 秒ごとの「拍」で、ブロックの 3 割がランダムな明るさ(白寄り・黒寄り・中間)へ飛び、
 * 拍の間は滑らかに追いかける。本物の拍は音を録れないので取れない。止まれば静かに 0 へ。
 * 時間の状態はこの中に閉じる(1 秒に 20 回、表示中かつ再生中だけ)
 */
@Composable
private fun rememberTilePulse(n: Int, playing: Boolean): TilePulse {
    val pulse = androidx.compose.runtime.remember(n) { TilePulse(n) }
    com.snsdpen.launcher.ui.WhileResumed(playing, n) {
        val rnd = kotlin.random.Random(System.currentTimeMillis())
        val cur = pulse.cur; val target = pulse.target
        if (!playing) {
            while (cur.any { kotlin.math.abs(it) > 0.01f }) {
                kotlinx.coroutines.delay(50)
                for (i in 0 until n) { target[i] = 0f; cur[i] += (target[i] - cur[i]) * 0.2f }
                pulse.frame++
            }
            return@WhileResumed
        }
        var tick = 0
        while (true) {
            kotlinx.coroutines.delay(50)
            if (tick % 10 == 0) {
                for (i in 0 until n) if (rnd.nextFloat() < 0.3f) {
                    target[i] = when (rnd.nextInt(4)) { 0 -> 0.55f + rnd.nextFloat() * 0.35f; 1 -> -(0.45f + rnd.nextFloat() * 0.35f); else -> (rnd.nextFloat() - 0.5f) * 0.6f }
                } else if (rnd.nextFloat() < 0.5f) target[i] = 0f
            }
            for (i in 0 until n) cur[i] += (target[i] - cur[i]) * 0.28f
            pulse.frame++
            tick++
        }
    }
    return pulse
}

/** タイルの板をモザイクで塗る: 1 マス 1 ブロック、左上が明るく右下が暗い段階 + 1 段の揺らぎ + 拍の上乗せ */
@Composable
private fun TileMosaic(brand: Color, cols: Int, rows: Int, pulse: TilePulse, headerCols: Int = 0, headerTones: List<Color> = emptyList()) {
    val c = cols.coerceAtLeast(1); val r = rows.coerceAtLeast(1)
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        @Suppress("UNUSED_EXPRESSION") pulse.frame   // 再描画の合図
        val g = com.snsdpen.launcher.ui.GridGap.toPx()
        val cw = (size.width - g * (c - 1)) / c
        val ch = (size.height - g * (r - 1)) / r
        for (row in 0 until r) for (col in 0 until c) {
            if (row == 0 && col < headerCols && headerTones.isNotEmpty()) {
                // 見出し(アイコンと名前の下のマスだけ): 壁と同じグレー(左が明るく右が暗い + 揺らぎ)。拍は乗せない
                val t = (col.toFloat() / (headerCols - 1).coerceAtLeast(1) * 0.7f + ((com.snsdpen.launcher.ui.stableHash(col, row, 9) % 5) - 2) * 0.06f).coerceIn(0f, 1f)
                val color = lerp(headerTones.first(), headerTones.last(), t)
                drawRect(color, topLeft = androidx.compose.ui.geometry.Offset(col * (cw + g), row * (ch + g)), size = androidx.compose.ui.geometry.Size(cw, ch))
                continue
            }
            val d = (col.toFloat() / (c - 1).coerceAtLeast(1)) * 0.5f + (row.toFloat() / (r - 1).coerceAtLeast(1)) * 0.5f
            var f = 0.16f - 0.34f * d
            f += ((com.snsdpen.launcher.ui.stableHash(col, row, 5) % 5) - 2) * 0.02f
            f += pulse.cur[(row * c + col).coerceIn(0, pulse.cur.size - 1)]
            val color = if (f >= 0f) lerp(brand, Color.White, f.coerceIn(0f, 0.9f)) else lerp(brand, Color.Black, (-f).coerceIn(0f, 0.85f))
            drawRect(color, topLeft = androidx.compose.ui.geometry.Offset(col * (cw + g), row * (ch + g)), size = androidx.compose.ui.geometry.Size(cw, ch))
        }
    }
}

/**
 * 絵(サムネイル / ジャケット)をマスごとに切って描く。
 * 溝は絵を 35% で薄く描いた層(線を乗せないので交差点が濃くならない)。
 * 各マスは絵を不透明度付きで描く: 止まっている時は 100%、再生中は拍に合わせて 20%〜100% がランダムに入れ替わる。
 * 透けた分は下のブロック(ブランド色)が見える。横長の絵は 1.35 倍にして黒い帯を切る
 */
@Composable
private fun ArtMosaic(
    art: androidx.compose.ui.graphics.ImageBitmap, artCols: Int, rows: Int, colOffset: Int, totalCols: Int, pulse: TilePulse,
    modifier: Modifier = Modifier, rowOffset: Int = 0,
) {
    androidx.compose.foundation.Canvas(modifier) {
        @Suppress("UNUSED_EXPRESSION") pulse.frame
        val g = com.snsdpen.launcher.ui.GridGap.toPx()
        val cw = (size.width - g * (artCols - 1)) / artCols
        val ch = (size.height - g * (rows - 1)) / rows
        // ContentScale.Crop 相当の写像(+ 横長なら 1.35 倍)
        val iw = art.width.toFloat(); val ih = art.height.toFloat()
        val zoom = if (iw > ih * 1.3f) 1.35f else 1f
        val scale = maxOf(size.width / iw, size.height / ih) * zoom
        val srcW = size.width / scale; val srcH = size.height / scale
        val sx0 = (iw - srcW) / 2f; val sy0 = (ih - srcH) / 2f
        // 絵全体を同じ位置・同じ拡大率で描き、マスの形に切り抜く(マスごとに切り出すと丸め誤差で 1px ずれる)
        val dstW = (iw * scale).toInt().coerceAtLeast(1); val dstH = (ih * scale).toInt().coerceAtLeast(1)
        val ox = (-sx0 * scale).toInt(); val oy = (-sy0 * scale).toInt()
        fun draw(x: Float, y: Float, w: Float, h: Float, alpha: Float) {
            if (w <= 0f || h <= 0f || alpha <= 0f) return
            // 半ピクセル広げて、下のブロックの端が縁に透けないようにする
            clipRect(x - 0.5f, y - 0.5f, x + w + 0.5f, y + h + 0.5f) {
                drawImage(art, dstOffset = androidx.compose.ui.unit.IntOffset(ox, oy), dstSize = androidx.compose.ui.unit.IntSize(dstW, dstH), alpha = alpha)
            }
        }
        // 溝: 絵全体を薄く
        draw(0f, 0f, size.width, size.height, 0.35f)
        // マス: 拍で不透明度が変わる(|拍| 0 → 100%、0.8 → 20%)
        for (row in 0 until rows) for (col in 0 until artCols) {
            val f = pulse.cur[((row + rowOffset) * totalCols + colOffset + col).coerceIn(0, pulse.cur.size - 1)]
            val alpha = (1f - kotlin.math.abs(f)).coerceIn(0.2f, 1f)
            draw(col * (cw + g), row * (ch + g), cw, ch, alpha)
        }
    }
}
