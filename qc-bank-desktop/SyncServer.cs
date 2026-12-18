using System.Net;
using System.Security.Cryptography;
using System.Text;
using Microsoft.AspNetCore.Builder;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Server.Kestrel.Core;
using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;

namespace QcBank.Desktop;

public sealed class SyncServer : IDisposable
{
    private readonly DatabaseService _db;
    private WebApplication? _app;
    private DateTimeOffset _tokenExpiresAt;
    private static readonly TimeSpan PairingCodeLifetime = TimeSpan.FromMinutes(10);
    private const long MaxArchiveBytes = 500_000_000;

    public string Token { get; private set; } = "";
    public int Port { get; } = 48761;
    public event Action<string>? Status;

    public SyncServer(DatabaseService db) => _db = db;

    public void Start()
    {
        if (_app is not null) return;

        Token = Convert.ToBase64String(RandomNumberGenerator.GetBytes(32)).TrimEnd('=').Replace('+', '-').Replace('/', '_');
        _tokenExpiresAt = DateTimeOffset.UtcNow.Add(PairingCodeLifetime);

        var builder = WebApplication.CreateBuilder(new WebApplicationOptions
        {
            Args = Array.Empty<string>(),
            EnvironmentName = Environments.Production
        });
        builder.Logging.ClearProviders();
        builder.WebHost.ConfigureKestrel(options =>
        {
            options.ListenAnyIP(Port, listen => listen.Protocols = HttpProtocols.Http1);
            options.Limits.MaxRequestBodySize = MaxArchiveBytes;
            options.Limits.RequestHeadersTimeout = TimeSpan.FromSeconds(15);
            options.Limits.KeepAliveTimeout = TimeSpan.FromSeconds(15);
        });

        var app = builder.Build();
        app.MapGet("/health", async context =>
        {
            if (!await TryAuthorizeAsync(context)) return;
            await WriteTextAsync(context, StatusCodes.Status200OK, "QC-BANK-SYNC/1");
        });
        app.MapPost("/sync", async context =>
        {
            if (!await TryAuthorizeAsync(context)) return;
            var length = context.Request.ContentLength;
            if (length is null || length < 1 || length > MaxArchiveBytes)
            {
                await WriteTextAsync(context, StatusCodes.Status411LengthRequired,
                    "Content-Length required or archive too large");
                return;
            }

            var file = Path.Combine(Path.GetTempPath(),
                "qc-bank-sync-" + Guid.NewGuid().ToString("N") + ".qcbak");
            try
            {
                await using (var output = new FileStream(file, FileMode.CreateNew,
                    FileAccess.Write, FileShare.None, 81920, FileOptions.Asynchronous | FileOptions.SequentialScan))
                {
                    await context.Request.Body.CopyToAsync(output, context.RequestAborted);
                    await output.FlushAsync(context.RequestAborted);
                    if (output.Length != length.Value)
                        throw new EndOfStreamException($"Upload length mismatch: expected {length.Value}, received {output.Length}.");
                }

                var count = _db.MergeBackup(file);
                await WriteTextAsync(context, StatusCodes.Status200OK, $"OK:{count}");
                Status?.Invoke($"همگام‌سازی انجام شد؛ {count} رکورد جدید دریافت شد.");
            }
            catch (OperationCanceledException) when (context.RequestAborted.IsCancellationRequested)
            {
                Status?.Invoke("ارسال فایل همگام‌سازی توسط دستگاه مقابل قطع شد؛ اطلاعات اصلی حفظ شدند.");
            }
            catch (Exception ex)
            {
                Status?.Invoke("خطای همگام‌سازی: " + ex.Message);
                if (!context.Response.HasStarted)
                    await WriteTextAsync(context, StatusCodes.Status500InternalServerError, "ERROR:" + ex.Message);
            }
            finally
            {
                try { File.Delete(file); } catch { }
            }
        });
        app.MapGet("/backup", async context =>
        {
            if (!await TryAuthorizeAsync(context)) return;
            string? file = null;
            try
            {
                file = _db.ExportBackup();
                var info = new FileInfo(file);
                context.Response.StatusCode = StatusCodes.Status200OK;
                context.Response.ContentType = "application/zip";
                context.Response.ContentLength = info.Length;
                context.Response.Headers.ContentDisposition = "attachment; filename=QC-BANK.qcbak";
                context.Response.Headers.CacheControl = "no-store";
                context.Response.Headers.Connection = "close";
                await using var input = new FileStream(file, FileMode.Open, FileAccess.Read,
                    FileShare.Read, 81920, FileOptions.Asynchronous | FileOptions.SequentialScan);
                await input.CopyToAsync(context.Response.Body, context.RequestAborted);
            }
            catch (OperationCanceledException) when (context.RequestAborted.IsCancellationRequested)
            {
                Status?.Invoke("دریافت نسخه پشتیبان توسط دستگاه مقابل قطع شد.");
            }
            catch (Exception ex)
            {
                Status?.Invoke("خطای ساخت نسخه پشتیبان برای همگام‌سازی: " + ex.Message);
                if (!context.Response.HasStarted)
                    await WriteTextAsync(context, StatusCodes.Status500InternalServerError, "ERROR:" + ex.Message);
            }
            finally
            {
                if (file is not null) { try { File.Delete(file); } catch { } }
            }
        });

        _app = app;
        try
        {
            app.StartAsync().GetAwaiter().GetResult();
            Status?.Invoke("سرویس همگام‌سازی HTTP استاندارد فعال شد؛ کد اتصال تا ۱۰ دقیقه معتبر است.");
        }
        catch
        {
            _app = null;
            Token = "";
            _tokenExpiresAt = DateTimeOffset.MinValue;
            app.DisposeAsync().AsTask().GetAwaiter().GetResult();
            throw;
        }
    }

    private async Task<bool> TryAuthorizeAsync(HttpContext context)
    {
        context.Response.Headers.Connection = "close";
        context.Response.Headers.CacheControl = "no-store";
        if (DateTimeOffset.UtcNow >= _tokenExpiresAt || string.IsNullOrEmpty(Token))
        {
            await WriteTextAsync(context, StatusCodes.Status401Unauthorized,
                "PAIRING_CODE_EXPIRED: نشست اتصال منقضی شده است؛ در رایانه همگام‌سازی را دوباره شروع کن.");
            return false;
        }

        var authorization = context.Request.Headers.Authorization.ToString();
        var suppliedCode = authorization.StartsWith("Bearer ", StringComparison.OrdinalIgnoreCase)
            ? authorization[7..].Trim()
            : "";
        var expected = Encoding.UTF8.GetBytes(Token);
        var supplied = Encoding.UTF8.GetBytes(suppliedCode);
        if (suppliedCode.Length != 43 || !suppliedCode.All(ch => char.IsAsciiLetterOrDigit(ch) || ch is '-' or '_') ||
            !CryptographicOperations.FixedTimeEquals(expected, supplied))
        {
            await WriteTextAsync(context, StatusCodes.Status401Unauthorized,
                "PAIRING_CODE_INVALID: شناسه نشست اتصال معتبر نیست؛ دوباره دستگاه را جست‌وجو کن.");
            return false;
        }
        return true;
    }

    private static string NormalizeDigits(string value)
    {
        var result = new StringBuilder(value.Length);
        foreach (var ch in value)
        {
            if (ch >= 0x06F0 && ch <= 0x06F9) result.Append((char)('0' + ch - 0x06F0));
            else if (ch >= 0x0660 && ch <= 0x0669) result.Append((char)('0' + ch - 0x0660));
            else result.Append(ch);
        }
        return result.ToString();
    }

    private static async Task WriteTextAsync(HttpContext context, int status, string body)
    {
        context.Response.StatusCode = status;
        context.Response.ContentType = "text/plain; charset=utf-8";
        context.Response.Headers.Connection = "close";
        context.Response.Headers.CacheControl = "no-store";
        await context.Response.WriteAsync(body, Encoding.UTF8, context.RequestAborted);
    }

    public void Dispose()
    {
        var app = _app;
        _app = null;
        Token = "";
        _tokenExpiresAt = DateTimeOffset.MinValue;
        if (app is null) return;
        try { app.StopAsync().GetAwaiter().GetResult(); } catch { }
        try { app.DisposeAsync().AsTask().GetAwaiter().GetResult(); } catch { }
    }
}
