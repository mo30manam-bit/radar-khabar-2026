using System.Net;
using System.Net.Sockets;
using System.Text;

namespace QcBank.Desktop;

/// <summary>
/// Advertises the active desktop sync endpoint only while the user has started a sync session.
/// The Android app discovers the peer over the local Wi-Fi broadcast domain; the user never
/// has to read or type an IP address.
/// </summary>
public sealed class PeerDiscoveryBeacon : IDisposable
{
    public const int DiscoveryPort = 48762;
    private readonly int _httpPort;
    private readonly string _sessionToken;
    private readonly CancellationTokenSource _stop = new();
    private Task? _worker;

    public PeerDiscoveryBeacon(int httpPort, string sessionToken)
    {
        _httpPort = httpPort;
        _sessionToken = sessionToken;
    }

    public void Start()
    {
        if (_worker is not null) return;
        _worker = Task.Run(async () =>
        {
            using var socket = new UdpClient { EnableBroadcast = true };
            var computer = Convert.ToBase64String(Encoding.UTF8.GetBytes(Environment.MachineName));
            var packet = Encoding.UTF8.GetBytes($"QCBANKDISCOVERY|1|{computer}|{_httpPort}|{_sessionToken}");
            while (!_stop.IsCancellationRequested)
            {
                try
                {
                    await socket.SendAsync(packet, new IPEndPoint(IPAddress.Broadcast, DiscoveryPort), _stop.Token);
                    await Task.Delay(TimeSpan.FromSeconds(2), _stop.Token);
                }
                catch (OperationCanceledException) when (_stop.IsCancellationRequested) { break; }
                catch (SocketException)
                {
                    // A transient network change should not terminate discovery. Retry next cycle.
                    try { await Task.Delay(1500, _stop.Token); }
                    catch (OperationCanceledException) { break; }
                }
            }
        }, _stop.Token);
    }

    public void Dispose()
    {
        _stop.Cancel();
        try { _worker?.Wait(TimeSpan.FromSeconds(2)); } catch { }
        _stop.Dispose();
    }
}
