$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$j=(Get-Item ../PlumeTools/jdk/*/bin/java.exe).Directory.FullName
$manifest=[xml](Get-Content -Raw AndroidManifest.xml)
$share=$manifest.manifest.application.'activity-alias'
if($share.label -ne '用轻羽安装' -or $share.targetActivity -ne '.Sheet' -or $share.exported -ne 'true'){throw '未找到分享安装入口'}
foreach($action in 'SEND','SEND_MULTIPLE'){
    if("android.intent.action.$action" -notin $share.'intent-filter'.action.name){throw "缺少 $action 分享支持"}
}
foreach($mime in 'application/vnd.android.package-archive','application/zip','application/octet-stream','application/x-apks'){
    if($mime -notin $share.'intent-filter'.data.mimeType){throw "缺少 $mime 文件支持"}
}
$version=[int]$manifest.manifest.GetAttribute('versionCode','http://schemas.android.com/apk/res/android')
if($version -lt 1){throw '清单中缺少有效的 versionCode'}
$split='<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="app.plume.install" split="config.zh" android:versionCode="{0}"><application android:hasCode="false"/></manifest>'
($split -f $version) | Set-Content out/AndroidManifest.xml
& ../PlumeTools/build/android-15/aapt2.exe link -I ../PlumeTools/platform/android-35/android.jar --manifest out/AndroidManifest.xml -o out/testsplit.apk
($split -f ($version+1)) | Set-Content out/AndroidManifest.xml
& ../PlumeTools/build/android-15/aapt2.exe link -I ../PlumeTools/platform/android-35/android.jar --manifest out/AndroidManifest.xml -o out/mismatch.apk
& "$j/javac.exe" --release 8 -encoding UTF-8 -d out/tests tests/Verify.java src/Apks.java src/Packages.java src/SessionWriter.java src/SplitManifest.java src/Motion.java src/Batch.java src/GameStyle.java
& "$j/java.exe" -cp out/tests app.plume.install.Verify
# Exercise the built Defaults class against small JVM framework fakes. Never package these into the APK.
$sdk='../PlumeTools/platform/android-35/android.jar'
& "$j/javac.exe" --release 8 -encoding UTF-8 -classpath "out/tests;out/app.jar;$sdk" -d out/tests (Get-ChildItem tests/fakes/*.java).FullName tests/VerifyDefaults.java
& "$j/java.exe" -cp "out/tests;out/app.jar;$sdk" app.plume.install.VerifyDefaults
