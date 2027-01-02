using System.Security.Cryptography;
using System.Text;

namespace QcBank.Desktop;

/// <summary>
/// Offline QR transport for QC BANK .qcbak archives.
/// Payload format: QCBANKQR1|transferId|index|count|sha256|base64.
/// Each payload is intentionally kept small enough for reliable camera scanning.
/// </summary>
public static class QrBackupProtocol
{
    public const int DefaultChunkBytes = 1200;
    private const string Prefix = "QCBANKQR1";

    public sealed record Part(string TransferId, int Index, int Count, string Sha256, byte[] Data);

    public static IReadOnlyList<string> SplitFile(string archivePath, int chunkBytes = DefaultChunkBytes)
    {
        if (chunkBytes is < 256 or > 1800) throw new ArgumentOutOfRangeException(nameof(chunkBytes));
        var bytes = File.ReadAllBytes(archivePath);
        if (bytes.Length == 0) throw new InvalidDataException("فایل بکاپ خالی است.");
        var transferId = Guid.NewGuid().ToString("N");
        var hash = Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant();
        var count = (bytes.Length + chunkBytes - 1) / chunkBytes;
        var result = new List<string>(count);
        for (var index = 0; index < count; index++)
        {
            var offset = index * chunkBytes;
            var length = Math.Min(chunkBytes, bytes.Length - offset);
            var chunk = Convert.ToBase64String(bytes, offset, length);
            result.Add($"{Prefix}|{transferId}|{index}|{count}|{hash}|{chunk}");
        }
        return result;
    }

    public static Part Parse(string payload)
    {
        var fields = payload.Split('|');
        if (fields.Length != 6 || fields[0] != Prefix) throw new InvalidDataException("این QR متعلق به انتقال بکاپ QC BANK نیست.");
        if (!Guid.TryParseExact(fields[1], "N", out _) ||
            !int.TryParse(fields[2], out var index) ||
            !int.TryParse(fields[3], out var count) ||
            count < 1 || count > 100000 || index < 0 || index >= count ||
            fields[4].Length != 64 || fields[4].Any(c => !Uri.IsHexDigit(c)))
            throw new InvalidDataException("اطلاعات قطعه QR معتبر نیست.");
        byte[] data;
        try { data = Convert.FromBase64String(fields[5]); }
        catch (FormatException ex) { throw new InvalidDataException("محتوای قطعه QR خراب است.", ex); }
        if (data.Length == 0 || data.Length > 1800) throw new InvalidDataException("اندازه قطعه QR غیرمجاز است.");
        return new Part(fields[1], index, count, fields[4].ToLowerInvariant(), data);
    }

    public static (byte[] Archive, int Received, int Total) Assemble(IEnumerable<string> payloads)
    {
        var parts = payloads.Select(Parse).ToArray();
        if (parts.Length == 0) throw new InvalidDataException("هیچ QR معتبری دریافت نشده است.");
        var first = parts[0];
        if (parts.Any(p => p.TransferId != first.TransferId || p.Count != first.Count || p.Sha256 != first.Sha256))
            throw new InvalidDataException("QRها متعلق به چند انتقال متفاوت هستند.");
        var unique = parts.GroupBy(p => p.Index).ToDictionary(g => g.Key, g => g.First());
        if (unique.Count != first.Count)
            throw new InvalidDataException($"انتقال ناقص است؛ {unique.Count} از {first.Count} قطعه دریافت شده.");
        using var output = new MemoryStream();
        for (var i = 0; i < first.Count; i++)
        {
            if (!unique.TryGetValue(i, out var part)) throw new InvalidDataException($"قطعه شماره {i + 1} دریافت نشده است.");
            output.Write(part.Data);
        }
        var archive = output.ToArray();
        var actual = Convert.ToHexString(SHA256.HashData(archive)).ToLowerInvariant();
        if (!CryptographicOperations.FixedTimeEquals(Convert.FromHexString(first.Sha256), Convert.FromHexString(actual)))
            throw new InvalidDataException("هش فایل بازسازی‌شده معتبر نیست؛ بکاپ پذیرفته نشد.");
        return (archive, unique.Count, first.Count);
    }
}
