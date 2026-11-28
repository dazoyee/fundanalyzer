# 段階 ③ Java 25 切替 証跡

実行環境: OpenJDK 25（Homebrew `openjdk@25`）/ Maven Wrapper 経由の Maven 3.9.16。比較用に OpenJDK 17（Homebrew `openjdk@17`）。

## 変更

| ファイル | 変更 | 理由 |
|---|---|---|
| `pom.xml` | `java.version` 17 → 25 | 切替本体 |
| `pom.xml` | `maven-dependency-plugin`（版は Boot 管理の 3.8.1）の `properties` ゴールを追加 | Mockito の jar パスを `${org.mockito:mockito-core:jar}` として参照するため |
| `pom.xml` | `maven-surefire-plugin` の `argLine` に `@{argLine} -javaagent:${org.mockito:mockito-core:jar}` | JDK 21 以降の Mockito 動的自己アタッチ警告と、JDK の動的エージェント読み込み警告の解消。Mockito 公式 Javadoc（Mockito クラス 0.3 節）の推奨設定。`@{argLine}` は jacoco の `prepare-agent` が設定する値の後置換で、併用できることを確認した（`target/jacoco.exec` が生成される） |
| `.java-version` | 17 → 25 | jenv 等の参照 |

版を変更しなかったもの: Lombok（Boot 管理 1.18.46）、Mockito（Boot 管理 5.17.0）、Byte Buddy（同 1.17.8）、Checkstyle（12.3.1。Java 25 の構文を含むソースを解析でき、違反件数も従来どおり）、PMD（プラグイン 3.28.0 同梱版）、SpotBugs（4.10.5）、JaCoCo（0.8.16）、Playwright（1.46.0）。プロダクトコード・既存テスト・Flyway マイグレーション・CI 定義・release 配下・README・CLAUDE.md は変更していない。

## 合格条件

| 条件 | コマンド | 結果 |
|---|---|---|
| 注釈処理 | `./mvnw -B clean test-compile` | BUILD SUCCESS。`javac [... release 25]`。Lombok の getter 生成と Doma の DAO 実装生成が通り、`CorporateViewModel.class` も生成された |
| C1 | `./mvnw -B clean test -DexcludedGroups=playwright` | BUILD SUCCESS、977 件すべて成功（失敗 0・エラー 0・スキップ 0）。`@SpringBootTest` を含む全件 |
| C2 | `./mvnw -B clean package -DskipTests` | BUILD SUCCESS、`target/fundanalyzer-2.5.23-SNAPSHOT.jar` を生成 |
| C3 | `./mvnw -B test-compile pmd:pmd pmd:cpd jacoco:report spotbugs:spotbugs` | BUILD SUCCESS |
| C3 | `./mvnw -B checkstyle:check` | 実行完了、違反 4593 件（違反ありで失敗終了は従来どおり） |
| C4 | `spring-boot:run`（dev、JDK 25） | Flyway 33 本を適用（v1.0.4 まで）、health UP、`/v3/index` 200。プロセスは停止済み |
| Playwright | `./mvnw -B test -Dgroups=playwright -DexcludedGroups=manual-screenshot` | 18 件中 9 件失敗。JDK 17 でも同じ 9 件が同じ差分比率で失敗するため、Java 25 起因ではない（下記） |

| 静的解析 | 件数 | 段階②後の基準 |
|---|---|---|
| PMD | 2111 | 2111 |
| CPD | 48 | 48 |
| SpotBugs | 170 | 1（下記） |
| Checkstyle | 4593 | 4593 |

## 補足

- SpotBugs の件数: 基準の 1 は、`target/spotbugsXml.xml` が 1 行のファイルのため `grep -c` が行数を返した値であり、`<BugInstance ` の実数ではない。実数は JDK 17 でも 170（EI_EXPOSE_REP2 124、EI_EXPOSE_REP 36、UUF_UNUSED_FIELD 5、RV_RETURN_VALUE_IGNORED_BAD_PRACTICE 5 ほか）で、JDK 25 と同数・同内訳。以後は `grep -o "<BugInstance " | wc -l` で数える。SpotBugs・JaCoCo・PMD は Java 25 のクラスファイルを読め、`<Errors missingClasses='0' errors='0'>`。
- 起動・テストログの警告: JDK 25 では `sun.misc.Unsafe::objectFieldOffset` の終端的非推奨警告が Lombok（注釈処理時）と OpenTelemetry の shaded jctools（実行時）から出る。いずれも動作に影響せず、Lombok と OpenTelemetry の版の更新で解消される性質のため、本段階では対応していない。Mockito の動的エージェント警告は `argLine` で解消した。`./mvnw spring-boot:run` の起動ログに WARN レベルの新顔はない。
- Playwright 1.46.0:
  - `Phase8ScreenSnapshotTest`: 10 件中 `screenshotEachScreen[4]`（mobile で `[data-mobile-card]` が可視でない）の 1 件が失敗。JDK 17 でも同じ失敗。
  - `MobileScreenshotRegressionTest`: 8 件すべて差分比率が許容 2% を超過（9.99% から 51.24%）。JDK 17 でも同じ 8 件が同じ比率（小数第 4 位がわずかに揺れる程度）で失敗する。実行環境（ブラウザ・フォント）と基準画像の差とみなす。基準画像は更新していない。
  - 初回実行では、ffmpeg の取得（Playwright ドライバの自動取得）がネットワークエラーで失敗し、`MobileScreenshotRegressionTest` が起動できなかった。再実行では取得でき、上記の結果になった。
  - Playwright 1.46.0 は JDK 25 で Chromium を起動でき、ページ操作・スクリーンショット取得ができる。バージョンを上げる必要は確認されなかった。
