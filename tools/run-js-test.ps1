# Roda o teste do script de foco no Edge sem janela.
$root = Split-Path $PSScriptRoot -Parent
$edge = "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe"
if (-not (Test-Path $edge)) { $edge = "$env:ProgramFiles\Microsoft\Edge\Application\msedge.exe" }
$tmp = Join-Path $env:TEMP "tvnav-test-$PID"
New-Item -ItemType Directory -Force $tmp | Out-Null
$url = 'file:///' + ($root -replace '\\', '/') + '/tools/spatialnav-test.html'
$p = Start-Process $edge -ArgumentList '--headless=new', '--disable-gpu', '--no-first-run', "--user-data-dir=$tmp\profile", '--window-size=1000,800', '--virtual-time-budget=3000', '--dump-dom', $url -RedirectStandardOutput "$tmp\dom.html" -RedirectStandardError "$tmp\err.txt" -PassThru
$p.WaitForExit(60000) | Out-Null
Select-String -Path "$tmp\dom.html" -Pattern '<pre id="out">[^<]*' | ForEach-Object { $_.Matches.Value }
