# Syncs this folder with the GitHub repo through the GitHub API, without git on this computer.
# Every push to main makes GitHub Actions build the APK (see .github/workflows/build.yml).
# Usage:
#   .\scripts\github.ps1                                   status: what differs between this folder and GitHub
#   .\scripts\github.ps1 push -Message "what I changed"   sends local changes as one commit (triggers a build)
#   .\scripts\github.ps1 pull                              brings back changes made on GitHub
#   .\scripts\github.ps1 build                             state of the last APK build + download link
# Conflict (file changed on both sides): nothing is overwritten. Pick the winner with -Force:
#   pull -Force : GitHub wins (the local copy is saved in .backup\)
#   push -Force : this folder wins
# -Files a,b limits the action to these paths (e.g. -Files CLAUDE.md,app/build.gradle.kts).
# Excluded: everything .gitignore excludes (.env in particular), plus .github-sync.json and .backup\.
param(
  [Parameter(Position = 0)][ValidateSet("status", "push", "pull", "build")][string]$Action = "status",
  [string]$Message = "Update FocusGuard",
  [string[]]$Files = @(),
  [switch]$Force
)
$ErrorActionPreference = "Stop"
. "$PSScriptRoot\load-env.ps1"
$Repo = Get-Cfg "GITHUB_REPO" -Required
$Branch = "main"
$Api = "https://api.github.com/repos/$Repo"
$H = @{ Authorization = "Bearer $(Get-Cfg 'GITHUB_TOKEN' -Required)"; Accept = "application/vnd.github+json"; "User-Agent" = "focusguard-sync" }
$StateFile = Join-Path $Root ".github-sync.json"   # last synced version of each file

function Invoke-Gh([string]$Method, [string]$Path, $Body = $null) {
  $p = @{ Method = $Method; Uri = "$Api/$Path"; Headers = $H }
  if ($null -ne $Body) { $p.ContentType = "application/json"; $p.Body = [Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 10 -Compress)) }
  Invoke-RestMethod @p
}

# --- build: last workflow run and latest release
if ($Action -eq "build") {
  $runs = Invoke-Gh GET "actions/runs?per_page=1"
  if (-not $runs.workflow_runs) { "No build yet. Send the code first: .\scripts\github.ps1 push"; return }
  $r = $runs.workflow_runs[0]
  $state = if ($r.status -ne "completed") { "RUNNING ($($r.status))" } else { "$($r.conclusion)".ToUpper() }
  "Last build #$($r.run_number): $state  ($($r.display_title))"
  "  Details: $($r.html_url)"
  try {
    $rel = Invoke-Gh GET "releases/latest"
    "Latest APK: $($rel.tag_name)"
    "  On the phone, open: https://github.com/$Repo/releases/latest"
  } catch { "No APK published yet." }
  return
}

# --- Exclusions: .gitignore rules (enough of the syntax: *, folder/, !negation, paths with /)
$Rules = @(".git/", ".github-sync.json", ".backup/")
$gi = Join-Path $Root ".gitignore"
if (Test-Path $gi) { $Rules += @(Get-Content $gi | ForEach-Object { $_.Trim() } | Where-Object { $_ -and -not $_.StartsWith("#") }) }
function Test-Ignored([string]$Rel) {
  $segs = $Rel.Split("/"); $ign = $false
  foreach ($r in $Rules) {
    $neg = $r.StartsWith("!"); $pat = $r.TrimStart("!")
    $dirOnly = $pat.EndsWith("/"); $pat = $pat.Trim("/")
    $hit = $false
    if ($pat.Contains("/")) { $hit = ($Rel -like $pat) -or ($Rel -like "$pat/*") }
    else {
      $n = if ($dirOnly) { $segs.Count - 1 } else { $segs.Count }
      for ($i = 0; $i -lt $n; $i++) { if ($segs[$i] -like $pat) { $hit = $true; break } }
    }
    if ($hit) { $ign = -not $neg }
  }
  return $ign
}

# Same fingerprint as git (SHA-1 of "blob <size>\0<content>")
function Get-BlobSha([byte[]]$Bytes) {
  $pre = [Text.Encoding]::ASCII.GetBytes("blob $($Bytes.Length)`0")
  $sha = [Security.Cryptography.SHA1]::Create()
  [void]$sha.TransformBlock($pre, 0, $pre.Length, $null, 0)
  [void]$sha.TransformFinalBlock($Bytes, 0, $Bytes.Length)
  ($sha.Hash | ForEach-Object { $_.ToString("x2") }) -join ""
}

function Get-LocalFiles {
  $m = @{}
  Get-ChildItem -LiteralPath $Root -Recurse -File -Force | ForEach-Object {
    $rel = $_.FullName.Substring($Root.Length + 1) -replace '\\', '/'
    if (-not (Test-Ignored $rel)) { $m[$rel] = Get-BlobSha ([IO.File]::ReadAllBytes($_.FullName)) }
  }
  return $m
}

# A brand-new GitHub repo has no commit, and the Git Data API refuses to work on it.
# The contents API can make the first commit, so README.md goes first.
function Initialize-EmptyRepo {
  $readme = Join-Path $Root "README.md"
  $bytes = if (Test-Path $readme) { [IO.File]::ReadAllBytes($readme) } else { [Text.Encoding]::UTF8.GetBytes("# FocusGuard`n") }
  Invoke-Gh PUT "contents/README.md" @{ message = "Initial commit"; content = [Convert]::ToBase64String($bytes) } | Out-Null
  Write-Host "The GitHub repo was empty: first commit created with README.md."
}

function Get-Remote {
  try { $head = (Invoke-Gh GET "git/ref/heads/$Branch").object.sha }
  catch {
    $code = 0; try { $code = [int]$_.Exception.Response.StatusCode } catch {}
    if ($code -ne 404 -and $code -ne 409) { throw }
    Initialize-EmptyRepo
    $head = (Invoke-Gh GET "git/ref/heads/$Branch").object.sha
  }
  $c = Invoke-Gh GET "git/commits/$head"
  $t = Invoke-Gh GET "git/trees/$($c.tree.sha)?recursive=1"
  if ($t.truncated) { throw "GitHub tree too large (truncated answer)." }
  $m = @{}
  foreach ($e in $t.tree) { if ($e.type -eq "blob" -and -not (Test-Ignored $e.path)) { $m[$e.path] = $e.sha } }
  return @{ Head = $head; Tree = $c.tree.sha; Files = $m }
}

function Read-State {
  $m = @{}
  if (Test-Path $StateFile) { (Get-Content $StateFile -Raw | ConvertFrom-Json).PSObject.Properties | ForEach-Object { $m[$_.Name] = $_.Value } }
  return $m
}
function Save-State($m) {
  $o = [ordered]@{}
  $m.Keys | Sort-Object | ForEach-Object { $o[$_] = $m[$_] }
  [IO.File]::WriteAllText($StateFile, ([pscustomobject]$o | ConvertTo-Json), (New-Object Text.UTF8Encoding $false))
}

# --- Three-way comparison: this folder (L), GitHub (R), last synced version (B)
$Local = Get-LocalFiles
$Remote = Get-Remote
$State = Read-State
$all = @($Local.Keys) + @($Remote.Files.Keys) + @($State.Keys) | Sort-Object -Unique
$items = @(foreach ($p in $all) {
  $l = $Local[$p]; $r = $Remote.Files[$p]
  if ($l -eq $r) { if ($null -ne $l) { $State[$p] = $l } else { $State.Remove($p) }; continue }
  if ($State.ContainsKey($p)) {
    $b = $State[$p]
    $kind = if ($l -eq $b) { "github" } elseif ($r -eq $b) { "local" } else { "conflict" }
  } else {
    $kind = if ($null -eq $r) { "local" } elseif ($null -eq $l) { "github" } else { "conflict" }
  }
  [pscustomobject]@{ Path = $p; Kind = $kind; L = $l; R = $r }
})
Save-State $State

function Format-Item($i) {
  switch ($i.Kind) {
    "local"  { $lab = "TO PUSH"; $d = if ($null -eq $i.L) { "deleted here" } elseif ($null -eq $i.R) { "new here" } else { "changed here" } }
    "github" { $lab = "TO PULL"; $d = if ($null -eq $i.R) { "deleted on GitHub" } elseif ($null -eq $i.L) { "new on GitHub" } else { "changed on GitHub" } }
    default  { $lab = "CONFLICT"; $d = "different on both sides" }
  }
  "  {0,-10} {1}  ({2})" -f $lab, $i.Path, $d
}

$sel = @($items)
if ($Files.Count -gt 0) {
  $want = @($Files | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() -replace '\\', '/' } | Where-Object { $_ })
  $sel = @($items | Where-Object { $want -contains $_.Path })
}

if ($Action -eq "status") {
  if ($items.Count -eq 0) { "Up to date: this folder and GitHub ($Repo, $Branch) are identical."; return }
  "Differences between this folder and GitHub ($Repo, $Branch):"
  $items | ForEach-Object { Format-Item $_ }
  if (@($items | Where-Object Kind -eq "local").Count) { "-> .\scripts\github.ps1 push -Message `"...`"" }
  if (@($items | Where-Object Kind -eq "github").Count) { "-> .\scripts\github.ps1 pull" }
  if (@($items | Where-Object Kind -eq "conflict").Count) { "-> conflict: pull -Force -Files <path> (GitHub wins) or push -Force -Files <path> (this folder wins)" }
  return
}

if ($Action -eq "pull") {
  $todo = @($sel | Where-Object { $Force -or $_.Kind -eq "github" })
  if ($todo.Count -eq 0) { "Nothing to pull." }
  $backup = Join-Path $Root (".backup\" + (Get-Date -Format "yyyyMMdd-HHmmss"))
  foreach ($i in $todo) {
    $dest = Join-Path $Root ($i.Path -replace '/', '\')
    if ($null -ne $i.L) {
      $bk = Join-Path $backup ($i.Path -replace '/', '\')
      New-Item -ItemType Directory -Force (Split-Path -Parent $bk) | Out-Null
      Copy-Item -LiteralPath $dest $bk
    }
    if ($null -eq $i.R) {
      Remove-Item -LiteralPath $dest
      $State.Remove($i.Path)
      "  x  $($i.Path) (deleted, as on GitHub)"
    } else {
      $bytes = [Convert]::FromBase64String(((Invoke-Gh GET "git/blobs/$($i.R)").content -replace '\s', ''))
      New-Item -ItemType Directory -Force (Split-Path -Parent $dest) | Out-Null
      [IO.File]::WriteAllBytes($dest, $bytes)
      $State[$i.Path] = $i.R
      "  <- $($i.Path)"
    }
  }
  Save-State $State
  if (Test-Path $backup) { "Replaced local copies saved in $backup" }
  $left = @($sel | Where-Object { -not $Force -and $_.Kind -eq "conflict" })
  if ($left.Count) { "Conflicts not handled (nothing overwritten):"; $left | ForEach-Object { Format-Item $_ } }
  return
}

# --- push
$blocking = @($sel | Where-Object { $_.Kind -ne "local" })
if ($blocking.Count -and -not $Force) {
  "Nothing sent: GitHub has changes this folder does not have."
  $blocking | ForEach-Object { Format-Item $_ }
  "Run .\scripts\github.ps1 pull first (or add -Force to overwrite GitHub)."
  exit 1
}
$todo = @($sel)
if ($todo.Count -eq 0) { "Nothing to push: this folder and GitHub are identical."; return }
$entries = @(foreach ($i in $todo) {
  if ($null -eq $i.L) { @{ path = $i.Path; mode = "100644"; type = "blob"; sha = $null } }
  else {
    $bytes = [IO.File]::ReadAllBytes((Join-Path $Root ($i.Path -replace '/', '\')))
    $blob = Invoke-Gh POST "git/blobs" @{ content = [Convert]::ToBase64String($bytes); encoding = "base64" }
    @{ path = $i.Path; mode = "100644"; type = "blob"; sha = $blob.sha }
  }
})
$tree = Invoke-Gh POST "git/trees" @{ base_tree = $Remote.Tree; tree = $entries }
$commit = Invoke-Gh POST "git/commits" @{ message = $Message; tree = $tree.sha; parents = @($Remote.Head) }
try { Invoke-Gh PATCH "git/refs/heads/$Branch" @{ sha = $commit.sha; force = $false } | Out-Null }
catch { "GitHub changed during the push: nothing was modified. Run the command again."; exit 1 }
foreach ($i in $todo) {
  if ($null -eq $i.L) { $State.Remove($i.Path); "  x  $($i.Path) (deleted on GitHub)" } else { $State[$i.Path] = $i.L; "  -> $($i.Path)" }
}
Save-State $State
"Commit $($commit.sha.Substring(0,7)) pushed to $Repo ($Branch)."
"GitHub is building the APK (about 5 minutes). Check with: .\scripts\github.ps1 build"
