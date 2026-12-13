package dev.snsdpen.updater;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** インストールの結果と、更新が終わって新しい版で起き直したことを受け取る */
public class UpdateReceiver extends BroadcastReceiver {
    static final String ACTION_RESULT = "dev.snsdpen.updater.RESULT";

    @Override public void onReceive(Context context, Intent intent) {
        if (ACTION_RESULT.equals(intent.getAction())) {
            UpdateActivity a = UpdateActivity.current;
            if (a != null) a.onInstallStatus(
                intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE), intent);
            return;
        }
        // 画面の「更新」から入れた時だけ知らせる（Mac から入れた時は黙っている）
        SharedPreferences p = context.getSharedPreferences(UpdateActivity.PREFS, Context.MODE_PRIVATE);
        String to = p.getString("updating", null);
        if (to == null) return;
        p.edit().remove("updating").apply();
        Toast.makeText(context, "バージョン " + to + " に更新しました", Toast.LENGTH_LONG).show();
    }
}
