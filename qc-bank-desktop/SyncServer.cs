using System.Net;
using System.Security.Cryptography;
using System.Text;

namespace QcBank.Desktop;

public sealed class SyncServer : IDisposable
{
    private readonly DatabaseService _db;
    private HttpListener? _listener;
    private CancellationTokenSource? _stop;
    public string Token { get; } = Convert.ToHexString(RandomNumberGenerator.GetBytes(16));
    public int Port { get; } = 48761;
    public event Action<string>? Status;

    public SyncServer(DatabaseService db) => _db = db;

    public void Start()
    {
        if (_listener is not null) return;
        _listener = new HttpListener();
        _listener.Prefixes.Add($"http://+:{Port}/");
        _listener.Start();
        _stop = new CancellationTokenSource();
        _ = Task.Run(() => ListenAsync(_stop.Token));
        Status?.Invoke($"سرویس Wi-Fi فعال شد؛ پورت {Port}");
    }

    private async Task ListenAsync(CancellationToken token)
    {
        while (!token.IsCancellationRequested && _listener?.IsListening == true)
        {
            HttpListenerContext context;
            try { context = await _listener.GetContextAsync().WaitAsync(token); }
            catch (OperationCanceledException) { break; }
            catch { if (_listener?.IsListening != true) break; else continue; }
            _ = Task.Run(() => HandleAsync(context));
        }
    }

    private async Task HandleAsync(HttpListenerContext ctx)
    {
        try
        {
            var auth = ctx.Request.Headers["Authorization"] ?? "";
            if (!CryptographicOperations.FixedTimeEquals(Encoding.UTF8.GetBytes(auth), Encoding.UTF8.GetBytes("Bearer " + Token)))
            {
                ctx.Response.StatusCode = 401; ctx.Response.Close(); return;
            }
            if (ctx.Request.HttpMethod == "GET" && ctx.Request.Url?.AbsolutePath == "/health")
            {
                await WriteText(ctx, "QC-BANK-SYNC/1");
            }
            else if (ctx.Request.HttpMethod == "GET" && ctx.Request.Url?.AbsolutePath == "/backup")
            {
                var file = _db.ExportBackup();
                ctx.Response.ContentType = "application/zip";
                ctx.Response.AddHeader("Content-Disposition", "attachment; filename=QC-BANK.qcbak");
                await using var stream = File.OpenRead(file);
                await stream.CopyToAsync(ctx.Response.OutputStream);
                ctx.Response.Close();
                try { File.Delete(file); } catch { }
            }
            else if (ctx.Request.HttpMethod == "POST" && ctx.Request.Url?.AbsolutePath == "/sync")
            {
                var file = Path.Combine(Path.GetTempPath(), "qc-bank-sync-" + Guid.NewGuid().ToString("N") + ".qcbak");
                await using (var output = File.Create(file)) await ctx.Request.InputStream.CopyToAsync(output);
                try
                {
                    var count = _db.MergeBackup(file);
                    await WriteText(ctx, $"OK:{count}");
                    Status?.Invoke($"همگام‌سازی انجام شد؛ {count} رکورد جدید دریافت شد.");
                }
                finally { try { File.Delete(file); } catch { } }
            }
            else { ctx.Response.StatusCode = 404; ctx.Response.Close(); }
        }
        catch (Exception ex)
        {
            try { ctx.Response.StatusCode = 500; await WriteText(ctx, "ERROR:" + ex.Message); } catch { }
            Status?.Invoke("خطای همگام‌سازی: " + ex.Message);
        }
    }

    private static async Task WriteText(HttpListenerContext ctx, string value)
    {
        var bytes = Encoding.UTF8.GetBytes(value);
        ctx.Response.ContentType = "text/plain; charset=utf-8";
        ctx.Response.ContentLength64 = bytes.Length;
        await ctx.Response.OutputStream.WriteAsync(bytes);
        ctx.Response.Close();
    }

    public void Dispose()
    {
        try { _stop?.Cancel(); _listener?.Stop(); _listener?.Close(); } catch { }
        _listener = null;
    }
}
