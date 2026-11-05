# Render A4 catalog thumbnails from the generated HTML templates using Microsoft Edge.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$edge = 'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
if (-not (Test-Path -LiteralPath $edge)) { $edge = 'C:\Program Files\Google\Chrome\Application\chrome.exe' }
if (-not (Test-Path -LiteralPath $edge)) { throw 'Edge or Chrome is required to render template previews' }
$output = Join-Path $root 'src/main/resources/static/resume-template-previews'
New-Item -ItemType Directory -Path $output -Force | Out-Null
$temporary = Join-Path $root 'tmp-cv-previews'
New-Item -ItemType Directory -Path $temporary -Force | Out-Null
$portrait = [Convert]::ToBase64String([IO.File]::ReadAllBytes((Join-Path $root 'docs/cv-templates/sample-portrait.jpg')))
foreach ($code in @('heritage-brown', 'executive-navy', 'atelier-sage', 'modern-graphite')) {
    $html = Get-Content -Raw -Encoding utf8 -LiteralPath (Join-Path $root "docs/cv-templates/$code.html")
    $html = $html.Replace('<img data-avatar-url="avatarUrl" alt="Ảnh đại diện">', '<img data-avatar-url="avatarUrl" alt="Ảnh đại diện" src="data:image/jpeg;base64,' + $portrait + '">')
    $document = '<!doctype html><html><head><meta charset="utf-8"><style>html,body{margin:0;padding:0;overflow:hidden}</style></head><body>' + $html + '</body></html>'
    $source = Join-Path $temporary "$code.html"
    [IO.File]::WriteAllText($source, $document, [Text.UTF8Encoding]::new($false))
    $target = Join-Path $output "$code.png"
    $profile = Join-Path $temporary "profile-$code"
    $url = [Uri]::new($source).AbsoluteUri
    & $edge --headless --disable-gpu --no-sandbox --disable-extensions --hide-scrollbars --no-first-run --user-data-dir=$profile --screenshot=$target --window-size=794,1123 $url 2>$null | Out-Null
    if (-not (Test-Path -LiteralPath $target)) { throw "Preview rendering failed: $code" }
    Write-Output $target
}
