# On the computer, for the repo owner. Builds, pushes, and publishes a GitHub release. Every car with the app must then update.
. "$PSScriptRoot\common.ps1"
Set-Location $Root
if (-not (Test-Path (Join-Path $Root 'keys\alpha-home.jks'))) { Stop-With 'ไม่มีกุญแจใน keys จอรถจะไม่รับอัปเดตที่เซ็นด้วยกุญแจอื่น' }
if (Invoke-Native 'git' @('status', '--porcelain')) { Stop-With 'ยังมีไฟล์ที่ไม่ได้ commit ให้ commit ก่อน' }
# What is new, for drivers: a "## ไทย" and a "## English" list. The app shows the part in the unit's language.
$file = Join-Path $Root 'release-notes.md'
$notes = [IO.File]::ReadAllText($file).Replace("`r", '').Trim()
if ($notes -notmatch '(?m)^## ไทย$' -or $notes -notmatch '(?m)^## English$') { Stop-With 'release-notes.md ต้องมีหัวข้อ ## ไทย และ ## English' }
$last = (Invoke-Native 'gh' @('release', 'view', '--json', 'body', '--jq', '.body')) -join "`n"
if ($last.Trim() -eq $notes) { Stop-With 'release-notes.md ยังเป็นของรอบที่แล้ว แก้ให้ตรงกับรอบนี้ก่อน' }
& "$PSScriptRoot\build.ps1"
if ($LASTEXITCODE) { exit 1 }
# Versions before 2026.12.29 refuse an update over 50 MB, and then download it again every ten minutes.
if ((Get-Item $Apk).Length -gt 49800000) { Stop-With "ไฟล์ใหญ่ $((Get-Item $Apk).Length) ไบต์ แอปรุ่นเก่ารับอัปเดตได้ไม่เกิน 50 MB ลดขนาดภาพก่อน" }
$info = "$(Invoke-Native "$Sdk\build-tools\34.0.0\aapt2.exe" @('dump', 'badging', $Apk))"
if ($info -notmatch "versionName='([\d.]+)'") { Stop-With 'อ่านเลขเวอร์ชันไม่ได้' }
if (-not $Matches[1].StartsWith("$([DateTime]::UtcNow.Year).")) { Stop-With "เลขเวอร์ชันผิดปี: $($Matches[1])" }
$tag = "v$($Matches[1])"
$o = Invoke-Native 'git' @('push', 'origin', 'HEAD'); if ($script:Code) { Stop-With "push ไม่สำเร็จ: $o" }
$sha = "$(Invoke-Native 'git' @('rev-parse', 'HEAD'))".Trim()
$o = Invoke-Native 'gh' @('release', 'create', $tag, $Apk, '--title', $tag, '--notes-file', $file, '--target', $sha)
if ($script:Code) { Stop-With "สร้าง release ไม่สำเร็จ: $o" }
Good "เผยแพร่ $tag แล้ว: $o"
