# Zips a release folder for Build A Release.bat (7.22), for Windows and Linux alike: the folder itself is the zip's top
# folder, names use forward slashes, and every entry is marked as made on Unix with Unix permissions, so Linux (the Steam
# Deck included) unpacks the starters runnable: folders 755, files 644, .sh files 755. Windows ignores the marks.
# Windows' own zipping stamps a zip "made on Windows", and Linux then ignores any permissions in it: hence this.
#   powershell -NoProfile -ExecutionPolicy Bypass -File "Release Zip.ps1" "<folder>" "<zip>"
param([Parameter(Mandatory = $true)][string]$Source, [Parameter(Mandatory = $true)][string]$Zip)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$root = (Resolve-Path -LiteralPath $Source).Path.TrimEnd('\', '/')
$top = Split-Path -Leaf $root
if (Test-Path -LiteralPath $Zip) { Remove-Item -LiteralPath $Zip -Force }

# the entries, folders included, each named from the top folder down
$z = [System.IO.Compression.ZipFile]::Open($Zip, [System.IO.Compression.ZipArchiveMode]::Create)
try {
	[void]$z.CreateEntry("$top/")
	foreach ($f in Get-ChildItem -LiteralPath $root -Recurse -Force | Sort-Object FullName) {
		$name = $top + '/' + $f.FullName.Substring($root.Length + 1).Replace('\', '/')
		if ($f.PSIsContainer) { [void]$z.CreateEntry("$name/") }
		else { [void][System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($z, $f.FullName, $name, [System.IO.Compression.CompressionLevel]::Optimal) }
	}
} finally { $z.Dispose() }

# the marks, in the zip's central directory: "version made by" says Unix (3), and the external attributes carry the mode
$b = [System.IO.File]::ReadAllBytes($Zip)
$end = -1
for ($i = $b.Length - 22; $i -ge 0; $i--) { if ([BitConverter]::ToUInt32($b, $i) -eq 0x06054b50) { $end = $i; break } }
if ($end -lt 0) { throw "the zip has no end record" }
$count = [BitConverter]::ToUInt16($b, $end + 10)
$p = [BitConverter]::ToUInt32($b, $end + 16)
for ($n = 0; $n -lt $count; $n++) {
	if ([BitConverter]::ToUInt32($b, $p) -ne 0x02014b50) { throw "the zip's directory is not where its end record says" }
	$nameLen = [BitConverter]::ToUInt16($b, $p + 28)
	$more = $nameLen + [BitConverter]::ToUInt16($b, $p + 30) + [BitConverter]::ToUInt16($b, $p + 32)
	$name = [System.Text.Encoding]::UTF8.GetString($b, $p + 46, $nameLen)
	if ($name.EndsWith('/')) { $attr = ([int64]0x41ED -shl 16) -bor 0x10 }       # a folder: drwxr-xr-x, and DOS's folder flag
	elseif ($name.EndsWith('.sh')) { $attr = [int64]0x81ED -shl 16 }              # a starter: -rwxr-xr-x
	else { $attr = [int64]0x81A4 -shl 16 }                                        # anything else: -rw-r--r--
	$b[$p + 5] = 3
	[BitConverter]::GetBytes([uint32]$attr).CopyTo($b, $p + 38)
	$p += 46 + $more
}
[System.IO.File]::WriteAllBytes($Zip, $b)
