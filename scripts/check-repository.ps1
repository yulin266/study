param()
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$problems = [System.Collections.Generic.List[string]]::new()
Push-Location $repoRoot
try {
    $files = @(rg --files --hidden -g '!.git/**' -g '!.local/**' -g '!**/target/**' -g '!**/out/**')
    if ($LASTEXITCODE -ne 0) { throw '无法枚举文件，请先安装 ripgrep (rg)。' }
    foreach ($relative in $files) {
        $full = Join-Path $repoRoot $relative
        if ($relative -match '(^|[\\/])(\.idea|\.obsidian|\.smarttomcat)([\\/]|$)' -or $relative -match '\.(class|jar|exe|zip|log|pid|iml)$') {
            $problems.Add("不应发布的本地文件：$relative")
        }
        if ($relative -match '\.md$') {
            $content = [System.IO.File]::ReadAllText($full)
            # 代码块中的 Markdown、占位链接不作为文档实际链接。
            $content = [regex]::Replace($content, '(?ms)^\s*```[^\r\n]*\r?\n.*?^\s*```\s*$', '')
            foreach ($match in [regex]::Matches($content, '!?\[[^\]\r\n]*\]\(([^)\r\n]+)\)')) {
                $destination = $match.Groups[1].Value.Trim()
                if ($destination -match '^(https?:|mailto:|data:|#)') { continue }
                $destination = ($destination -split '\s+"', 2)[0].Trim('<', '>')
                $destination = [uri]::UnescapeDataString(($destination -split '#', 2)[0])
                if (!$destination) { continue }
                $target = Join-Path (Split-Path -Parent $full) $destination
                if (!(Test-Path -LiteralPath $target)) { $problems.Add("失效链接：$relative -> $destination") }
            }
            if ($content -match '!\[\[') { $problems.Add("Obsidian 图片引用尚未转换：$relative") }
        }
        if ((Split-Path -Leaf $relative) -eq 'pom.xml') {
            try { $null = [xml][System.IO.File]::ReadAllText($full) }
            catch { $problems.Add("POM XML 无效：$relative") }
        }
        if ($relative -match '\.java$') {
            $java = [System.IO.File]::ReadAllText($full)
            $package = [regex]::Match($java, '(?m)^package\s+([\w.]+);')
            if ($package.Success) {
                $expected = ($package.Groups[1].Value -replace '\.', '/') + '/' + (Split-Path -Leaf $relative)
                if (!($relative.Replace('\', '/').EndsWith($expected))) { $problems.Add("Java 包路径不一致：$relative") }
            }
        }
        if ($relative -match '^examples[\\/]01-frontend[\\/].*\.html$') {
            $html = [System.IO.File]::ReadAllText($full)
            $html = [regex]::Replace($html, '(?s)<!--.*?-->', '')
            foreach ($match in [regex]::Matches($html, '(?:href|src)="([^"#]+)"')) {
                $destination = $match.Groups[1].Value
                if ($destination -match '^(https?:|data:|/)') { continue }
                if (!(Test-Path -LiteralPath (Join-Path (Split-Path -Parent $full) $destination))) {
                    $problems.Add("静态资源缺失：$relative -> $destination")
                }
            }
        }
    }
    if ($problems.Count -gt 0) {
        $problems | ForEach-Object { Write-Host $_ -ForegroundColor Red }
        throw "发现 $($problems.Count) 个问题。"
    }
    Write-Host "检查通过：$($files.Count) 个文件；文档链接、POM、Java 包路径与前端资源正常。"
} finally {
    Pop-Location
}
