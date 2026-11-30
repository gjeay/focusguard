# Loads the .env file at the project root into $script:Cfg (hashtable). Usage: . .\scripts\load-env.ps1
$Root = Split-Path -Parent $PSScriptRoot
$script:Cfg = @{}
$envFile = Join-Path $Root ".env"
if (-not (Test-Path $envFile)) { throw ".env not found. Copy .env.example to .env and fill it in." }
Get-Content $envFile -Encoding UTF8 | ForEach-Object {
  if ($_ -match '^\s*([A-Z0-9_]+)\s*=\s*(.*)\s*$') { $script:Cfg[$Matches[1]] = $Matches[2].Trim() }
}
function Get-Cfg($name, [switch]$Required) {
  $v = $script:Cfg[$name]
  if ($Required -and [string]::IsNullOrWhiteSpace($v)) { throw "$name is missing in .env" }
  return $v
}
