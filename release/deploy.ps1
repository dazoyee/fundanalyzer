<#
.SYNOPSIS
  公開の GitHub Release から JAR を取得して、本番のサービスへ配置する。

.DESCRIPTION
  管理者の PowerShell で実行する。引数は -Version だけ。
  取得した JAR は、SHA-256 ファイルとの照合で「ダウンロードの破損」を確かめる。
  JAR と SHA-256 は同じ Release から取るため、改ざんの防止にはならない。
  サービスを止めた後のどの段階で失敗しても、元の JAR に戻して起動し直し、失敗として終わる。
  start.bat と env は変更しない。

  終了コード: 0=成功 / 1=失敗 (元の状態に戻した) / 2=失敗し、元の状態への復旧も確認できない (手動対応が要る)
#>
param([string]$Version)

# 本番の場所と待ち時間。引数にしない (誤指定で本番を壊さないため)。
$script:ServiceName = 'fundanalyzer'
$script:AppRoot = 'C:\apps\fundanalyzer'
$script:ReleaseBaseUrl = 'https://github.com/dazoyee/fundanalyzer/releases/download'
$script:HealthUrl = 'http://localhost:8990/actuator/health'
$script:StopTimeoutSec = 180
$script:StartTimeoutSec = 60
$script:HealthTimeoutSec = 180
$script:HealthIntervalSec = 5
$script:ReplaceRetries = 10
$script:ReplaceRetryWaitSec = 3
$script:PollMs = 1000
$script:LogFile = $null

function Get-JarPath { Join-Path $script:AppRoot 'bin\fundanalyzer.jar' }

function Write-Log([string]$Message, [string]$Level = 'INFO') {
  $line = '{0} [{1}] {2}' -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $Level, $Message
  if ($Level -eq 'ERROR') { Write-Host $line -ForegroundColor Red }
  elseif ($Level -eq 'WARN') { Write-Host $line -ForegroundColor Yellow }
  else { Write-Host $line }
  if ($script:LogFile) {
    [IO.File]::AppendAllText($script:LogFile, $line + "`r`n", (New-Object System.Text.UTF8Encoding($true)))
  }
}

function Test-IsAdmin {
  $id = [Security.Principal.WindowsIdentity]::GetCurrent()
  (New-Object Security.Principal.WindowsPrincipal($id)).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}

# サービス操作は関数に分け、状態の取得・停止・起動だけがサービスに触れる
function Get-SvcStatus {
  $s = Get-Service -Name $script:ServiceName -ErrorAction SilentlyContinue
  if (-not $s) { return $null }
  [string]$s.Status
}
function Send-SvcStop {
  & sc.exe stop $script:ServiceName | Out-Null
  # 1062=既に停止中 / 1061=状態遷移中で受け付けない。どちらも後続の待機で状態を確かめる
  if ($LASTEXITCODE -notin 0, 1061, 1062) { throw "sc stop が失敗しました (exit $LASTEXITCODE)" }
}
function Send-SvcStart {
  & sc.exe start $script:ServiceName | Out-Null
  # 1056=既に起動中 / 1061=状態遷移中
  if ($LASTEXITCODE -notin 0, 1056, 1061) { throw "sc start が失敗しました (exit $LASTEXITCODE)" }
}

function Wait-SvcStatus([string]$Target, [int]$TimeoutSec) {
  $deadline = (Get-Date).AddSeconds($TimeoutSec)
  while ($true) {
    $st = Get-SvcStatus
    if ($st -eq $Target) { return }
    if ((Get-Date) -ge $deadline) { throw "サービスが $TimeoutSec 秒以内に $Target になりませんでした (現在: $st)" }
    Start-Sleep -Milliseconds $script:PollMs
  }
}

function Test-Health {
  try {
    $r = Invoke-WebRequest -Uri $script:HealthUrl -UseBasicParsing -TimeoutSec 10
    return ($r.StatusCode -eq 200)
  } catch { return $false }
}

function Wait-Health {
  $deadline = (Get-Date).AddSeconds($script:HealthTimeoutSec)
  while ($true) {
    if (Test-Health) { return }
    # 起動直後に落ちたサービスを待ち続けないため
    if ((Get-SvcStatus) -eq 'Stopped') { throw 'ヘルスチェックの待機中にサービスが停止しました' }
    if ((Get-Date) -ge $deadline) { throw "ヘルスチェックが $($script:HealthTimeoutSec) 秒以内に 200 を返しませんでした" }
    Start-Sleep -Seconds $script:HealthIntervalSec
  }
}

# 停止直後は JAR が他のプロセス (ウイルス対策など) に掴まれていることがあるため、数回やり直す
function Invoke-WithRetry([scriptblock]$Action, [string]$What) {
  for ($i = 1; $i -le $script:ReplaceRetries; $i++) {
    try { & $Action; return } catch {
      if ($i -eq $script:ReplaceRetries) { throw "$What に失敗しました (使用中の可能性): $($_.Exception.Message)" }
      Write-Log "$What を再試行します ($i/$($script:ReplaceRetries)): $($_.Exception.Message)" 'WARN'
      Start-Sleep -Seconds $script:ReplaceRetryWaitSec
    }
  }
}

function Get-Sha256([string]$Path) { (Get-FileHash -Algorithm SHA256 -LiteralPath $Path).Hash.ToLowerInvariant() }

# 取得物の置き場は Administrators と SYSTEM だけが書ける場所にする (取得から配置までの間に差し替えられないため)
function Protect-Directory([string]$Dir) {
  $allowed = 'S-1-5-18', 'S-1-5-32-544'
  $acl = Get-Acl -LiteralPath $Dir
  $acl.SetAccessRuleProtection($true, $false)
  foreach ($r in @($acl.Access)) { [void]$acl.RemoveAccessRule($r) }
  foreach ($sid in $allowed) {
    $rule = New-Object System.Security.AccessControl.FileSystemAccessRule(
      (New-Object System.Security.Principal.SecurityIdentifier($sid)), 'FullControl', 'ContainerInherit,ObjectInherit', 'None', 'Allow')
    $acl.AddAccessRule($rule)
  }
  Set-Acl -LiteralPath $Dir -AclObject $acl
  $now = (Get-Acl -LiteralPath $Dir).Access
  foreach ($r in $now) {
    $sid = $r.IdentityReference.Translate([System.Security.Principal.SecurityIdentifier]).Value
    if ($allowed -notcontains $sid) { throw "取得物の置き場に想定外のアクセス権があります: $($r.IdentityReference)" }
  }
}

function Get-ReleaseAsset([string]$Name, [string]$Dest) {
  [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
  $url = '{0}/v{1}/{2}' -f $script:ReleaseBaseUrl, $script:RequestedVersion, $Name
  if ($url -notlike 'https://*') { throw "HTTPS 以外は使えません: $url" }
  $old = $ProgressPreference; $ProgressPreference = 'SilentlyContinue'
  try { Invoke-WebRequest -Uri $url -OutFile $Dest -UseBasicParsing -MaximumRedirection 5 -TimeoutSec 600 }
  finally { $ProgressPreference = $old }
}

function Read-ExpectedHash([string]$Path, [string]$JarName) {
  $line = Get-Content -LiteralPath $Path -TotalCount 1
  if ($line -notmatch '^\s*([0-9a-fA-F]{64})(\s+\*?(\S+))?\s*$') { throw 'SHA-256 ファイルの形式が不正です' }
  if ($Matches[3] -and $Matches[3] -ne $JarName) { throw "SHA-256 ファイルの対象が違います: $($Matches[3])" }
  $Matches[1].ToLowerInvariant()
}

function Test-ZipHeader([string]$Path) {
  $fs = [IO.File]::OpenRead($Path)
  try { $b = New-Object byte[] 2; ($fs.Read($b, 0, 2) -eq 2) -and $b[0] -eq 0x50 -and $b[1] -eq 0x4B } finally { $fs.Dispose() }
}

# 差があっても配置はやめない。start.bat と env はこのスクリプトでは変えないため、気づいてもらうだけにする
function Compare-StartBat {
  $repo = Join-Path $PSScriptRoot 'start.bat'
  $prod = Join-Path $script:AppRoot 'bin\start.bat'
  if (-not (Test-Path -LiteralPath $repo)) { Write-Log 'リポジトリの start.bat が無いため、本番の start.bat との比較を省きます' 'WARN'; return }
  if (-not (Test-Path -LiteralPath $prod)) { Write-Log "本番の start.bat が見つかりません: $prod" 'WARN'; return }
  $norm = { param($p) ((Get-Content -LiteralPath $p -Raw) -replace "`r`n", "`n").TrimEnd() }
  if ((& $norm $repo) -ne (& $norm $prod)) {
    Write-Log 'リポジトリの release/start.bat と本番の start.bat の内容が違います。配置スクリプトは start.bat を変更しません。必要なら手動で反映してください' 'WARN'
  }
}

# 元の JAR に戻してサービスを起動し直す。戻せたかどうかを返す
function Restore-Original($State) {
  try {
    $deadline = (Get-Date).AddSeconds($script:StopTimeoutSec)
    while ($true) {
      $st = Get-SvcStatus
      if ($st -eq 'Running' -or $st -eq 'Stopped') { break }
      if ((Get-Date) -ge $deadline) { throw "サービスが遷移中のままです (現在: $st)" }
      Start-Sleep -Milliseconds $script:PollMs
    }
    # 新しい JAR を置いた後に起動・ヘルスチェックで失敗した場合は、動いているサービスを止めてから戻す
    if ($st -eq 'Running' -and $State.Moved) {
      Send-SvcStop
      Wait-SvcStatus 'Stopped' $script:StopTimeoutSec
      $st = 'Stopped'
    }
    if ($st -eq 'Stopped') {
      # 退避した後にだけ戻す。退避していなければ元の JAR のままで、古い .bak が残っていても使わない
      if ($State.Moved) {
        $jar = Get-JarPath; $bak = "$jar.bak"
        if (Test-Path -LiteralPath $jar) { Invoke-WithRetry { Remove-Item -LiteralPath $jar -Force } '新しい JAR の削除' }
        Invoke-WithRetry { Move-Item -LiteralPath $bak -Destination $jar -Force } '元の JAR の復元'
        if ((Get-Sha256 $jar) -ne $State.OrigHash) { throw '復元した JAR が元のハッシュと一致しません' }
        Write-Log '元の JAR を戻しました'
      }
      Send-SvcStart
      Wait-SvcStatus 'Running' $script:StartTimeoutSec
    }
    Wait-Health
    Write-Log '元の状態でサービスが応答しています (ヘルスチェック 200)'
    return $true
  } catch {
    Write-Log "元の状態への復旧を確認できません: $($_.Exception.Message)" 'ERROR'
    return $false
  }
}

function Invoke-Deploy([string]$Version) {
  $ErrorActionPreference = 'Stop'
  $state = @{ Stopped = $false; Moved = $false; Done = $false; OrigHash = $null; Staging = $null }
  $rc = 1
  $mutex = $null
  try {
    if ($Version -notmatch '^\d+\.\d+\.\d+$') { throw '-Version は X.Y.Z の形式で指定してください (例: 2.3.13)' }
    $script:RequestedVersion = $Version
    $logDir = Join-Path $script:AppRoot 'logs'
    if (-not (Test-Path -LiteralPath $logDir)) { New-Item -ItemType Directory -Path $logDir | Out-Null }
    $script:LogFile = Join-Path $logDir ('deploy-{0}.log' -f (Get-Date -Format 'yyyyMMdd-HHmmss'))
    Write-Log "配置を開始します: v$Version"

    if (-not (Test-IsAdmin)) { throw '管理者として実行してください' }
    $mutex = New-Object System.Threading.Mutex($false, 'Global\fundanalyzer-deploy')
    if (-not $mutex.WaitOne(0)) { throw '別の配置が実行中です' }

    $status = Get-SvcStatus
    if (-not $status) { throw "サービス $($script:ServiceName) が見つかりません" }
    if ($status -ne 'Running') { throw "サービスが Running ではありません (現在: $status)。原因を確かめ、起動してから実行してください" }
    $jar = Get-JarPath; $bak = "$jar.bak"
    if (-not (Test-Path -LiteralPath $jar)) { throw "稼働中の JAR が見つかりません: $jar (前回の配置が途中で終わった場合は $bak を確かめてください)" }
    $state.OrigHash = Get-Sha256 $jar
    Compare-StartBat

    # 取得物の置き場は、権限を絞ってから使う
    $root = Join-Path $script:AppRoot 'deploy'
    if (-not (Test-Path -LiteralPath $root)) { New-Item -ItemType Directory -Path $root | Out-Null }
    Protect-Directory $root
    $state.Staging = Join-Path $root ('v{0}-{1}' -f $Version, (Get-Date -Format 'yyyyMMddHHmmss'))
    New-Item -ItemType Directory -Path $state.Staging | Out-Null

    $jarName = "fundanalyzer-$Version.jar"
    $newJar = Join-Path $state.Staging $jarName
    $shaFile = "$newJar.sha256"
    Write-Log "Release v$Version から取得します"
    Get-ReleaseAsset $jarName $newJar
    Get-ReleaseAsset "$jarName.sha256" $shaFile
    $expected = Read-ExpectedHash $shaFile $jarName
    $actual = Get-Sha256 $newJar
    if ($actual -ne $expected) { throw 'SHA-256 が一致しません (ダウンロードが壊れています)。何も変更せず中止します' }
    if (-not (Test-ZipHeader $newJar)) { throw '取得したファイルが JAR (zip) ではありません。何も変更せず中止します' }
    Write-Log 'SHA-256 が一致しました (ダウンロードの破損は無し)'

    # ここから先は、失敗したら元に戻す
    $state.Stopped = $true
    Write-Log 'サービスを停止します'
    Send-SvcStop
    Wait-SvcStatus 'Stopped' $script:StopTimeoutSec
    Invoke-WithRetry { Move-Item -LiteralPath $jar -Destination $bak -Force } '現行 JAR の退避'
    $state.Moved = $true
    Invoke-WithRetry { Copy-Item -LiteralPath $newJar -Destination $jar -Force } '新しい JAR の配置'
    if ((Get-Sha256 $jar) -ne $expected) { throw '配置した JAR のハッシュが一致しません' }
    Write-Log 'サービスを起動します'
    Send-SvcStart
    Wait-SvcStatus 'Running' $script:StartTimeoutSec
    Wait-Health
    $state.Done = $true
    Write-Log "配置が完了しました: v$Version (退避した JAR: $bak)"
    $rc = 0
  } catch {
    Write-Log $_.Exception.Message 'ERROR'
    if (-not $state.Stopped) { Write-Log 'サービスと JAR は変更していません' }
  } finally {
    if ($state.Stopped -and -not $state.Done) {
      Write-Log '元の JAR に戻します' 'WARN'
      if (-not (Restore-Original $state)) { $rc = 2 }
      $state.Done = $true
    }
    if ($state.Staging -and (Test-Path -LiteralPath $state.Staging)) {
      Remove-Item -LiteralPath $state.Staging -Recurse -Force -ErrorAction SilentlyContinue
    }
    if ($mutex) { try { $mutex.ReleaseMutex() } catch { } $mutex.Dispose() }
  }
  if ($rc -eq 2) { Write-Log '手動対応が必要です: サービスの状態と JAR (fundanalyzer.jar / .bak) を確認してください' 'ERROR' }
  return $rc
}

# テストでは dot-source して関数だけを読み込む
if ($MyInvocation.InvocationName -ne '.') {
  if (-not $Version) { Write-Host '使い方: .\deploy.ps1 -Version X.Y.Z (管理者の PowerShell で実行)'; exit 1 }
  exit (Invoke-Deploy -Version $Version)
}
