# hapi-fhir-jpaserver-docker-test

[HAPI FHIR JPA Server](https://github.com/hapifhir/hapi-fhir-jpaserver-starter) を Docker で動かし、設定やデータベースへの永続化、IG (Implementation Guide) のインストールなどを試した記録です。手順と結果を記事にまとめ、使用したファイルも一緒に置いています。

イメージは `hapiproject/hapi:v9.0.0-1` を使っています。

![HAPI FHIR JPA Server のホーム画面](images/home_page.png)

## 必要なもの

- Docker と Docker Compose
- JDK 17 以上と Maven (記事 04、11 のインターセプタなどをビルドする場合のみ)
- Claude Code (記事 09、10 で AI から操作する場合のみ)
- Node.js (記事 10 で正解と比べる場合のみ)

## 試してみる

PostgreSQL と一緒に起動する例です。コマンドはリポジトリのルートで実行してください。

```bash
docker compose -f compose/compose.postgres.yml up -d
docker logs -f fhir
```

ログに `Started Application` と表示されたら準備完了です。起動には数分かかることがあります。ブラウザで <http://localhost:8080> を開くか、以下のように `Patient` リソースを登録してみてください。

```bash
curl -X POST \
    -d @resources/02-patient-example-no-refs.json \
    -H 'Content-Type: application/fhir+json' \
    'http://localhost:8080/fhir/Patient'
```

終わったらコンテナを削除します。登録したデータは `data/` に残ります。

```bash
docker compose -f compose/compose.postgres.yml down
```

## 記事

| 記事 | 使用する Compose ファイル (`compose/`) |
| --- | --- |
| [01. HAPI FHIR JPA サーバーを Docker で動かしてみた](docs/01.quick-start.md) | なし (`docker run`) |
| [02. HAPI FHIR JPA サーバーの設定](docs/02.configuration.md) | なし (`docker run`) |
| [03. Docker Compose で HAPI JPA Server と DB を一緒に起動する](docs/03.compose-with-db.md) | `compose.postgres.yml` |
| [04. カスタムのインターセプタを HAPI JPA Server に組み込む](docs/04.interceptor.md) | `compose.custom-interceptor.yml` |
| [05. IG をインストールする](docs/05.implementation-guides.md) | `compose.ig-ips.yml`<br>`compose.ig-ips-1.1.0.yml`<br>`compose.ig-jp-core-1.1.2.yml` |
| [06. HAPI JPA Server の CapabilityStatement を見てみる](docs/06.capability-statements.md) | `compose.ig-jp-core-1.1.2.yml` |
| [07. HAPI JPA Server で SVCM 準拠の Terminology サーバーを立ち上げてみる](docs/07.svcm-terminology-server.md) | `compose.ig-svcm.yml` |
| [08. Subscription で検査結果の異常値を通知する](docs/08.subscription.md) | `compose.subscription.yml` |
| [09. HAPI JPA Server を MCP サーバーとして使い、AI から FHIR のデータを操作する](docs/09.mcp-server.md) | `compose.mcp.yml` |
| [10. AI に複数の患者をまとめて調べてもらい、正解と比べる](docs/10.mcp-cohort-analysis.md) | `compose.mcp.yml` |
| [11. SMART on FHIR で HAPI JPA Server に認証を付け、患者が自分のデータだけを見られるようにする](docs/11.smart-on-fhir.md) | `compose.smart.yml` |

他の Compose ファイルを使うときは、以下の点に注意してください。

- どれも同じコンテナ名とポート 8080 を使うので、一つずつ起動してください。
- `compose.custom-interceptor.yml` は、先に `my-interceptors` ディレクトリで `mvn clean package` を実行しておく必要があります。
- `compose.smart.yml` は、先に `my-interceptors` と `keycloak/patient-mapper` の両方で `mvn clean package` を実行しておく必要があります。
- `compose.ig-ips.yml` は、バージョンの不一致によるエラーを説明するためのもので、起動に失敗します。動かす場合は `compose.ig-ips-1.1.0.yml` を使ってください。
- `compose.ig-jp-core-1.1.2.yml` は、先にパッケージのダウンロードが必要です。手順は[記事 05](docs/05.implementation-guides.md#パッケージのダウンロード) にあります。
- `compose.smart.yml` 以外では、認証のない MCP のエンドポイント `/mcp/messages` がデフォルトで有効です。詳しくは[記事 09](docs/09.mcp-server.md#公開する前に気をつけること) を参照してください。
- `compose.postgres.yml`、`compose.custom-interceptor.yml`、`compose.ig-svcm.yml` は、データの保存先 (`data/hapi.postgres.data`) が同じです。

## ディレクトリ構成

| ディレクトリ | 内容 |
| --- | --- |
| `docs/` | 記事 |
| `images/` | 記事で使う画像 |
| `compose/` | Compose ファイル |
| `configs/` | HAPI FHIR JPA Server の設定ファイルと、MCP クライアントの接続設定 (記事 09、10) |
| `resources/` | サーバーに登録するリソース |
| `results/` | サーバーから返ってきた結果 |
| `my-interceptors/` | カスタムインターセプタの Maven プロジェクト (記事 04、11) |
| `notification-receiver/` | 通知を受け取って画面に表示するサーバー (記事 08) |
| `potassium-demo/` | 架空の患者データの生成と、AI の回答の採点に使うスクリプト (記事 10) |
| `keycloak/` | Keycloak の設定と、トークンのレスポンスに患者の ID を入れる拡張 (記事 11) |
| `smart-app/` | ログインして自分の検査結果を見るアプリ (記事 11) |
| `sample_logs/` | リソースの検証中にメモリ不足で失敗したときのログ (`v7.2.0`、記事 05) |

## 記事を編集する場合

クローンした後に一度、以下のコマンドで Git フックを有効にしてください。記事をコミットするときに、`updated_at` が自動で更新されるようになります。

```bash
git config --local core.hooksPath .githooks
```
