$ErrorActionPreference = "Stop"

$javac = "C:\Program Files\Java\jdk-21\bin\javac.exe"
$jar   = "C:\Program Files\Java\jdk-21\bin\jar.exe"

$base    = "C:\Users\PC\Desktop\ThunderCerebro\creator\lab\ThunderLink\paper"
$libRoot = "C:\Users\PC\Desktop\ThunderCerebro\creator\lib"
$outDir  = "C:\Users\PC\Desktop\ThunderCerebro\creator\output\plugins"
$binDir  = Join-Path $base "bin"

if (Test-Path $binDir) { Remove-Item -Recurse -Force $binDir }
New-Item -ItemType Directory -Force -Path $binDir, $outDir | Out-Null

$cp = @(
    "$libRoot\paper-api-1.21.1.jar",
    "$libRoot\floodgate-spigot.jar",
    "$libRoot\adventure-api-4.17.0.jar",
    "$libRoot\adventure-key-4.17.0.jar",
    "$libRoot\velocity-deps\examination-api-1.3.0.jar",
    "$libRoot\bungeecord-chat-1.20-R0.2.jar"
) -join ";"

$sources = Get-ChildItem -Path (Join-Path $base "src") -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }

& $javac --release 21 -encoding UTF-8 -cp $cp -d $binDir $sources
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Copy-Item -Path (Join-Path $base "resources\*") -Destination $binDir -Recurse -Force

$outJar = Join-Path $outDir "ThunderLink-Paper-1.0.0.jar"
& $jar cf $outJar -C $binDir .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Output "BUILD_OK: $outJar"
