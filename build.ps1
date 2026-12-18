$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$t=(Resolve-Path ../PlumeTools).Path
$j=(Get-ChildItem "$t/jdk/*/bin/java.exe").Directory.FullName
$b="$t/build/android-15"
$a="$t/platform/android-35/android.jar"
$libs=@('api','aidl','shared','provider') | ForEach-Object {"$t/$_/classes.jar"}
New-Item out/classes,out/dex -ItemType Directory -Force | Out-Null
& "$b/aapt2.exe" compile --dir res -o out/res.zip
& "$b/aapt2.exe" link -o out/base.apk -I $a --manifest AndroidManifest.xml out/res.zip
& "$j/javac.exe" -encoding UTF-8 --release 8 -classpath "$a;$($libs -join ';')" -d out/classes (Get-ChildItem src/*.java).FullName
& "$j/jar.exe" cf out/app.jar -C out/classes .
& "$j/java.exe" -cp "$b/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $a --output out/dex out/app.jar $libs
& "$j/jar.exe" uf out/base.apk -C out/dex classes.dex
& "$b/zipalign.exe" -f 4 out/base.apk out/aligned.apk
Write-Host "Unsigned APK: out/aligned.apk"
