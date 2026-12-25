# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## このリポジトリについて

HAPI FHIR JPA Server の Docker イメージ (`hapiproject/hapi`) を実際に試し、その内容を `docs/` に日本語の連載記事としてまとめたリポジトリです。主な成果物は記事で、Compose ファイル、設定ファイル、リソース、実行結果は記事から引用される素材です。

## コマンド

クローンごとに一度、Git フックを設定します。

```bash
git config --local core.hooksPath .githooks
```

各シナリオはリポジトリのルートで実行します (記事中のコマンドはルートからの相対パスを使っています)。

```bash
docker compose -f compose/compose.<シナリオ>.yml up -d
docker logs -f fhir     # 「Started Application」が出たら準備完了。数分かかることがある
docker compose -f compose/compose.<シナリオ>.yml down
```

FHIR のベース URL は `http://localhost:8080/fhir` です。subscription のシナリオでは通知画面、smart のシナリオではアプリを `http://localhost:8090` で開けます。

インターセプタのビルドとテストは `my-interceptors/` で実行します。

```bash
mvn clean package                    # custom-interceptor と smart のシナリオを起動する前に必要
mvn test -Dtest=AppTest#testApp      # テストを一つだけ実行
```

smart のシナリオを起動する前には、`my-interceptors/` に加えて `keycloak/patient-mapper/` でも `mvn clean package` が必要です。

`notification-receiver/` は Node.js の標準機能だけで動くので、インストールやビルドは不要です。

## 全体の構成

各シナリオは、記事、Compose ファイル、設定ファイルと、送受信するデータで構成されています。

| 記事 | Compose (`compose/compose.*.yml`) | 設定 (`configs/*.application.yaml`) |
| --- | --- | --- |
| 01, 02 | なし (`docker run`) | `original`, `encoding` |
| 03 | `postgres` | `postgres` |
| 04 | `custom-interceptor` | `custom-interceptor` |
| 05 | `ig-ips`, `ig-ips-1.1.0`, `ig-jp-core-1.1.2` | Compose と同名 |
| 06 | `ig-jp-core-1.1.2` | `ig-jp-core-1.1.2` |
| 07 | `ig-svcm` | `ig-svcm-1.5.1` |
| 08 | `subscription` | `subscription` |
| 09, 10 | `mcp` | `mcp` |
| 11 | `smart` | `smart` |

- **設定ファイルは 2 種類あります。** `original.application.yaml` は、公式の hapi-fhir-jpaserver-starter にある `application.yaml` をそのままコピーしたものです。`encoding` と `ig-*` は、その全文をコピーして一部だけ変更しています。`postgres`、`custom-interceptor`、`subscription`、`mcp`、`smart` は、上書きする項目だけを書いた最小限のファイルです。全文コピーの変更点は、`original` との diff で確認できます。
- **`resources/` と `results/`** には、リクエストの本文と、保存したサーバーのレスポンスがあります。記事全体での登場順に番号が付いていて、記事からファイル名で参照されています。
- **カスタムインターセプタ:** Compose で `my-interceptors/target` を `/app/extra-classes` にマウントし、設定の `custom-bean-packages` と `custom-interceptor-classes` でクラスを登録しています。パッケージ名やクラス名を変えたら、設定も変更してください。
- **Subscription のデモ:** HAPI は条件に合った Observation を `notification-receiver` に `PUT` します。受信側は FHIR サーバーに患者と医師を問い合わせ、Server-Sent Events でブラウザに更新を送ります。通知へのレスポンスは、本文を空にするか FHIR リソースにする必要があります。それ以外の JSON を返すと、HAPI は失敗とみなして再送します。
- **MCP のデモ:** エンドポイントは `/mcp/messages` (Streamable HTTP) です。`configs/mcp-servers.json` は HAPI の設定ではなく、`claude --mcp-config` に渡すクライアント側の設定です。
- **患者を横断した解析のデモ:** `resources/14-potassium-patients.json` は `potassium-demo/generate.mjs` の出力なので、直接編集せずに再生成してください。`answer.mjs` がサーバーのデータから正解を求め、`evaluate.mjs` が `claude` を実際に呼び出して正解と比べます。どれもリポジトリのルートで実行します。
- **SMART on FHIR のデモ:** `com.example.fhir.smart` の三つのインターセプタが、トークンの検証、検索の絞り込み、認可を担当します。`custom-bean-packages` で読み込まれないように、`com.example.fhir.hapi` とはパッケージを分けています。`keycloak/fhir-realm.json` のスコープ名、`aud`、クライアント ID は、`compose.smart.yml`、`SmartAuthenticationInterceptor` の `smart-configuration`、`smart-app/` と揃えてください。患者のトークンで許可するのは読み取りだけです。

## 変更する前に知っておくこと

- **記事はファイルの内容を引用しています。** Compose ファイル、設定、コード、実行結果は、全文または diff の形で `docs/` に載っています。変更したら、対応する記事も更新してください。
- **HAPI のバージョンを上げるときは、複数の箇所を変更します。** 対象は、すべての Compose ファイルと記事のイメージタグ、全文コピーの設定ファイル (HAPI のバージョンが違う設定では起動に失敗することがある)、`my-interceptors/pom.xml` の `hapi-fhir-base` と `spring-context` のバージョン (イメージに同梱されているものに合わせている) です。`hapi-fhir-server` と `nimbus-jose-jwt` も同様です。
- **`ig-ips` は意図的に起動に失敗します。** エラーを説明するために、`1.1.0` のパッケージに対して `1.0.0` を指定しています。正しく動くのは `ig-ips-1.1.0` です。
- **Keycloak のバージョンは 2 か所にあります。** `compose.smart.yml` のイメージと、`keycloak/patient-mapper/pom.xml` の `keycloak.version` を揃えてください。
- **MCP は `smart` 以外の全シナリオで有効です。** イメージのデフォルトで有効になっていて、認証はありません。ポートを `127.0.0.1` に限定しているのは、`mcp` と `smart` のシナリオだけです。
- **シナリオは一つずつ起動してください。** どれもコンテナ名 `fhir` とポート 8080 を使います。
- **`postgres`、`custom-interceptor`、`ig-svcm` は同じデータベースのディレクトリ `data/hapi.postgres.data` を使う**ので、データが互いに引き継がれます。`subscription` は専用のディレクトリを使い、それ以外のシナリオはインメモリの H2 を使います。
- **記事中のリソース ID は、空のデータベースから始めた場合の値です。** サーバーが割り当てる ID は 1000 から始まり、既存のデータがあると変わります。
- **JP Core のシナリオでは、事前にパッケージのダウンロードが必要です。** 保存先は Git 管理外の `packages/` で、`curl` コマンドは記事 05 にあります。`packageUrl` に `jpfhir.jp` の URL を直接指定すると、レスポンスの `Content-Encoding` ヘッダーが原因で失敗します。
- **Compose ファイル内のパスは `compose/` からの相対パス**なので、先頭に `../` が付いています。

## 記事

- 記事は日本語で書き、先頭にフロントマターを付けます。pre-commit フックは、ステージされた記事の `updated_at` を更新し、ファイル全体をステージし直します。そのため、記事の変更を一部だけステージしても、全体がコミットされます。
- フックは BSD/macOS 形式の `sed -i ''` を使っています。Linux では `sed: can't read : No such file or directory` と表示されますが、ファイルは更新され、コミットも成功します。
