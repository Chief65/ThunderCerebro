$ErrorActionPreference = "Stop"

$javac = "C:\Program Files\Java\jdk-21\bin\javac.exe"
$jar   = "C:\Program Files\Java\jdk-21\bin\jar.exe"

$base    = "C:\Users\PC\Desktop\ThunderCerebro\creator\lab\ThunderLink\velocity"
$libRoot = "C:\Users\PC\Desktop\ThunderCerebro\creator\lib"
$outDir  = "C:\Users\PC\Desktop\ThunderCerebro\creator\output\plugins"
$binDir  = Join-Path $base "bin"

if (Test-Path $binDir) { Remove-Item -Recurse -Force $binDir }
New-Item -ItemType Directory -Force -Path $binDir, $outDir | Out-Null

$cp = @(
    "$libRoot\velocity-api-3.4.0-SNAPSHOT.jar",
    "$libRoot\adventure-api-4.17.0.jar",
    "$libRoot\adventure-key-4.17.0.jar",
    "$libRoot\velocity-deps\examination-api-1.3.0.jar",
    "$libRoot\floodgate-spigot.jar",
    "$libRoot\velocity-deps\guice-7.0.0.jar",
    "$libRoot\velocity-deps\jakarta.inject-api-2.0.1.jar",
    "$libRoot\velocity-deps\javax.inject-1.jar",
    "$libRoot\velocity-deps\slf4j-api-2.0.16.jar",
    "$libRoot\velocity-deps\guava-33.3.1-jre.jar",
    "$libRoot\velocity-deps\gson-2.11.0.jar"
) -join ";"

$sources = Get-ChildItem -Path (Join-Path $base "src") -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }

& $javac --release 21 -encoding UTF-8 -cp $cp -d $binDir $sources
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Copy-Item -Path (Join-Path $base "resources\*") -Destination $binDir -Recurse -Force

$outJar = Join-Path $outDir "ThunderLink-Velocity-1.0.0.jar"
& $jar cf $outJar -C $binDir .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Output "BUILD_OK: $outJar"
