# Run a command BelowNormal on two logical threads (heavy-job rule): low.ps1 <exe> <args...>
$exe = $args[0]; $rest = $args[1..($args.Count - 1)]
$p = Start-Process $exe -ArgumentList $rest -PassThru -NoNewWindow
$p.PriorityClass = 'BelowNormal'; $p.ProcessorAffinity = 0xC0
$p.WaitForExit(); exit $p.ExitCode
