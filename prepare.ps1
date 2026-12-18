$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
New-Item -ItemType Directory -Force ../PlumeTools | Out-Null
Set-Location ../PlumeTools
$items=@{jdk='https://aka.ms/download-jdk/microsoft-jdk-17-windows-x64.zip';build='https://dl.google.com/android/repository/build-tools_r35_windows.zip';platform='https://dl.google.com/android/repository/platform-35_r02.zip'}
foreach($n in 'api','provider','shared','aidl'){
    $items[$n]="https://repo.maven.apache.org/maven2/dev/rikka/shizuku/$n/13.1.5/$n-13.1.5.aar"
}
foreach($n in $items.Keys){
    if(Test-Path $n){continue}
    curl.exe -fsSL --retry 2 $items[$n] -o "$n.zip"
    Expand-Archive "$n.zip" $n
}
