$ErrorActionPreference = "Stop"

$JdkHome = $env:JAVA_HOME
if ([string]::IsNullOrWhiteSpace($JdkHome)) {
    throw "JAVA_HOME is not set."
}

$Javac = Join-Path $JdkHome "bin\javac.exe"
$Java = Join-Path $JdkHome "bin\java.exe"
if (-not (Test-Path -LiteralPath $Javac) -or -not (Test-Path -LiteralPath $Java)) {
    throw "JAVA_HOME does not contain a complete JDK."
}

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$OutDir = Join-Path $ProjectRoot "build\test-classes"

$ProjectFull = [System.IO.Path]::GetFullPath($ProjectRoot).TrimEnd('\', '/') +
    [System.IO.Path]::DirectorySeparatorChar
$OutFull = [System.IO.Path]::GetFullPath($OutDir)
if (-not $OutFull.StartsWith($ProjectFull, [System.StringComparison]::OrdinalIgnoreCase)) {
    throw "Refusing to remove a path outside the project: $OutFull"
}

if (Test-Path -LiteralPath $OutDir) {
    Remove-Item -LiteralPath $OutDir -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

& $Javac -encoding UTF-8 -d $OutDir `
    (Join-Path $ProjectRoot "src\com\yaozheng\monthendataoff\MonthEndCalculator.java") `
    (Join-Path $PSScriptRoot "MonthEndCalculatorTest.java")
if ($LASTEXITCODE -ne 0) {
    throw "Test compilation failed."
}

& $Java -cp $OutDir MonthEndCalculatorTest
if ($LASTEXITCODE -ne 0) {
    throw "Tests failed."
}
