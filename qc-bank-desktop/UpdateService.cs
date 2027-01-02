using System.Diagnostics;
using System.Net.Http;
using System.Security.Cryptography;
using System.Text.Json;

namespace QcBank.Desktop;

public sealed record DesktopUpdate(string Version, string Tag, string Notes, string InstallerPath);

public static class UpdateService
{
    private const string ReleasesUrl = "https://api.github.com/repos/mo30manam-bit/radar-khabar-2026/releases?per_page=100";
    private const string TagPrefix = "qc-bank-desktop-v";
    private static readonly HttpClient Http = CreateClient();

    private static HttpClient CreateClient()
    {
        var client = new HttpClient { Timeout = TimeSpan.FromMinutes(3) };
        client.DefaultRequestHeaders.UserAgent.ParseAdd("QC-BANK-Desktop-Updater/1.0");
        client.DefaultRequestHeaders.Accept.ParseAdd("application/vnd.github+json");
        return client;
    }

    public static async Task<DesktopUpdate?> CheckAndDownloadAsync(CancellationToken cancellationToken = default)
    {
        using var response = await Http.GetAsync(ReleasesUrl, cancellationToken);
        response.EnsureSuccessStatusCode();
        await using var releaseStream = await response.Content.ReadAsStreamAsync(cancellationToken);
        using var releases = await JsonDocument.ParseAsync(releaseStream, cancellationToken: cancellationToken);

        JsonElement selected = default;
        Version? latest = null;
        string? versionText = null;
        string? tag = null;
        foreach (var candidate in releases.RootElement.EnumerateArray())
        {
            if (candidate.TryGetProperty("draft", out var draft) && draft.GetBoolean()) continue;
            if (candidate.TryGetProperty("prerelease", out var prerelease) && prerelease.GetBoolean()) continue;
            var candidateTag = candidate.TryGetProperty("tag_name", out var tagElement) ? tagElement.GetString() : null;
            if (candidateTag is null || !candidateTag.StartsWith(TagPrefix, StringComparison.OrdinalIgnoreCase)) continue;
            var candidateVersion = candidateTag[TagPrefix.Length..];
            if (!Version.TryParse(candidateVersion, out var parsed)) continue;
            if (latest is null || parsed > latest)
            {
                latest = parsed;
                versionText = candidateVersion;
                tag = candidateTag;
                selected = candidate;
            }
        }

        if (selected.ValueKind == JsonValueKind.Undefined || latest is null || versionText is null || tag is null)
            throw new InvalidDataException("هنوز نسخه رسمی دسکتاپ QC BANK در GitHub Releases منتشر نشده است.");

        if (!Version.TryParse(
                System.Reflection.Assembly.GetEntryAssembly()?.GetName().Version?.ToString() ?? "1.0.1", out var current))
            throw new InvalidDataException("نسخه نصب‌شده قابل تشخیص نیست.");
        if (latest <= current) return null;

        string? installerUrl = null;
        string? checksumUrl = null;
        foreach (var asset in selected.GetProperty("assets").EnumerateArray())
        {
            var name = asset.GetProperty("name").GetString();
            var url = asset.GetProperty("browser_download_url").GetString();
            if (name == "QC-BANK-Desktop-Setup.exe") installerUrl = url;
            if (name == "QC-BANK-Desktop-Setup.exe.sha256") checksumUrl = url;
        }
        if (string.IsNullOrWhiteSpace(installerUrl) || string.IsNullOrWhiteSpace(checksumUrl))
            throw new InvalidDataException("فایل نصب یا فایل بررسی صحت نسخه در انتشار QC BANK موجود نیست.");

        var expectedHashText = (await Http.GetStringAsync(checksumUrl, cancellationToken)).Trim();
        var expectedHash = expectedHashText.Split((char[]?)null, StringSplitOptions.RemoveEmptyEntries).FirstOrDefault();
        if (expectedHash is null || expectedHash.Length != 64 || !expectedHash.All(Uri.IsHexDigit))
            throw new InvalidDataException("فایل SHA256 انتشار معتبر نیست.");

        var installerPath = Path.Combine(Path.GetTempPath(), $"QC-BANK-Setup-{versionText}.exe");
        await using (var download = await Http.GetStreamAsync(installerUrl, cancellationToken))
        await using (var output = new FileStream(installerPath, FileMode.Create, FileAccess.Write, FileShare.None))
            await download.CopyToAsync(output, cancellationToken);

        await using var verifyStream = File.OpenRead(installerPath);
        var actualHash = Convert.ToHexString(await SHA256.HashDataAsync(verifyStream, cancellationToken));
        if (!CryptographicOperations.FixedTimeEquals(
                Convert.FromHexString(expectedHash), Convert.FromHexString(actualHash)))
        {
            File.Delete(installerPath);
            throw new InvalidDataException("هش فایل نصب با مقدار منتشرشده مطابقت ندارد؛ فایل حذف شد.");
        }

        var notes = selected.TryGetProperty("body", out var body) ? body.GetString() ?? "" : "";
        return new DesktopUpdate(versionText, tag, notes, installerPath);
    }

    public static void LaunchInstaller(string installerPath)
    {
        Process.Start(new ProcessStartInfo
        {
            FileName = installerPath,
            UseShellExecute = true
        });
    }
}
