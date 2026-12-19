# Security Policy

## セキュリティ設定の概要

### 認証

アプリケーション層では認証を行わない。全リクエストを `permitAll` とし、アクセス制御はネットワーク境界
（ファイアウォール・バインドアドレス等、LAN 内アクセスのみを許可する運用）に委ねる。
セキュリティヘッダー（CSP/HSTS 等）と CSRF 保護のみアプリケーション層で維持する。

### セキュリティヘッダー

| ヘッダー | 設定値 |
|---|---|
| `X-Frame-Options` | `DENY` |
| `X-Content-Type-Options` | `nosniff` |
| `Referrer-Policy` | `same-origin` |
| `Strict-Transport-Security` | 有効（HTTPS 前提） |
| `Content-Security-Policy` | `app.security.csp` で設定（外部オリジン遮断） |

### CSRF

有効のまま維持。Thymeleaf の `th:action` フォームに Spring Security がトークンを自動注入します。
htmx によるテーブル fragment は全て GET リクエストのため対象外。

### Cookie

| 属性 | 設定 |
|---|---|
| `HttpOnly` | 有効 |
| `Secure` | 有効 |
| `SameSite` | `Strict` |

### HTTPS

アプリケーション内では TLS 終端しません。リバースプロキシ（orbit の前段の Tailscale Serve 等）での TLS 終端を前提としています。

---

## 機密情報の管理

シークレットは環境変数で管理し、コードや設定ファイルにハードコードしません。

| 環境変数 | 用途 |
|---|---|
| `edinet.api-key` | EDINET API キー |
| `DB_USERNAME` / `DB_PASSWORD` | 本番 DB（MariaDB）の資格情報。`prod` では必須 |

設定テンプレートは [`release/env.example`](release/env.example) を参照してください。

`.gitignore` により `release/env` はリポジトリに含まれません。

EDINET の API キーは URL のクエリで渡るため、`logging.level.org.apache.hc` を DEBUG 以下に上げないでください（Apache HttpClient がキーを含む URL をログへ出します）。

---

## 配布と配置

リポジトリは公開で、本番ホストは GitHub Actions の runner を持たない。外部の PR やワークフローから本番ホストの処理が動く経路は無い。

- `pipeline.yml` の `pull_request` で動くのは `ci` ジョブ（GitHub ホストの runner、`contents: read`）だけ。
- `release` ジョブは `workflow_dispatch` で `version` を指定したときだけ動く。`contents: write` はこのジョブだけに付け、`main` へは push しない。
- 本番への配置は、本番ホストの管理者が `release/deploy.ps1` を手動で実行する。公開の Release から認証なしで JAR を取得する。
- JAR と同時に取得する SHA-256 は、ダウンロードの破損の確認に使う。同じ Release に置かれるため、改ざんの防止にはならない。
- `main` には、承認 1 件と `ci` の成功を必須とし、force push と削除を禁じるブランチ保護をかけている（管理者にも適用）。

---

## Actuator エンドポイント

Actuator は別ポート（dev: 8989 / prod: 8990）で公開し、外部に露出させない運用を前提としています。
アプリケーション層では認証を行わないため、公開エンドポイントの範囲（`management.endpoints.web.exposure.include`）で
機密情報を含むエンドポイント（`env` / `configprops` / `heapdump` 等）の露出を制御する。
dev の既定公開エンドポイントは `health,info` のみ、prod は `health,info,prometheus,circuitbreakers,ratelimiters` のみ。

---

## 脆弱性の報告

このリポジトリは個人プロジェクトです。脆弱性を発見した場合は、GitHub の Issues または
コミット履歴の連絡先までご連絡ください。
