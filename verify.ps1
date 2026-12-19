$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$j=(Get-Item ../PlumeTools/jdk/*/bin/java.exe).Directory.FullName
'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="app.plume.install" split="config.zh" android:versionCode="18"><application android:hasCode="false"/></manifest>' | Set-Content out/AndroidManifest.xml
& ../PlumeTools/build/android-15/aapt2.exe link -I ../PlumeTools/platform/android-35/android.jar --manifest out/AndroidManifest.xml -o out/testsplit.apk
(Get-Content -Raw out/AndroidManifest.xml).Replace('versionCode="18"','versionCode="11"') | Set-Content out/AndroidManifest.xml
& ../PlumeTools/build/android-15/aapt2.exe link -I ../PlumeTools/platform/android-35/android.jar --manifest out/AndroidManifest.xml -o out/mismatch.apk
& "$j/javac.exe" --release 8 -encoding UTF-8 -d out/tests tests/Verify.java src/Packages.java src/SessionWriter.java src/SplitManifest.java src/Motion.java src/Batch.java
& "$j/java.exe" -cp out/tests app.plume.install.Verify
