# updater — 全アプリ共通の「更新」

アプリの「更新」ボタンが開く画面。最新版を確かめ、あればダウンロードしてインストールまで進む。
**正本は `trinity/updater`。** 各アプリの `updater/` は写しなので直さない。直したら `trinity/tools/sync-updater.sh <アプリのGradleのルート>…` で配る。

## 新しいアプリに入れる

1. `trinity/tools/sync-updater.sh <アプリ>` で写し、`settings.gradle` に `include(":updater")`、app の dependencies に `implementation(project(":updater"))`
   （ルートの `plugins {}` で版を決めている形なら `com.android.library` も `apply false` で足す）
2. `local.properties`（git に入れない）に `trinity.url`（鍵つきの URL）を書き、`manifestPlaceholders["trinityUrl"]` に渡す
3. AndroidManifest の `<application>` に
   `<meta-data android:name="updater.url" android:value="${trinityUrl}" />` と
   `<meta-data android:name="updater.id" android:value="アプリの名前（英小文字）" />`
4. 設定の「更新」ボタンから `startActivity(Intent(context, UpdateActivity::class.java))`

## 新しい版を配る

`versionCode` を必ず上げてビルドし、`trinity/tools/publish-app.sh <id> <名前> <apk>` で Mac の Trinity に置く。
署名の鍵が違う・`versionCode` が上がっていないときは、置かずに止まる。

## しくみ

- `GET <Trinity の URL>/app/<id>.json` … versionCode・versionName・size・sha256。`/app/<id>.apk` … 本体
- 落とした後に SHA-256 とパッケージ名を確かめる。署名が同じかは Android が確かめる
- 最初の1回だけ「このアプリからのインストールを許可」が要る。2回目からは、Android の確認画面は省かれる（出る機種もあるので、出たら「更新」を押す）
- Google の開発者確認（2027年に全世界へ広がる予定）が始まると、登録していないアプリの更新は止まる。
  対策は、スマホの設定で「高度な手順」を一度だけ済ませて無期限に許可するか、無料の限定配布アカウント（50台まで・本人確認なし）に登録するか
  https://developer.android.com/developer-verification/guides/faq
