[CmdletBinding()]
param(
 [string]$Platform = "$env:ANDROID_HOME/platforms/android-35/android.jar",
 [string]$TestVideo,
 [string]$FFmpeg = "ffmpeg"
)

$ErrorActionPreference = 'Stop'
$jar = (Resolve-Path -LiteralPath $Platform).Path
if ($TestVideo) { $TestVideo = (Resolve-Path -LiteralPath $TestVideo).Path }
$root = Split-Path -Parent $PSScriptRoot
$work = Join-Path $root ("scratch/audit-" + [guid]::NewGuid().ToString('N'))
$classes = Join-Path $work 'classes'
New-Item -ItemType Directory -Path $classes -Force | Out-Null
Write-Output "Test workspace $work"
Push-Location -LiteralPath $root
try {
 Copy-Item -LiteralPath test/boat.jpg -Destination "$work/boat.jpg"
 if ($TestVideo) {
  Copy-Item -LiteralPath $TestVideo -Destination "$work/clip18.mp4"
 } else {
  & $FFmpeg -hide_banner -loglevel error -nostdin -f lavfi -i "testsrc2=size=320x180:rate=12" -t 46 -an -c:v libx264 -preset ultrafast -g 12 -crf 31 -movflags +faststart "$work/clip18.mp4"
  if ($LASTEXITCODE) { throw 'Cannot create the synthetic video. Check FFmpeg and libx264.' }
 }
 $cp = @($classes, 'lib/zxing-core-3.5.3.jar', $jar) -join [IO.Path]::PathSeparator
 $sources = @(Get-ChildItem -LiteralPath src,test -Filter '*.java' -File | Where-Object Name -NotLike 'Legacy*' | ForEach-Object FullName)
 javac '-J-Duser.language=en' '-Xlint:all,-options,-deprecation' --release 8 -encoding UTF-8 -cp $cp -d $classes @sources
 if ($LASTEXITCODE) { throw 'Java compilation failed' }

 function Invoke-ZeJavaCheck([string]$Name, [int]$Heap = 160, [string]$Mode = '') {
  $extra = @()
  if ($Mode) { $extra += $Mode }
  Write-Output "[JVM] $Name $Mode"
  java "-Xmx${Heap}m" '-Duser.language=en' '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -cp $cp "app.shiguang.local.$Name" $work @extra
  if ($LASTEXITCODE) { throw "Check failed $Name $Mode" }
 }
 $checks = @(
  'RecoveryCheck','Privacy','AlbumCopiesCheck','PhotoVersionsCheck','OutgoingCheck','MoveCheck','OriginalCheck','MediaDates','ImportCheck','OrderCheck',
  'PlaybackCheck','SafetyCheck','RoundTrip','DataEdgeCheck','StagingCheck','PurgeCheck',
  'SlowProviderCheck','BatchImportCheck','InstallCheck','ScopeCheck','SequenceCheck',
  'CatalogEditCheck','MoveIntegrityCheck','BackupRecordsCheck','LibraryModelCheck','Release110Check','Release113Check','FolderGridCheck'
 )
 foreach ($check in $checks) { Invoke-ZeJavaCheck $check }
 Invoke-ZeJavaCheck SafetyCheck 24 large
 Invoke-ZeJavaCheck SafetyCheck 256 zip64
 Invoke-ZeJavaCheck LargeIndexCheck 32 write
 Invoke-ZeJavaCheck LargeMoveCheck 48
 Invoke-ZeJavaCheck SnapshotCheck 128
 Invoke-ZeJavaCheck CatalogEditCheck 128 100000
 Invoke-ZeJavaCheck PCIndexCheck 128 100000

 $failed = @()
 $pages = @('transfer','safety','delete','settings','phone','journey','experience','player','picker','months','reconnect','viewer-context','pc-pages','orientation','release110','album-originals','outgoing','release113','folders')
 foreach ($page in $pages) {
  Write-Output "[Browser] $page"
  node "test/$page.cjs" $work
  if ($LASTEXITCODE) { $failed += $page }
 }
 if ($failed.Count) { throw "Browser checks failed $failed" }
 Write-Output "All $($checks.Count + 7) JVM runs and $($pages.Count) browser suites passed."
} finally {
 Pop-Location
}
