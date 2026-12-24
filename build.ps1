$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$t=(Resolve-Path ../PlumeTools).Path
$j=(Get-ChildItem "$t/jdk/*/bin/java.exe").Directory.FullName
$b="$t/build/android-15"
$a="$t/platform/android-35/android.jar"
$libs=@('api','aidl','shared','provider') | ForEach-Object {"$t/$_/classes.jar"}
$classes="out/classes-"+[guid]::NewGuid().ToString("N")
New-Item $classes,out/dex -ItemType Directory -Force | Out-Null
& "$b/aapt2.exe" compile --dir res -o out/res.zip
& "$b/aapt2.exe" link -o out/base.apk -I $a --java out/gen --manifest AndroidManifest.xml out/res.zip
& "$j/javac.exe" -encoding UTF-8 --release 8 -classpath "$a;$($libs -join ';')" -d $classes out/gen/app/plume/install/R.java (Get-ChildItem src/*.java).FullName
& "$j/jar.exe" cf out/app.jar -C $classes .
& "$j/java.exe" -cp "$b/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $a --output out/dex out/app.jar $libs
& "$j/jar.exe" uf out/base.apk -C out/dex classes.dex
& "$b/zipalign.exe" -f 4 out/base.apk out/aligned.apk
Write-Host "Unsigned APK: out/aligned.apk"
