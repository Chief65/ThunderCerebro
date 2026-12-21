$ErrorActionPreference = "Stop"
$root   = "C:\Users\PC\Desktop\ThunderCerebro\creator\lab\ThunderProbe"
$bin    = "$root\bin"
$outDir = "C:\Users\PC\Desktop\ThunderCerebro\creator\output\plugins"
$outJar = "$outDir\ThunderProbe-1.0.0.jar"
$jdkBin = "C:\Program Files\Java\jdk-21\bin"
$javac  = Join-Path $jdkBin "javac.exe"
$jarExe = Join-Path $jdkBin "jar.exe"

New-Item -ItemType Directory -Path $outDir -Force | Out-Null
if (Test-Path $bin) { Remove-Item $bin -Recurse -Force }
New-Item -ItemType Directory -Path $bin -Force | Out-Null

$jars = @()
$jars += (Get-ChildItem "C:\Users\PC\Desktop\ThunderCerebro\creator\lib\*.jar" | ForEach-Object { $_.FullName })
$jars += (Get-ChildItem "C:\Users\PC\Desktop\ThunderCerebro\creator\lib\paper-runtime-deps\*.jar" | ForEach-Object { $_.FullName })
$jars += "C:\Users\PC\Desktop\ThunderCerebro\creator\lib\velocity-deps\gson-2.11.0.jar"
$cp = $jars -join ";"

$sources = Get-ChildItem "$root\src" -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }
Write-Host "Compilando $($sources.Count) archivos Java con JDK 21..."
& $javac --release 21 -proc:none -encoding UTF-8 -cp $cp -d $bin $sources
if ($LASTEXITCODE -ne 0) { throw "Error de compilacion en ThunderProbe" }

Copy-Item "$root\resources\*" $bin -Recurse -Force
& $jarExe cf $outJar -C $bin .
if ($LASTEXITCODE -ne 0) { throw "Error al empaquetar $outJar" }

Get-Item $outJar | Select-Object FullName, Length, LastWriteTime
