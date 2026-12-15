[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidatePattern('^[0-9a-fA-F]{40}$')]
    [string]$ImageTag,

    [string]$EnvFile
)

$ErrorActionPreference = 'Stop'
if (-not $EnvFile) {
    $EnvFile = Join-Path $PSScriptRoot '.env.demo'
}

$composeFile = Join-Path $PSScriptRoot 'compose.release.yaml'
$envPath = (Resolve-Path -LiteralPath $EnvFile).Path
$composeArgs = @('compose', '--env-file', $envPath, '-f', $composeFile)
$previousImageTag = $env:ATS_IMAGE_TAG

$dockerOs = docker info --format '{{.OSType}}'
if ($LASTEXITCODE -ne 0 -or $dockerOs -ne 'linux') {
    throw 'Docker Linux Engine is unavailable. Start Docker Desktop in Linux containers mode and wait until it is ready.'
}

try {
    $env:ATS_IMAGE_TAG = $ImageTag.ToLowerInvariant()

    docker @composeArgs pull backend frontend nlpservice
    if ($LASTEXITCODE -ne 0) { throw 'Could not pull all three ATS images. Check the tag and GHCR access.' }

    docker @composeArgs up -d --no-build --wait --wait-timeout 300
    if ($LASTEXITCODE -ne 0) { throw 'ATS did not start successfully. Check the container logs.' }

    $binding = docker @composeArgs port frontend 80
    if ($LASTEXITCODE -ne 0 -or "$binding" -notmatch ':(\d+)\s*$') {
        throw 'Could not determine the frontend port.'
    }

    $baseUrl = "http://127.0.0.1:$($Matches[1])"
    $curlArgs = @(
        '--silent', '--show-error', '--output', 'NUL', '--write-out', '%{http_code}',
        '--max-time', '5', '--retry', '12', '--retry-delay', '2', "$baseUrl/api/v1/user/me"
    )
    $status = curl.exe @curlArgs
    if ($LASTEXITCODE -ne 0 -or $status -ne '401') {
        throw "Expected HTTP 401 from the unauthenticated ATS API, got '$status'."
    }

    Write-Host "ATS release $env:ATS_IMAGE_TAG is running at $baseUrl"
} finally {
    $env:ATS_IMAGE_TAG = $previousImageTag
}
