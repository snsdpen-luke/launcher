#!/bin/zsh
# ランチャーをビルドし、Trinity の配信場所に置く。スマホは Tailscale 越しに
#   <Trinity の URL>/launcher   を開いてダウンロード → 更新
# (外出先で USB も家の Wi-Fi も無いとき用。2026-12-06 剛さん)
# 署名はこの Mac のデバッグ鍵(~/.android/debug.keystore)。スマホに入っているものと同じなので上書きできる
set -e
cd "$(dirname "$0")/.."
export JAVA_HOME=$(/usr/libexec/java_home -v 19)
~/gradle/gradle-8.13/bin/gradle -p . assembleDebug -q
ver=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
dst="${TRINITY_DATA:-$HOME/Library/Application Support/Trinity}"
cp app/build/outputs/apk/debug/app-debug.apk "$dst/launcher.apk.tmp"
mv "$dst/launcher.apk.tmp" "$dst/launcher.apk"
echo "$ver" > "$dst/launcher.version"
echo "置いた: launcher $ver → $dst/launcher.apk"

# スマホへ直接送る(Tailscale のファイル送信)。スマホに通知が出て、開くと更新できる。
# 引数に --no-send を付けると置くだけ
if [ "$1" != "--no-send" ]; then
  ts=$(command -v tailscale || echo /Applications/Tailscale.app/Contents/MacOS/Tailscale)
  phone="${LAUNCHER_PHONE:-z-fold8}"
  # Mac の Tailscale アプリはファイルを直接読めない(サンドボックス)ので、標準入力から渡す。スマホが眠っていると届くまで待つ
  "$ts" file cp --name "launcher-$ver.apk" - "$phone:" < "$dst/launcher.apk" && echo "送った: launcher-$ver.apk → $phone"
fi
