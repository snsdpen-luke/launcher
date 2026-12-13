package dev.snsdpen.updater;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * 更新の画面。開くとすぐ最新版を確かめ、あればそのままダウンロードしてインストールする。
 *
 * 使い方：startActivity(new Intent(context, UpdateActivity.class)) だけ。
 * 行き先はアプリの AndroidManifest の application に書く：
 *   meta-data updater.url … 鍵つきの Trinity の URL（git に入れず local.properties から渡す）
 *   meta-data updater.id  … Trinity に置く時の名前（例：launcher）
 * 外部のライブラリは使わない（Compose・Capacitor・素の Android のどれにも入れられるように）。
 */
public class UpdateActivity extends Activity {
    static final String PREFS = "updater";
    static UpdateActivity current;

    private TextView status;
    private ProgressBar bar;
    private Button action;
    private boolean busy, waitingPermission;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        current = this;
        int pad = dp(24);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView now = text(16);
        now.setText(getApplicationInfo().loadLabel(getPackageManager()) + "\n現在のバージョン " + versionName());
        status = text(18);
        android.util.TypedValue c = new android.util.TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.textColorPrimary, c, true)) status.setTextColor(getColorStateList(c.resourceId));
        status.setPadding(0, dp(28), 0, dp(20));
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        action = new Button(this);
        action.setAllCaps(false);
        action.setTextSize(16);
        Button close = new Button(this, null, android.R.attr.borderlessButtonStyle);
        close.setAllCaps(false);
        close.setText("閉じる");
        close.setOnClickListener(v -> finish());
        col.addView(now);
        col.addView(status);
        col.addView(bar, new LinearLayout.LayoutParams(dp(260), ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(action, new LinearLayout.LayoutParams(dp(260), ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(close);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.addView(col, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(pad, pad + in.getSystemWindowInsetTop(), pad, pad + in.getSystemWindowInsetBottom());
            return in;
        });
        setContentView(root);
        start();
    }

    @Override protected void onResume() {
        super.onResume();
        // 「許可」の設定画面から戻ってきたら、そのまま続ける
        if (waitingPermission && canInstall()) { waitingPermission = false; start(); }
    }

    @Override protected void onStop() {
        super.onStop();
        // 用が済んだ画面を残さない（ランチャーでは、ホームに戻ったときにこの画面が出てしまう）
        if (!busy && !waitingPermission && !isFinishing()) finish();
    }

    @Override protected void onDestroy() {
        if (current == this) current = null;
        super.onDestroy();
    }

    // ---- 流れ ----

    private void start() {
        if (busy) return;
        busy = true;
        working("最新版を確認しています", -1);
        new Thread(this::run, "updater").start();
    }

    private void run() {
        File apk = new File(getCacheDir(), "update.apk");
        try {
            String base = meta("updater.url").replaceAll("/+$", ""), id = meta("updater.id");
            if (!base.startsWith("http") || id.isEmpty()) { stop("更新元が設定されていません", null); return; }
            JSONObject latest;
            try {
                latest = new JSONObject(readText(base + "/app/" + id + ".json"));
            } catch (IOException e) {
                stop("確認できませんでした。\nTailscaleがオンか、Macが起動しているかを確認してください。", "もう一度確認");
                return;
            }
            long code = latest.getLong("versionCode");
            String name = latest.getString("versionName");
            if (code <= versionCode()) { stop("最新版です", "もう一度確認"); return; }
            if (!canInstall()) {
                runOnUiThread(() -> {
                    waitingPermission = true;
                    stop("バージョン " + name + " があります。\n次の画面で、このアプリからのインストールを許可してください。", "許可の画面を開く");
                });
                return;
            }
            try {
                download(base + "/app/" + id + ".apk", apk, latest.getLong("size"), name);
            } catch (IOException e) {
                stop("ダウンロードできませんでした。\n通信を確認して、もう一度お試しください。", "もう一度試す");
                return;
            }
            if (!sha256(apk).equalsIgnoreCase(latest.getString("sha256")) || !isSameApp(apk)) {
                stop("ダウンロードしたファイルが正しくありません。\n更新を中止しました。", "もう一度試す");
                return;
            }
            install(apk, name);
        } catch (Exception e) {
            stop("更新できませんでした。\n" + e.getClass().getSimpleName() + (e.getMessage() == null ? "" : "：" + e.getMessage()), "もう一度試す");
        } finally {
            apk.delete();   // セッションに書き写した後は要らない
        }
    }

    private void download(String url, File to, long size, String name) throws IOException {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[1 << 16];
            long done = 0; int n, shown = -1;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                int pct = size > 0 ? (int) Math.min(100, done * 100 / size) : 0;
                if (pct != shown) { shown = pct; working("バージョン " + name + " をダウンロードしています", pct); }
            }
        } finally { c.disconnect(); }
    }

    private void install(File apk, String name) throws IOException {
        working("インストールしています。\n終わるとアプリがいったん閉じます。", -1);
        PackageInstaller pi = getPackageManager().getPackageInstaller();
        for (PackageInstaller.SessionInfo s : pi.getMySessions()) pi.abandonSession(s.getSessionId());   // 前回の途中やめを片付ける
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(getPackageName());
        p.setSize(apk.length());
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int sid = pi.createSession(p);
        try (PackageInstaller.Session s = pi.openSession(sid)) {
            try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("base.apk", 0, apk.length())) {
                byte[] buf = new byte[1 << 16]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                s.fsync(out);
            }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("updating", name).commit();
            Intent i = new Intent(this, UpdateReceiver.class).setAction(UpdateReceiver.ACTION_RESULT);
            int f = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(this, sid, i, f).getIntentSender());
        }
    }

    /** UpdateReceiver から。成功した時はこのアプリごと終わるので、ここへはほぼ来ない */
    void onInstallStatus(int st, Intent result) {
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = result.getParcelableExtra(Intent.EXTRA_INTENT);
            working("表示された画面で「更新」を押してください", -1);
            if (confirm != null) startActivity(confirm);
            return;
        }
        if (st == PackageInstaller.STATUS_SUCCESS) { stop("更新しました", null); return; }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove("updating").apply();
        String why = result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        if (st == PackageInstaller.STATUS_FAILURE_ABORTED) stop("更新を中止しました", "もう一度試す");
        else if (st == PackageInstaller.STATUS_FAILURE_STORAGE) stop("空き容量が足りません", "もう一度試す");
        else stop("インストールできませんでした。" + (why == null ? "" : "\n" + why), "もう一度試す");
    }

    // ---- 画面 ----

    private void working(String msg, int pct) {
        runOnUiThread(() -> {
            status.setText(msg);
            bar.setVisibility(View.VISIBLE);
            bar.setIndeterminate(pct < 0);
            if (pct >= 0) bar.setProgress(pct);
            action.setVisibility(View.GONE);
        });
    }

    private void stop(String msg, String button) {
        runOnUiThread(() -> {
            busy = false;
            status.setText(msg);
            bar.setVisibility(View.GONE);
            action.setVisibility(button == null ? View.GONE : View.VISIBLE);
            action.setText(button);
            action.setOnClickListener(v -> {
                if (waitingPermission && !canInstall())
                    startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
                else { waitingPermission = false; start(); }
            });
        });
    }

    private TextView text(int sp) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(0, 1.3f);
        return t;
    }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    // ---- 下ごしらえ ----

    private boolean canInstall() { return Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls(); }

    private String meta(String key) throws PackageManager.NameNotFoundException {
        Bundle b = getPackageManager().getApplicationInfo(getPackageName(), PackageManager.GET_META_DATA).metaData;
        Object v = b == null ? null : b.get(key);
        return v == null ? "" : v.toString();
    }
    private PackageInfo me() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0); }
        catch (PackageManager.NameNotFoundException e) { throw new IllegalStateException(e); }
    }
    private static long code(PackageInfo p) { return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode; }
    private long versionCode() { return code(me()); }
    private String versionName() { return me().versionName; }

    /** 別のアプリの APK を入れようとしていないか。署名が同じかは Android がインストールの時に確かめる */
    private boolean isSameApp(File apk) {
        PackageInfo p = getPackageManager().getPackageArchiveInfo(apk.getPath(), 0);
        return p != null && getPackageName().equals(p.packageName) && code(p) > versionCode();
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        c.setUseCaches(false);
        int st = c.getResponseCode();
        if (st != 200) { c.disconnect(); throw new IOException("HTTP " + st); }
        return c;
    }
    private static String readText(String url) throws IOException {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            return o.toString("UTF-8");
        } finally { c.disconnect(); }
    }
    private static String sha256(File f) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[1 << 16]; int n;
            while ((n = in.read(buf)) > 0) d.update(buf, 0, n);
        }
        StringBuilder s = new StringBuilder();
        for (byte b : d.digest()) s.append(String.format("%02x", b));
        return s.toString();
    }
}
