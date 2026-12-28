import { execFileSync } from 'node:child_process'

// DPAPI binds the saved pairing key to this Windows user.
export function loadKey() {
  const script = `
    $ErrorActionPreference = 'Stop'
    Add-Type -AssemblyName System.Security
    $path = Join-Path $env:LOCALAPPDATA 'CodexMeter.key'
    if (!(Test-Path -LiteralPath $path)) {
      $bytes = New-Object byte[] 32
      [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
      $sealed = [Security.Cryptography.ProtectedData]::Protect($bytes,$null,'CurrentUser')
      [IO.File]::WriteAllBytes($path,$sealed)
    }
    $bytes = [Security.Cryptography.ProtectedData]::Unprotect([IO.File]::ReadAllBytes($path),$null,'CurrentUser')
    [Convert]::ToBase64String($bytes)
  `
  return Buffer.from(execFileSync('powershell.exe', ['-NoProfile','-NonInteractive','-Command',script],
    {encoding:'utf8',windowsHide:true}).trim(), 'base64')
}
