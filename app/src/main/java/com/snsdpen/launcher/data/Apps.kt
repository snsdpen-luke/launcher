package com.snsdpen.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class AppEntry(
    val label: String,
    val packageName: String,
    val activityName: String,
    val category: Int,
)

private const val HOME_ACTIVITY = "com.snsdpen.launcher.MainActivity"

/** 自分のホーム入口。コンポーネント単位で除外する(パッケージごと除外すると将来の分割パネル入口も消える) */

fun loadLaunchableApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map {
            AppEntry(
                label = it.loadLabel(pm).toString(),
                packageName = it.activityInfo.packageName,
                activityName = it.activityInfo.name,
                category = it.activityInfo.applicationInfo.category,
            )
        }
        .filter { !(it.packageName == context.packageName && it.activityName == HOME_ACTIVITY) }
        .sortedBy { it.label.lowercase() }
}

/**
 * アプリを起動する。[bounds](画面座標 px)を渡すと、その矩形の自由配置ウィンドウ(Samsung のポップアップ)で開く。
 * ホームは分割画面の相棒になれないが、自由配置ならランチャーを背景に残したまま横に窓を出せる
 */
fun launchApp(context: Context, app: AppEntry, bounds: android.graphics.Rect? = null) {
    val intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setClassName(app.packageName, app.activityName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    runCatching {
        if (bounds != null && !bounds.isEmpty) {
            val opts = android.app.ActivityOptions.makeBasic().apply { launchBounds = bounds }
            context.startActivity(intent, opts.toBundle())
        } else context.startActivity(intent)
    }
}

/** アプリアイコンのメモリキャッシュ */
/**
 * アイコンを角の丸い四角に描く(2026-12-06 剛さん「丸すぎて丸に見える。もう少し角を」)。
 * アダプティブアイコンは背景と前景を重ね、見える範囲(108 のうち中央 72)を角丸四角で切り抜く。それ以外はそのまま
 */
private fun squareIcon(d: android.graphics.drawable.Drawable, px: Int): android.graphics.Bitmap {
    if (d !is android.graphics.drawable.AdaptiveIconDrawable) return d.toBitmap(px, px)
    val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val r = px * IconCorner
    val path = android.graphics.Path().apply { addRoundRect(0f, 0f, px.toFloat(), px.toFloat(), r, r, android.graphics.Path.Direction.CW) }
    c.clipPath(path)
    val pad = px / 4   // 108 のうち 72 が見える → 両側に 1/4 ずつはみ出させる
    for (layer in listOf(d.background, d.foreground)) {
        layer ?: continue
        layer.setBounds(-pad, -pad, px + pad, px + pad)
        layer.draw(c)
    }
    return bmp
}

/** アイコンの角の半径(一辺に対する割合)。0.5 で丸 */
const val IconCorner = 0.22f

object IconCache {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    fun get(context: Context, app: AppEntry): ImageBitmap? {
        val key = "${app.packageName}/${app.activityName}"
        cache[key]?.let { return it }
        return runCatching {
            squareIcon(context.packageManager.getActivityIcon(ComponentName(app.packageName, app.activityName)), 128)
                .asImageBitmap()
        }.getOrNull()?.also { cache[key] = it }
    }
}

/** アイコン(非同期ロード + キャッシュ)。ロード中は空 */
@Composable
fun AppIcon(app: AppEntry, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, app) {
        value = withContext(Dispatchers.IO) { IconCache.get(context, app) }
    }
    val bmp = bitmap
    // 配色が「アイコンはモノクロ」なら彩度を落とす(色は差し色だけに残す演出)
    val mono = com.snsdpen.launcher.ui.LocalPalette.current.monoIcons
    val filter = if (mono) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = app.label, modifier = modifier.size(size), colorFilter = filter)
    } else {
        Box(modifier.size(size))
    }
}

/** URL を既定のブラウザ等で開く(スキームが無ければ https:// を補う) */
fun openLink(context: Context, url: String) {
    val full = if (url.contains("://")) url else "https://$url"
    val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(full))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/** 表示用のドメイン(www. を落とす)。解釈できなければ URL のまま */
fun domainOf(url: String): String {
    val full = if (url.contains("://")) url else "https://$url"
    return runCatching { android.net.Uri.parse(full).host }.getOrNull()
        ?.removePrefix("www.")?.ifBlank { null } ?: url
}

/** カレンダーアプリを開く。Google カレンダー → 端末既定 → 日付ビューの順に試す */
fun openCalendarApp(context: Context) {
    val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
    val candidates = listOfNotNull(
        context.packageManager.getLaunchIntentForPackage("com.google.android.calendar"),
        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR),
        Intent(Intent.ACTION_VIEW, android.net.Uri.parse("content://com.android.calendar/time")),
    )
    for (intent in candidates) {
        if (runCatching { context.startActivity(intent.addFlags(flags)); true }.getOrDefault(false)) return
    }
}

/**
 * リンクを開く専用のアプリ(Classroom・ドキュメント・YouTube など)のアイコン。ブラウザしか無ければ null(鎖の印のまま)。
 * ブラウザは「どこにも無いアドレスでも開ける物」として見分ける。結果はリンクごとに覚える
 */
object LinkAppIcon {
    private val cache = ConcurrentHashMap<String, java.util.Optional<ImageBitmap>>()

    fun get(context: Context, url: String): ImageBitmap? {
        cache[url]?.let { return it.orElse(null) }
        val icon = runCatching { load(context, url) }.getOrNull()
        cache[url] = java.util.Optional.ofNullable(icon)
        return icon
    }

    private fun load(context: Context, url: String): ImageBitmap? {
        val pm = context.packageManager
        fun handlers(u: String) = pm.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u)).addCategory(Intent.CATEGORY_BROWSABLE),
            android.content.pm.PackageManager.MATCH_ALL,
        )
        val browsers = handlers("https://example.invalid/").map { it.activityInfo.packageName }.toSet()
        val full = if (url.contains("://")) url else "https://$url"
        val app = handlers(full).firstOrNull { it.activityInfo.packageName !in browsers } ?: return null
        return app.activityInfo.applicationInfo.loadIcon(pm).toBitmap(128, 128).asImageBitmap()
    }
}
