$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$tools='.android-tools\android-15'
$android='.android-tools\android-35\android.jar'
if($env:ANDROID_HOME -and !(Test-Path $android)){
    $android=Join-Path $env:ANDROID_HOME 'platforms\android-35\android.jar'
    $tools=Join-Path $env:ANDROID_HOME 'build-tools\35.0.0'
}
if(!(Test-Path $android) -or !(Test-Path "$tools\aapt2.exe")){throw 'Install platform 35 and build-tools 35 first.'}
function Invoke-DueMateTool($program, [string[]]$arguments){
    & $program @arguments
    if($LASTEXITCODE -ne 0){throw "Build failed in $program"}
}
$out=Join-Path '.android-tools' ([guid]::NewGuid().ToString())
New-Item -ItemType Directory "$out\classes","$out\gen" | Out-Null
Invoke-DueMateTool "$tools\aapt2.exe" @('compile','--dir','mobile\res','-o',"$out\resources.zip")
Invoke-DueMateTool "$tools\aapt2.exe" @('link','-I',$android,'--manifest','mobile\AndroidManifest.xml','--java',"$out\gen",'-o',"$out\base.apk","$out\resources.zip")
$sources=(Get-ChildItem mobile,"$out\gen" -Recurse -Filter *.java).FullName
Invoke-DueMateTool 'javac' (@('-encoding','UTF-8','-source','8','-target','8','-bootclasspath',("$android;$tools\core-lambda-stubs.jar"),'-d',"$out\classes")+$sources)
Invoke-DueMateTool 'jar' @('cf',"$out\app.jar",'-C',"$out\classes",'.')
Invoke-DueMateTool 'java' @('-cp',"$tools\lib\d8.jar",'com.android.tools.r8.D8','--min-api','26','--lib',$android,'--output',$out,"$out\app.jar")
Invoke-DueMateTool 'jar' @('uf',"$out\base.apk",'-C',$out,'classes.dex')
Invoke-DueMateTool "$tools\zipalign.exe" @('-f','4',"$out\base.apk","$out\aligned.apk")
$key='.android-tools\local.p12'
$secret='.android-tools\local.pass'
if(!(Test-Path $key)){
    if(Test-Path $secret){throw 'Check existing signing files before generating a new key'}
    python -c "import secrets,pathlib;pathlib.Path('.android-tools/local.pass').write_text(secrets.token_hex(32))"
    Invoke-DueMateTool 'keytool' @('-genkeypair','-keystore',$key,'-storepass:file',$secret,'-alias','duemate','-dname','CN=DueMate Local','-keyalg','RSA','-keysize','3072','-validity','10000')
}
Invoke-DueMateTool 'java' @('-jar',"$tools\lib\apksigner.jar",'sign','--ks',$key,'--ks-pass',"file:$secret",'--out',"$out\DueMate.apk","$out\aligned.apk")
Invoke-DueMateTool 'java' @('-jar',"$tools\lib\apksigner.jar",'verify','--verbose',"$out\DueMate.apk")
Copy-Item "$out\DueMate.apk" DueMate.apk
Write-Output 'Built DueMate.apk'
