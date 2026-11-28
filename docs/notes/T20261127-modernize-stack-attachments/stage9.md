# 段階 ⑨ CI/CD・配布スクリプト・文書 証跡

作業中の記録（最後に表へ整える）。

- application.yml: management.tracing.* と management.otlp.tracing.* を削除（dev・prod yml、release/ に同種の設定は無い。tracing/otlp/zipkin の参照は main・pom に残っていない）。
- テスト（tracing 削除後）: `./mvnw -B clean test -DexcludedGroups=playwright` 1090 件成功、BUILD SUCCESS。
- pipeline.yml: ci ジョブのみ Java 25・checkout v7・setup-java v6・upload-artifact v7。release ジョブは setup-java を持たない（runner の JAVA_HOME を使う）ため Java 指定は無く、checkout は v4 のまま（要件: v7 は node24、Actions Runner v2.327.1 以上。runner の版が未確認のため見送り）。actionlint は自己ホストのラベル `fundanalyzer` が未知という指摘のみ（想定どおり）、ruby の YAML 読込も成功。
- Jenkins 関連 4 ファイル削除、release/env.example から Jenkins 言及と未使用の FUNDANALYZER_VERSION を削除。
- CLAUDE.md 更新済み。
- start.bat: 変更なし。同じ JVM 引数（APM を除く）＋ --spring.profiles.active=dev --logging.path で Java 25 の jar を起動し、Flyway 33 本検証、health 応答、/v3/index 200、ログ出力を確認して停止。
- README.md・CONTRIBUTING.md 更新済み。SECURITY.md は版・CI・Jenkins の記述なしで変更なし。drawio 3 ファイル（圧縮形式を展開して値を確認）は版・Jenkins・APM の記述なしで変更なし。
- ADR-002（docs/adr/ADR-002-stack-modernization.md）起票。ADR-001 は状態欄の注記と更新履歴 1.3 のみ追加（本文は不変）。SECURITY.md に apache.hc の注意を追加。
- CHANGELOG.md: 未リリース節に変更点を追記。
- Jenkins への言及: `grep -rniE jenkins`（.git・target・node_modules を除く）で残るのは `docs/notes/*`（履歴文書と本タスクの記録）と `docs/adr/*`（ADR-001 の決定当時の記録、ADR-002 の削除の記述）のみ。

## 最終状態の確認（JDK 25）

| 項目 | コマンド | 結果 |
|---|---|---|
| 通常テスト | `./mvnw -B clean test -DexcludedGroups=playwright` | 1090 件すべて成功 |
| 静的解析 | `./mvnw -B test-compile pmd:pmd pmd:cpd spotbugs:spotbugs` | BUILD SUCCESS。PMD 2111 / CPD 47 / SpotBugs 177 |
| Checkstyle | `./mvnw -B checkstyle:check` | 実行完了。違反 4144 件 |
| 回帰テスト | `./mvnw -B test -Dtest='MobileScreenshotRegressionTest,ComputedStyleRegressionTest,Phase8ScreenSnapshotTest' -DexcludedGroups=` | 36 件すべて成功 |
| パッケージ | `./mvnw -B clean package -DskipTests` | BUILD SUCCESS |
| npm audit | `npm audit`（src/main/frontend） | 脆弱性 0 件 |

## 独立レビューの指摘への対応

| 指摘 | 対応 |
|---|---|
| Apache HttpClient 5 は既定で JVM のプロキシ設定を使わない | `SystemDefaultRoutePlanner(ProxySelector.getDefault())` を設定。`RestClientConnectionTest` で、プロキシ設定があるときはプロキシ経由、無いときは直結になることを確認 |
| Cookie 管理が有効で、リクエスト間で Cookie を持ち越す | `disableCookieManagement()` を設定。同テストで、2 回目のリクエストに Cookie が付かないことを確認 |
| 接続プールの既定（経路あたり 5）で同時取得が頭打ちになる | 接続先ごとの上限を 50（`@Async` の同時実行数の上限と同じ）に設定 |
| ADR-002 の並行度の記述、CLAUDE.md の「CI と同等」 | 記述を修正 |

修正後の確認（JDK 25）: 通常テスト 1094 件すべて成功、パッケージ BUILD SUCCESS、PMD 2111 / SpotBugs 177 / Checkstyle 4146（追加したテストと設定の行による +2）。
