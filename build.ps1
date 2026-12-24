param([string]$Jar="$env:ANDROID_HOME/platforms/android-35/android.jar",
      [string]$Tools="$env:ANDROID_HOME/build-tools/35.0.0",
      [string]$Dest="$PSScriptRoot/build",
      [string]$KeyDir="$PSScriptRoot/signing")
$ErrorActionPreference='Stop'
function Invoke-SgTool([string]$Exe,[string[]]$Params){
 & $Exe @Params
 if($LASTEXITCODE -ne 0){throw "Build failed in $Exe"}
}
$javabin = Join-Path $env:JAVA_HOME 'bin'
$java = Join-Path $javabin java.exe
$d8=Join-Path $Tools lib/d8.jar
$signer=Join-Path $Tools lib/apksigner.jar
$aapt=Join-Path $Tools aapt2.exe
$qr=Join-Path $PSScriptRoot 'lib/zxing-core-3.5.3.jar'
if((Get-FileHash -LiteralPath $qr -Algorithm SHA256).Hash -ne '8D8064C1636FDAEF7189DD9055C7D59950A8940A12F2293956446EC3C109FD82'){throw 'Verify ZXing core'}
if(!(Test-Path $Jar) -or !(Test-Path $aapt)){throw 'Supply Android 35 platform android.jar and build-tools 35.0.0'}
$job=Join-Path $Dest ("compile-"+[Guid]::NewGuid().ToString("N"))
$classes=Join-Path $job classes
$dex=Join-Path $job dex
New-Item -ItemType Directory -Path $classes,$dex,$KeyDir -Force|Out-Null
$key=Join-Path $KeyDir shiguang.p12
$pass=Join-Path $KeyDir keystore.pass
if(!(Test-Path -LiteralPath $key)){
 $rand=[System.Security.Cryptography.RandomNumberGenerator]::Create()
 $data=New-Object byte[] 32
 $rand.GetBytes($data)
 $rand.Dispose()
 [System.IO.File]::WriteAllText($pass,[Convert]::ToBase64String($data),[System.Text.Encoding]::ASCII)
 Invoke-SgTool "$javabin/keytool.exe" @('-genkeypair','-alias','shiguang','-keystore',$key,'-storetype','PKCS12','-storepass:file',$pass,'-keyalg','RSA','-keysize','3072','-validity','10950','-dname','CN=Shiguang Personal,O=Shiguang')
}
$sources=@(Get-ChildItem -LiteralPath "$PSScriptRoot/src" -Filter '*.java' | ForEach-Object FullName)
Invoke-SgTool "$javabin/javac.exe" (@('-J-Duser.language=en','-Xlint:-options','--release','8','-encoding','UTF-8','-classpath',"$Jar;$qr",'-d',$classes)+$sources)
Invoke-SgTool "$javabin/jar.exe" @('cf',"$job/app.jar",'-C',$classes,'.')
Invoke-SgTool $java @('-cp',$d8,'com.android.tools.r8.D8','--min-api','26','--lib',$Jar,'--release','--output',$dex,"$job/app.jar",$qr)
Push-Location -LiteralPath $PSScriptRoot
try{
 $localJob=Resolve-Path -Relative -LiteralPath $job
 $localJar=Resolve-Path -Relative -LiteralPath $Jar
 Invoke-SgTool $aapt @('compile','--dir','res','-o',"$localJob/res.zip")
 Invoke-SgTool $aapt @('link','--manifest','AndroidManifest.xml','-I',$localJar,'-A','assets','-o',"$localJob/base.apk","$localJob/res.zip")
}finally{Pop-Location}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=[System.IO.Compression.ZipFile]::Open("$job/base.apk",[System.IO.Compression.ZipArchiveMode]::Update)
try{
 [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,"$PSScriptRoot/LICENSE","assets/ZeGallery-LICENSE.txt")|Out-Null
 foreach($file in (Get-ChildItem -LiteralPath $dex -Filter '*.dex')){
  [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,$file.FullName,$file.Name,[System.IO.Compression.CompressionLevel]::NoCompression)|Out-Null
 }
}finally{$zip.Dispose()}
Push-Location -LiteralPath $job
try{Invoke-SgTool "$Tools/zipalign.exe" @('-f','4','base.apk','aligned.apk')}finally{Pop-Location}
Invoke-SgTool $java @('-jar',$signer,'sign','--ks',$key,'--ks-pass',"file:$pass",'--ks-key-alias','shiguang','--v4-signing-enabled','false','--out',"$job/result.apk","$job/aligned.apk")
Invoke-SgTool $java @('-jar',$signer,'verify','--verbose','--print-certs',"$job/result.apk")
Push-Location -LiteralPath $job
try{Invoke-SgTool "$Tools/zipalign.exe" @('-c','4','result.apk')}finally{Pop-Location}
Copy-Item -LiteralPath "$job/result.apk" -Destination "$Dest/Shiguang.apk" -Force
Write-Output "Verified $Dest/Shiguang.apk"
