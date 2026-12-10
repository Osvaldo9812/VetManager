#Requires -Version 7.0
[CmdletBinding()]
param([Parameter(Mandatory)][string]$Directory,[switch]$LocalTls)
$ErrorActionPreference='Stop'
if(-not $IsWindows){throw 'This secret generator targets Windows 11 / Docker Desktop. On Linux use a secret provider or restrictive UID-based ACLs.'}
$destination=[IO.Path]::GetFullPath($Directory)
if(Test-Path -LiteralPath $destination){
 if(Get-ChildItem -LiteralPath $destination -Force){throw 'Directory must be empty: existing secrets are never overwritten.'}
}else{New-Item -ItemType Directory -Path $destination | Out-Null}
if($IsWindows){
 $identity=[Security.Principal.WindowsIdentity]::GetCurrent().Name
 & icacls.exe $destination /inheritance:r /grant:r "${identity}:(OI)(CI)F" 'SYSTEM:(OI)(CI)F' | Out-Null
 if($LASTEXITCODE -ne 0){throw 'Cannot protect secret directory ACL.'}
}
function Write-Private([string]$name,[string]$value){
 [IO.File]::WriteAllText((Join-Path $destination $name),$value,[Text.UTF8Encoding]::new($false))
}
foreach($name in @('db_root_password','db_app_password','db_migrator_password','db_backup_password','bootstrap_password')){
 $value=[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)).TrimEnd('=').Replace('+','-').Replace('/','_')
 Write-Private $name $value
}
Write-Private 'jwt_key' ([Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)))
if($LocalTls){
 $rsa=[Security.Cryptography.RSA]::Create(3072)
 try{
  $request=[Security.Cryptography.X509Certificates.CertificateRequest]::new('CN=localhost',$rsa,[Security.Cryptography.HashAlgorithmName]::SHA256,[Security.Cryptography.RSASignaturePadding]::Pkcs1)
  $san=[Security.Cryptography.X509Certificates.SubjectAlternativeNameBuilder]::new()
  $san.AddDnsName('localhost');$san.AddIpAddress([Net.IPAddress]::Loopback);$san.AddIpAddress([Net.IPAddress]::IPv6Loopback)
  $request.CertificateExtensions.Add($san.Build())
  $certificate=$request.CreateSelfSigned([DateTimeOffset]::UtcNow.AddMinutes(-5),[DateTimeOffset]::UtcNow.AddDays(30))
  try{Write-Private 'tls.crt' $certificate.ExportCertificatePem();Write-Private 'tls.key' $rsa.ExportPkcs8PrivateKeyPem()}finally{$certificate.Dispose()}
 }finally{$rsa.Dispose()}
}
Write-Output 'Generated private files without displaying values. Local TLS is self-signed and is not installed in a trust store.'
