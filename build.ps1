param(
    [string]$JdkHome = "D:\zulu25",
    [string]$Version = "1.0.0"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$out = Join-Path $root "out"
$stage = Join-Path $root "stage"
$jarPath = Join-Path $root "simpleterminal-$Version.jar"
$mc = Join-Path $root "tools\minecraft-1.7.10-srg.jar"
$forge = Join-Path $root "tools\forge-1.7.10-srg.jar"
$netty = "C:\Users\lenovo\AppData\Roaming\PrismLauncher\libraries\io\netty\netty-all\4.0.10.Final\netty-all-4.0.10.Final.jar"
$nei = "C:\Users\lenovo\AppData\Roaming\PrismLauncher\instances\GT_New_Horizons_2.9.2_Java_17-26\.minecraft\mods\NotEnoughItems-2.8.176-GTNH.jar"

if (-not (Test-Path "$JdkHome\bin\javac.exe")) { throw "javac not found: $JdkHome\bin\javac.exe" }
if (-not (Test-Path $mc)) { throw "missing $mc (run the remap step first)" }
if (-not (Test-Path $forge)) { throw "missing $forge (run the remap step first)" }
if (-not (Test-Path $netty)) { throw "missing $netty" }

Remove-Item $out, $stage -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $out, $stage | Out-Null

$files = @()
$files += Get-ChildItem (Join-Path $root "stub") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$files += Get-ChildItem (Join-Path $root "src") -Recurse -Filter *.java | ForEach-Object { $_.FullName }

Write-Host "compiling $($files.Count) file(s)..."
& "$JdkHome\bin\javac.exe" --release 8 -nowarn -cp "$mc;$forge;$netty;$nei" -d $out @files
if ($LASTEXITCODE -ne 0) { throw "javac failed with exit code $LASTEXITCODE" }

Copy-Item (Join-Path $out "com") (Join-Path $stage "com") -Recurse
Copy-Item (Join-Path $root "src\assets") (Join-Path $stage "assets") -Recurse
Copy-Item (Join-Path $root "src\mcmod.info") (Join-Path $stage "mcmod.info") -Force
$mcmod = Join-Path $stage "mcmod.info"
$mcmodText = [IO.File]::ReadAllText($mcmod)
$mcmodText = [regex]::Replace($mcmodText, '"version"\s*:\s*"[^"]*"', '"version": "' + $Version + '"')
[IO.File]::WriteAllText($mcmod, $mcmodText, (New-Object System.Text.UTF8Encoding($false)))

Remove-Item $jarPath -Force -ErrorAction SilentlyContinue
& "$JdkHome\bin\jar.exe" cf $jarPath -C $stage .
if ($LASTEXITCODE -ne 0) { throw "jar failed with exit code $LASTEXITCODE" }

Write-Host "built: $jarPath"



