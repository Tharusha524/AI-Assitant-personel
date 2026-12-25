<#
  Builds LifePilot with all caches and temp files kept OFF the C: drive (it is full on this machine).

  Usage:
    .\build.ps1                                  # assembleDebug
    .\build.ps1 testDebugUnitTest                # unit tests
    .\build.ps1 assembleDebug installDebug       # build and install on the connected phone
    .\build.ps1 connectedDebugAndroidTest        # instrumented tests on the connected phone

  Change the paths below if the toolchain moves.
#>
param([Parameter(ValueFromRemainingArguments = $true)][string[]]$Tasks = @('assembleDebug'))

$env:JAVA_HOME         = 'E:\jdk17\jdk-17.0.20+8'
$env:GRADLE_USER_HOME  = 'E:\gradle-home'
$env:ANDROID_HOME      = 'E:\android'
$env:ANDROID_USER_HOME = 'E:\android-user-home'

$tmp = 'D:\tmp\lifepilot-build'
New-Item -ItemType Directory -Force $tmp | Out-Null
$env:TEMP = $tmp
$env:TMP  = $tmp
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

$jvmArgs = "-Xmx3g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8 -Djava.io.tmpdir=$($tmp -replace '\\','/')"
& "$PSScriptRoot\gradlew.bat" "-Dorg.gradle.jvmargs=$jvmArgs" @Tasks
exit $LASTEXITCODE
