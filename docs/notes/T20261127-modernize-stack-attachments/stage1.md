# 段階 ① ビルド基盤 証跡

実行環境: Java 17.0.19 / Spring Boot 3.1.0 / Maven Wrapper 経由の Maven 3.9.16

## 変更前の基準

`-Dmaven.gitcommitid.skip=true` を付けて測定した（旧 git-commit-id プラグインが worktree で動かないため）。

| 項目 | 版 | 件数 |
|---|---|---|
| テスト | — | 977 件すべて成功 |
| PMD | 6.53.0（プラグイン 3.20.0） | 違反 2120 件 |
| CPD | 同上 | 重複 69 件 |
| SpotBugs | 4.7.3 | 件数の記録なし（結果 XML の行数を数えており、指摘件数を表していなかった） |
| Checkstyle | 9.3（プラグイン 3.2.1、`sun_checks.xml`） | 違反 4593 件（`check` は違反ありで失敗終了） |

## 変更後の結果

skip 指定なしで実行した。

| 合格条件 | コマンド | 結果 |
|---|---|---|
| C1 | `./mvnw clean test -DexcludedGroups=playwright` | BUILD SUCCESS、977 件すべて成功 |
| C2 | `./mvnw clean package -DskipTests` | BUILD SUCCESS、`target/fundanalyzer-2.5.23-SNAPSHOT.jar` を生成 |
| C3 | `./mvnw test-compile pmd:pmd pmd:cpd jacoco:report spotbugs:spotbugs` | BUILD SUCCESS |
| C3 | `./mvnw checkstyle:check` | 実行完了、違反 4593 件（変更前と同数。違反ありのため失敗終了する点も変更前と同じ） |
| 追加 | worktree で `target/classes/git.properties` を生成 | 生成を確認 |

| 項目 | 版 | 件数 |
|---|---|---|
| PMD | 7.17.0（プラグイン 3.28.0 の同梱版） | 違反 2111 件 |
| CPD | 同上 | 重複 48 件 |
| SpotBugs | 4.10.5 | 170 件 |
| Checkstyle | 12.3.1（プラグイン 3.6.0 に依存として指定） | 違反 4593 件 |

## 補足

- PMD 本体の版はプラグインの同梱版に任せる。`pmd-core` と `pmd-java` を個別に 7.16.0 へ固定すると、同梱の 7.17.0 と混在して既定ルールセットの読み込みが XML 検証エラーで失敗した。
- Maven Wrapper は `distributionType=only-script` とし、`maven-wrapper.jar` と `MavenWrapperDownloader.java` を持たない。
- git-commit-id の新プラグインには `fetchRemoteTags` が無いため、設定から除いた。
- プロダクトコード（`src/main/java`）と既存テストは変更していない。
