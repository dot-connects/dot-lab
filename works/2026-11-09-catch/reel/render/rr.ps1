param([string]$page, [int]$n, [string]$out)
$p = Start-Process node -ArgumentList @("render.mjs", "`"$page`"", $n, $out) -PassThru -NoNewWindow -WorkingDirectory "C:\DC\DD\dot-lab\works\2026-11-09-catch\reel\render"
$p.PriorityClass = 'BelowNormal'; $p.ProcessorAffinity = 0xC0
$p.WaitForExit()
