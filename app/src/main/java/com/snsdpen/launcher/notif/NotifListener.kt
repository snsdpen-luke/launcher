package com.snsdpen.launcher.notif

import android.app.Notification
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 通知の件数をパッケージごとに配る(ステータスバーを隠した代わり)。
 * 常駐通知とグループのまとめは数えない。
 */
/** 通知 1 件の中身(タイルに出す用) */
data class NotifInfo(val title: String, val text: String, val icon: androidx.compose.ui.graphics.ImageBitmap?, val ongoing: Boolean)

/** Claude Duet の通知 1 件(CLAUDE ページに並べる)。押すと [open] でその会話へ */
data class DuetItem(val key: String, val title: String, val text: String, val time: Long, val open: android.app.PendingIntent?)

class NotifListener : NotificationListenerService() {
    override fun onListenerConnected() { _connected.value = true; publish() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) { runCatching { publish() } }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { runCatching { publish() } }
    override fun onListenerDisconnected() {
        _connected.value = false
        _counts.value = emptyMap()
        // 切れたらすぐ繋ぎ直しを頼む(放っておくと、次にホームへ戻るまで通知が届かない)
        runCatching { requestRebind(android.content.ComponentName(this, NotifListener::class.java)) }
    }

    private fun publish() {
        val active = runCatching { activeNotifications }.getOrNull().orEmpty()
        val counts = HashMap<String, Int>()
        for (n in active) {
            if (n.isOngoing) continue
            val flags = n.notification.flags
            if (flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            counts[n.packageName] = (counts[n.packageName] ?: 0) + 1
        }
        _counts.value = counts
        // 本文も配る(タイルに出す用)。常駐通知も含める(ナビの案内は常駐)。大きいアイコンは案内系だけ読む
        // グループのまとめ(「新着 2 件」など)は本文が無いので、同じアプリに個別の通知があればそちらを優先する
        // (2026-12-07 剛さん「Google チャットのプレビューが Chat のタイルに出なくなった」)
        val infos = HashMap<String, NotifInfo>()
        val isSummary = { n: StatusBarNotification -> n.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 }
        for (n in active.sortedWith(compareBy<StatusBarNotification> { isSummary(it) }.thenByDescending { it.postTime })) {
            if (infos.containsKey(n.packageName)) continue
            val ex = n.notification.extras
            // グループの会話は会話名を見出しに、本文に送り手を付ける。1 対 1 は送り手が見出し
            val convo = ex?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.takeIf { it.isNotBlank() }
            val title = convo ?: ex?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = bodyOf(n.notification, withSender = convo != null)
            if (title.isBlank() && text.isBlank()) continue
            val icon = if (n.packageName in IconPackages) runCatching {
                n.notification.getLargeIcon()?.loadDrawable(this)?.toBitmap(96, 96)?.asImageBitmap()
            }.getOrNull() else null
            infos[n.packageName] = NotifInfo(title, text, icon, n.isOngoing)
        }
        _latest.value = infos
        // Claude Duet の通知は全部(新しい順)。常駐の「作業中」は本文だけ別に
        val duet = active.filter { it.packageName == DUET_PKG && !it.isOngoing && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            .sortedByDescending { it.postTime }
            .mapNotNull { n ->
                val ex = n.notification.extras
                val title = ex?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val text = (ex?.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex?.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
                if (title.isBlank() && text.isBlank()) null else DuetItem(n.key, title, text, n.postTime, n.notification.contentIntent)
            }
        _duet.value = duet
        // 最新の 1 件は、通知を消した後も残す(2026-12-06 剛さん「返信待ちというより、Claude からの最新のメッセージを見せて」)。開く先(PendingIntent)は残せない
        duet.firstOrNull()?.let { d ->
            val cur = _duetLast.value
            if (cur == null || d.time >= cur.time && (d.title != cur.title || d.text != cur.text || d.time != cur.time)) {
                _duetLast.value = d.copy(open = null)
                getSharedPreferences(DUET_PREFS, MODE_PRIVATE).edit().putString("title", d.title).putString("text", d.text).putLong("time", d.time).apply()
            }
        }
        _duetActivity.value = active.firstOrNull { it.packageName == DUET_PKG && it.isOngoing }?.notification?.extras?.let { ex ->
            listOfNotNull(ex.getCharSequence(Notification.EXTRA_TITLE), ex.getCharSequence(Notification.EXTRA_TEXT)).joinToString(" · ")
        }?.ifBlank { null }
        android.util.Log.d("NotifListener", "active=${active.size} counted=${counts.values.sum()} $counts")
    }

    companion object {
        /**
         * 通知の本文。メッセージ系(Google チャットなど)は EXTRA_TEXT が空のことがあるので、
         * 最後のメッセージ → 長い本文 → 本文 → 補足 の順に探す
         */
        private fun bodyOf(n: Notification, withSender: Boolean): String {
            val ex = n.extras ?: return ""
            val last = runCatching {
                @Suppress("DEPRECATION")
                val arr = ex.getParcelableArray(Notification.EXTRA_MESSAGES)
                (arr?.lastOrNull() as? android.os.Bundle)?.let { b ->
                    val who = b.getCharSequence("sender")?.toString().orEmpty()
                    val t = b.getCharSequence("text")?.toString().orEmpty()
                    if (t.isBlank()) null else if (!withSender || who.isBlank()) t else "$who: $t"
                }
            }.getOrNull()
            return (last
                ?: ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf { it.isNotBlank() }
                ?: ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }
                ?: ex.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()).orEmpty()
        }
        private val _connected = MutableStateFlow(false)
        /** 通知の読み取りが今つながっているか */
        val connected: StateFlow<Boolean> = _connected
        /** 通知の大きいアイコンまで読むパッケージ(ナビの矢印など) */
        private val IconPackages = setOf("com.google.android.apps.maps")
        private val _latest = MutableStateFlow<Map<String, NotifInfo>>(emptyMap())
        /** package → 最新の通知の本文 */
        val latest: StateFlow<Map<String, NotifInfo>> = _latest
        private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
        const val DUET_PKG = "com.anthropic.aibo"
        private val _duet = MutableStateFlow<List<DuetItem>>(emptyList())
        /** Claude Duet の通知(返信待ちなど)。新しい順 */
        val duet: StateFlow<List<DuetItem>> = _duet
        private const val DUET_PREFS = "duet_last"
        private val _duetLast = MutableStateFlow<DuetItem?>(null)
        /** Claude Duet の最新のメッセージ(通知を消した後も残る。端末の中だけに保存) */
        val duetLast: StateFlow<DuetItem?> = _duetLast
        /** 保存してある最新のメッセージを読む(起動直後、通知がまだ来ていない時用) */
        fun loadDuetLast(context: Context) {
            if (_duetLast.value != null) return
            val sp = context.getSharedPreferences(DUET_PREFS, Context.MODE_PRIVATE)
            val t = sp.getLong("time", 0L); if (t == 0L) return
            _duetLast.value = DuetItem("last", sp.getString("title", "").orEmpty(), sp.getString("text", "").orEmpty(), t, null)
        }
        private val _duetActivity = MutableStateFlow<String?>(null)
        /** Claude Duet の常駐通知(作業中の表示)。無ければ null */
        val duetActivity: StateFlow<String?> = _duetActivity
        /** package → 件数 */
        val counts: StateFlow<Map<String, Int>> = _counts

        fun isEnabled(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        /**
         * 繋ぎ直しを頼む。強制終了やクラッシュの後は OS が勝手に再接続しないので、復帰のたびに呼ぶ。
         * 許可が無ければ何もしない。
         */
        fun ensureBound(context: Context) {
            if (!isEnabled(context)) return
            runCatching { requestRebind(android.content.ComponentName(context, NotifListener::class.java)) }
        }

        /** 「通知へのアクセス」の設定画面を開く */
        fun openSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            runCatching { context.startActivity(intent) }
        }
    }
}
