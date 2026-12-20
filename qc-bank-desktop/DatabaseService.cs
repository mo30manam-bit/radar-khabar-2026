using Microsoft.Data.Sqlite;
using System.IO.Compression;
using System.Security.Cryptography;

namespace QcBank.Desktop;

public sealed class DatabaseService
{
    private static readonly SemaphoreSlim BackupGate = new(1, 1);
    private readonly string _root;
    private readonly string _dbPath;
    public string ImagesPath { get; }

    public DatabaseService()
    {
        _root = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "QC BANK");
        Directory.CreateDirectory(_root);
        ImagesPath = Path.Combine(_root, "qr-images");
        Directory.CreateDirectory(ImagesPath);
        _dbPath = Path.Combine(_root, "qrsaver.db");
        Initialize();
    }

    private SqliteConnection Open()
    {
        var c = new SqliteConnection(new SqliteConnectionStringBuilder { DataSource = _dbPath, ForeignKeys = true }.ToString());
        c.Open();
        return c;
    }

    private void Initialize()
    {
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = """
        CREATE TABLE IF NOT EXISTS qr(
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          name TEXT NOT NULL,
          value TEXT NOT NULL,
          folder TEXT NOT NULL DEFAULT '',
          description TEXT NOT NULL DEFAULT '',
          marked INTEGER NOT NULL DEFAULT 0,
          format TEXT NOT NULL DEFAULT 'QR_CODE'
        );
        CREATE TABLE IF NOT EXISTS folders(path TEXT PRIMARY KEY);
        CREATE TABLE IF NOT EXISTS qr_history(
          id INTEGER PRIMARY KEY AUTOINCREMENT, qr_id INTEGER NOT NULL, action TEXT NOT NULL,
          old_name TEXT, old_description TEXT, old_value TEXT, old_format TEXT,
          new_name TEXT, new_description TEXT, new_value TEXT, new_format TEXT, created_at INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS bank_templates(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL UNIQUE);
        CREATE TABLE IF NOT EXISTS bank_templates_v2(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,folder TEXT NOT NULL,UNIQUE(name,folder));
        CREATE TABLE IF NOT EXISTS bank_template_meta(key TEXT PRIMARY KEY,value TEXT NOT NULL);
        CREATE TABLE IF NOT EXISTS calendar_events(id INTEGER PRIMARY KEY AUTOINCREMENT,event_date TEXT NOT NULL,title TEXT NOT NULL,created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP);
        """;
        cmd.ExecuteNonQuery();
    }

    public List<FolderEntry> GetFolders()
    {
        var result = new List<FolderEntry> { new() { Path = "" } };
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = "SELECT path FROM folders ORDER BY path";
        using var r = cmd.ExecuteReader();
        while (r.Read()) result.Add(new FolderEntry { Path = r.GetString(0) });
        return result;
    }

    public List<QrRecord> GetRecords(string folder, string search = "")
    {
        var rows = new List<QrRecord>();
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = """
        SELECT id,name,value,folder,description,format,marked FROM qr
        WHERE (@all=1 OR folder=@folder OR folder LIKE @prefix)
          AND (@q='' OR name LIKE @like OR value LIKE @like OR description LIKE @like OR folder LIKE @like)
        ORDER BY id DESC
        """;
        cmd.Parameters.AddWithValue("@all", string.IsNullOrEmpty(folder) ? 1 : 0);
        cmd.Parameters.AddWithValue("@folder", folder);
        cmd.Parameters.AddWithValue("@prefix", folder + "/%");
        cmd.Parameters.AddWithValue("@q", search);
        cmd.Parameters.AddWithValue("@like", "%" + search + "%");
        using var r = cmd.ExecuteReader();
        while (r.Read())
        {
            rows.Add(new QrRecord {
                Id = r.GetInt64(0), Name = r.GetString(1), Value = r.GetString(2),
                Folder = r.GetString(3), Description = r.GetString(4),
                Format = r.GetString(5), Marked = r.GetInt32(6) != 0
            });
        }
        return rows;
    }

    public List<QrRecord> FindDuplicates(string value, string format, long excludeId = -1)
    {
        var rows = new List<QrRecord>();
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = """
            SELECT id,name,value,folder,description,format,marked
            FROM qr
            WHERE value=$value AND format=$format AND id<>$exclude
            ORDER BY folder,name,id
            """;
        cmd.Parameters.AddWithValue("$value", value);
        cmd.Parameters.AddWithValue("$format", format);
        cmd.Parameters.AddWithValue("$exclude", excludeId);
        using var reader = cmd.ExecuteReader();
        while (reader.Read())
        {
            rows.Add(new QrRecord
            {
                Id = reader.GetInt64(0), Name = reader.GetString(1), Value = reader.GetString(2),
                Folder = reader.GetString(3), Description = reader.GetString(4),
                Format = reader.GetString(5), Marked = reader.GetInt32(6) != 0
            });
        }
        return rows;
    }

    public void Save(QrRecord item)
    {
        using var c = Open();
        using var tx = c.BeginTransaction();
        if (!string.IsNullOrWhiteSpace(item.Folder)) AddFolderPath(c, item.Folder, tx);
        using var cmd = c.CreateCommand();
        cmd.Transaction = tx;
        if (item.Id <= 0)
        {
            cmd.CommandText = "INSERT INTO qr(name,value,folder,description,format,marked) VALUES($n,$v,$f,$d,$fmt,$m)";
        }
        else
        {
            cmd.CommandText = "UPDATE qr SET name=$n,value=$v,folder=$f,description=$d,format=$fmt,marked=$m WHERE id=$id";
            cmd.Parameters.AddWithValue("$id", item.Id);
        }
        cmd.Parameters.AddWithValue("$n", item.Name);
        cmd.Parameters.AddWithValue("$v", item.Value);
        cmd.Parameters.AddWithValue("$f", item.Folder);
        cmd.Parameters.AddWithValue("$d", item.Description);
        cmd.Parameters.AddWithValue("$fmt", item.Format);
        cmd.Parameters.AddWithValue("$m", item.Marked ? 1 : 0);
        cmd.ExecuteNonQuery();
        tx.Commit();
    }

    public void Delete(long id)
    {
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = "DELETE FROM qr WHERE id=$id";
        cmd.Parameters.AddWithValue("$id", id);
        cmd.ExecuteNonQuery();
    }

    public void AddFolder(string path)
    {
        if (string.IsNullOrWhiteSpace(path)) return;
        using var c = Open();
        AddFolderPath(c, path.Trim().Trim('/'));
    }

    private static void AddFolderPath(SqliteConnection c, string path, SqliteTransaction? tx = null)
    {
        var current = "";
        foreach (var part in path.Split('/', StringSplitOptions.RemoveEmptyEntries))
        {
            current = current.Length == 0 ? part : current + "/" + part;
            using var cmd = c.CreateCommand();
            cmd.Transaction = tx;
            cmd.CommandText = "INSERT OR IGNORE INTO folders(path) VALUES($p)";
            cmd.Parameters.AddWithValue("$p", current);
            cmd.ExecuteNonQuery();
        }
    }

    public string ExportBackup()
    {
        BackupGate.Wait();
        var id = Guid.NewGuid().ToString("N");
        var archive = Path.Combine(Path.GetTempPath(), $"QC-BANK-{DateTime.UtcNow:yyyyMMdd-HHmmss}-{id}.qcbak");
        var snapshot = Path.Combine(Path.GetTempPath(), $"QC-BANK-db-{id}.sqlite");
        try
        {
            // SQLite online backup captures a consistent snapshot, including committed WAL data.
            using (var source = Open())
            using (var destination = new SqliteConnection(new SqliteConnectionStringBuilder
            {
                DataSource = snapshot,
                Mode = SqliteOpenMode.ReadWriteCreate,
                // Do not leave the temporary snapshot file held by the Microsoft.Data.Sqlite pool.
                // Windows can otherwise reject subsequent ZIP/read/delete operations.
                Pooling = false
            }.ToString()))
            {
                destination.Open();
                source.BackupDatabase(destination);
            }

            string hash;
            using (var database = File.OpenRead(snapshot))
                hash = Convert.ToHexString(SHA256.HashData(database)).ToLowerInvariant();

            using (var zip = ZipFile.Open(archive, ZipArchiveMode.Create))
            {
                zip.CreateEntryFromFile(snapshot, "database/qrsaver.db", CompressionLevel.Optimal);
                var imageManifest = new List<string>();
                // Include only images referenced by QR rows in this database snapshot.
                // Orphan PNGs from deleted records must not inflate the manifest count.
                var requiredIds = new List<long>();
                using (var db = new SqliteConnection(new SqliteConnectionStringBuilder { DataSource = snapshot, Mode = SqliteOpenMode.ReadOnly, Pooling = false }.ToString()))
                {
                    db.Open();
                    using var command = db.CreateCommand();
                    command.CommandText = "SELECT id FROM qr ORDER BY id";
                    using var reader = command.ExecuteReader();
                    while (reader.Read()) requiredIds.Add(reader.GetInt64(0));
                }
                foreach (var recordId in requiredIds)
                {
                    var name = $"qr_{recordId}.png";
                    var file = Path.Combine(ImagesPath, name);
                    if (!File.Exists(file))
                        throw new InvalidDataException($"تصویر رکورد {recordId} در بکاپ وجود ندارد؛ ساخت نسخه پشتیبان متوقف شد.");
                    var bytes = AddFileToArchiveWithRetry(zip, file, "images/" + name);
                    var imageHash = Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant();
                    imageManifest.Add($"image={name}|{bytes.Length}|{imageHash}");
                }

                var manifest = zip.CreateEntry("manifest.txt", CompressionLevel.Optimal);
                using var writer = new StreamWriter(manifest.Open());
                writer.Write($"format=QC-MAN-BACKUP-V2\ncreated={DateTimeOffset.UtcNow.ToUnixTimeMilliseconds()}\ndatabase_sha256={hash}\nimage_count={imageManifest.Count}\n");
                foreach (var line in imageManifest) writer.WriteLine(line);
            }

            // Reopen the archive and verify the database payload before returning it.
            using (var checkZip = ZipFile.OpenRead(archive))
            {
                var dbEntry = checkZip.GetEntry("database/qrsaver.db")
                    ?? throw new InvalidDataException("فایل دیتابیس در نسخه پشتیبان وجود ندارد.");
                using var dbStream = dbEntry.Open();
                var archivedHash = Convert.ToHexString(SHA256.HashData(dbStream)).ToLowerInvariant();
                if (!string.Equals(hash, archivedHash, StringComparison.Ordinal))
                    throw new InvalidDataException("اعتبارسنجی دیتابیس نسخه پشتیبان ناموفق بود.");
                if (checkZip.GetEntry("manifest.txt") is null)
                    throw new InvalidDataException("فایل manifest در نسخه پشتیبان وجود ندارد.");
            }

            return archive;
        }
        catch
        {
            try { if (File.Exists(archive)) File.Delete(archive); } catch { }
            throw;
        }
        finally
        {
            try { if (File.Exists(snapshot)) File.Delete(snapshot); } catch { }
            BackupGate.Release();
        }
    }

    private static byte[] AddFileToArchiveWithRetry(ZipArchive zip, string sourcePath, string entryName)
    {
        Exception? lastError = null;
        byte[]? content = null;
        for (var attempt = 1; attempt <= 4; attempt++)
        {
            try
            {
                // Read fully before creating the ZIP entry, so retries can never leave duplicate entries.
                content = File.ReadAllBytes(sourcePath);
                break;
            }
            catch (IOException ex)
            {
                lastError = ex;
                if (attempt < 4) Thread.Sleep(150 * attempt);
            }
        }

        if (content is null)
            throw new IOException($"تصویر «{Path.GetFileName(sourcePath)}» در حال استفاده است یا قابل خواندن نیست؛ برای جلوگیری از ساخت بکاپ ناقص، عملیات متوقف شد.", lastError);

        var entry = zip.CreateEntry(entryName, CompressionLevel.Optimal);
        using (var output = entry.Open()) output.Write(content, 0, content.Length);
        return content;
    }

    public string StoreBackup(string sourceArchive, string prefix)
    {
        if (!File.Exists(sourceArchive))
            throw new FileNotFoundException("فایل موقت پشتیبان پیدا نشد؛ نسخه‌ای ذخیره نشد.", sourceArchive);

        var backupFolder = Path.Combine(_root, "Backups");
        Directory.CreateDirectory(backupFolder);
        var safePrefix = string.Concat((prefix ?? "Backup").Select(ch => Path.GetInvalidFileNameChars().Contains(ch) ? '-' : ch));
        var destination = Path.Combine(backupFolder, $"{safePrefix}-{DateTime.UtcNow:yyyyMMdd-HHmmss-fff}-{Guid.NewGuid():N}.qcbak");
        var staging = destination + ".tmp";

        try
        {
            Exception? lastError = null;
            var copied = false;
            for (var attempt = 1; attempt <= 4; attempt++)
            {
                try
                {
                    using var input = new FileStream(sourceArchive, FileMode.Open, FileAccess.Read, FileShare.Read, 81920, FileOptions.SequentialScan);
                    using var output = new FileStream(staging, FileMode.CreateNew, FileAccess.Write, FileShare.None, 81920, FileOptions.WriteThrough);
                    input.CopyTo(output);
                    output.Flush(true);
                    copied = true;
                    break;
                }
                catch (IOException ex)
                {
                    lastError = ex;
                    try { if (File.Exists(staging)) File.Delete(staging); } catch { }
                    if (attempt < 4) Thread.Sleep(200 * attempt);
                }
            }

            if (!copied)
                throw new IOException("فایل پشتیبان به‌دلیل قفل بودن فایل یا پوشه ذخیره نشد؛ اطلاعات اصلی دست‌نخورده باقی ماند.", lastError);

            // Validate the staged archive before atomically making it visible as a completed backup.
            using (var zip = ZipFile.OpenRead(staging))
            {
                if (zip.GetEntry("database/qrsaver.db") is null || zip.GetEntry("manifest.txt") is null)
                    throw new InvalidDataException("فایل پشتیبان ناقص است؛ نسخه ذخیره نشد.");
            }

            File.Move(staging, destination, false);
            return destination;
        }
        finally
        {
            try { if (File.Exists(staging)) File.Delete(staging); } catch { }
        }
    }

    public void PruneBackups()
    {
        var backupFolder = Path.Combine(_root, "Backups");
        if (!Directory.Exists(backupFolder)) return;
        var cutoff = DateTime.UtcNow.AddDays(-30);
        foreach (var file in Directory.EnumerateFiles(backupFolder, "*.qcbak"))
        {
            try { if (File.GetLastWriteTimeUtc(file) < cutoff) File.Delete(file); }
            catch { }
        }
    }

    public void RestoreBackup(string archivePath)
    {
        if (!File.Exists(archivePath)) throw new FileNotFoundException("فایل پشتیبان پیدا نشد.", archivePath);

        var staging = Path.Combine(Path.GetTempPath(), "qc-bank-restore-" + Guid.NewGuid().ToString("N"));
        var stagedImages = Path.Combine(staging, "images-staged");
        var stagedDatabase = Path.Combine(_root, "qrsaver.restore.tmp");
        var oldDatabase = Path.Combine(_root, "qrsaver.restore.old");
        var oldImages = Path.Combine(_root, "qr-images.restore-old");
        var oldImagesMoved = false;
        var newImagesInstalled = false;
        var oldDatabaseMoved = false;
        var newDatabaseInstalled = false;

        try
        {
            Directory.CreateDirectory(staging);
            ZipFile.ExtractToDirectory(archivePath, staging);
            var incomingDatabase = Path.Combine(staging, "database", "qrsaver.db");
            var manifestPath = Path.Combine(staging, "manifest.txt");
            if (!File.Exists(incomingDatabase) || !File.Exists(manifestPath))
                throw new InvalidDataException("فایل پشتیبان کامل نیست یا manifest ندارد.");
            ValidateBackupPayload(incomingDatabase, Path.Combine(staging, "images"), manifestPath);

            var expectedHash = File.ReadAllLines(manifestPath)
                .FirstOrDefault(line => line.StartsWith("database_sha256=", StringComparison.Ordinal))
                ?.Substring("database_sha256=".Length).Trim();
            if (string.IsNullOrWhiteSpace(expectedHash) || expectedHash.Length != 64 || !expectedHash.All(Uri.IsHexDigit))
                throw new InvalidDataException("هش دیتابیس در manifest معتبر نیست.");

            using (var source = File.OpenRead(incomingDatabase))
            {
                var actualHash = Convert.ToHexString(SHA256.HashData(source)).ToLowerInvariant();
                if (!CryptographicOperations.FixedTimeEquals(Convert.FromHexString(expectedHash), Convert.FromHexString(actualHash)))
                    throw new InvalidDataException("هش دیتابیس با manifest مطابقت ندارد؛ بازیابی متوقف شد.");
            }

            using (var incoming = new SqliteConnection(new SqliteConnectionStringBuilder
            {
                DataSource = incomingDatabase,
                Mode = SqliteOpenMode.ReadOnly
            }.ToString()))
            {
                incoming.Open();
                using var check = incoming.CreateCommand();
                check.CommandText = "PRAGMA quick_check";
                if (!string.Equals(Convert.ToString(check.ExecuteScalar()), "ok", StringComparison.OrdinalIgnoreCase))
                    throw new InvalidDataException("ساختار دیتابیس پشتیبان سالم نیست.");
                using var table = incoming.CreateCommand();
                table.CommandText = "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='qr'";
                if (Convert.ToInt64(table.ExecuteScalar()) != 1)
                    throw new InvalidDataException("این فایل، دیتابیس معتبر QC BANK نیست.");
            }

            Directory.CreateDirectory(stagedImages);
            var incomingImages = Path.Combine(staging, "images");
            if (Directory.Exists(incomingImages))
            {
                foreach (var image in Directory.EnumerateFiles(incomingImages, "qr_*.png"))
                {
                    var name = Path.GetFileName(image);
                    if (!System.Text.RegularExpressions.Regex.IsMatch(name, @"^qr_[0-9]+\.png$", System.Text.RegularExpressions.RegexOptions.CultureInvariant))
                        continue;
                    File.Copy(image, Path.Combine(stagedImages, name), true);
                }
            }

            // Keep a verified pre-restore archive before replacing any user data.
            var safetyArchive = ExportBackup();
            try
            {
                var backupFolder = Path.Combine(_root, "Backups");
                Directory.CreateDirectory(backupFolder);
                StoreBackup(safetyArchive, "Before-Restore");
                PruneBackups();
            }
            finally { try { File.Delete(safetyArchive); } catch { } }

            using (var current = Open())
            using (var checkpoint = current.CreateCommand())
            {
                checkpoint.CommandText = "PRAGMA wal_checkpoint(TRUNCATE)";
                checkpoint.ExecuteNonQuery();
            }
            foreach (var suffix in new[] { "-wal", "-shm" })
            {
                var sidecar = _dbPath + suffix;
                if (File.Exists(sidecar)) File.Delete(sidecar);
            }

            File.Copy(incomingDatabase, stagedDatabase, true);
            if (File.Exists(oldDatabase)) File.Delete(oldDatabase);
            if (Directory.Exists(oldImages)) Directory.Delete(oldImages, true);

            if (Directory.Exists(ImagesPath))
            {
                Directory.Move(ImagesPath, oldImages);
                oldImagesMoved = true;
            }
            Directory.Move(stagedImages, ImagesPath);
            newImagesInstalled = true;

            File.Move(_dbPath, oldDatabase, true);
            oldDatabaseMoved = true;
            File.Move(stagedDatabase, _dbPath, true);
            newDatabaseInstalled = true;

            try { if (Directory.Exists(oldImages)) Directory.Delete(oldImages, true); } catch { }
            try { if (File.Exists(oldDatabase)) File.Delete(oldDatabase); } catch { }
        }
        catch
        {
            if (newDatabaseInstalled && File.Exists(_dbPath)) File.Delete(_dbPath);
            if (oldDatabaseMoved && File.Exists(oldDatabase)) File.Move(oldDatabase, _dbPath, true);
            if (newImagesInstalled && Directory.Exists(ImagesPath)) Directory.Delete(ImagesPath, true);
            if (oldImagesMoved && Directory.Exists(oldImages)) Directory.Move(oldImages, ImagesPath);
            throw;
        }
        finally
        {
            try { if (File.Exists(stagedDatabase)) File.Delete(stagedDatabase); } catch { }
            try { if (Directory.Exists(staging)) Directory.Delete(staging, true); } catch { }
        }
    }

    private static void ValidateBackupPayload(string databasePath, string imagesPath, string manifestPath)
    {
        var lines = File.ReadAllLines(manifestPath);
        var expectedDatabaseHash = lines.FirstOrDefault(x => x.StartsWith("database_sha256=", StringComparison.Ordinal))
            ?.Substring("database_sha256=".Length).Trim();
        if (!string.IsNullOrWhiteSpace(expectedDatabaseHash))
        {
            if (expectedDatabaseHash.Length != 64 || !expectedDatabaseHash.All(Uri.IsHexDigit))
                throw new InvalidDataException("هش دیتابیس در manifest معتبر نیست.");
            using var database = File.OpenRead(databasePath);
            var actual = Convert.ToHexString(SHA256.HashData(database)).ToLowerInvariant();
            if (!CryptographicOperations.FixedTimeEquals(Convert.FromHexString(expectedDatabaseHash), Convert.FromHexString(actual)))
                throw new InvalidDataException("هش دیتابیس بکاپ با manifest تطبیق ندارد.");
        }

        var countLine = lines.FirstOrDefault(x => x.StartsWith("image_count=", StringComparison.Ordinal));
        if (countLine is null) return; // Backward compatibility with older QC BANK archives.
        if (!int.TryParse(countLine["image_count=".Length..], out var expectedCount) || expectedCount < 0)
            throw new InvalidDataException("تعداد تصاویر در manifest معتبر نیست.");

        var imageLines = lines.Where(x => x.StartsWith("image=", StringComparison.Ordinal)).ToArray();
        if (imageLines.Length != expectedCount)
            throw new InvalidDataException("تعداد تصاویر ثبت‌شده در manifest با فهرست تصاویر برابر نیست.");

        var expectedNames = new HashSet<string>(StringComparer.Ordinal);
        foreach (var line in imageLines)
        {
            var parts = line["image=".Length..].Split('|');
            if (parts.Length != 3 || parts[0].Length < 8 ||
                !parts[0].StartsWith("qr_", StringComparison.Ordinal) ||
                !parts[0].EndsWith(".png", StringComparison.Ordinal) ||
                !parts[0][3..^4].All(char.IsAsciiDigit) ||
                Path.GetFileName(parts[0]) != parts[0] ||
                !long.TryParse(parts[1], out var expectedLength) || expectedLength < 0 ||
                parts[2].Length != 64 || !parts[2].All(Uri.IsHexDigit))
                throw new InvalidDataException("رکورد تصویر در manifest معتبر نیست.");
            if (!expectedNames.Add(parts[0]))
                throw new InvalidDataException($"تصویر تکراری در manifest ثبت شده است: {parts[0]}");
        }

        var actualFiles = Directory.Exists(imagesPath)
            ? Directory.GetFiles(imagesPath, "qr_*.png", SearchOption.TopDirectoryOnly)
                .Where(path =>
                {
                    var name = Path.GetFileName(path);
                    return name.StartsWith("qr_", StringComparison.Ordinal) &&
                           name.EndsWith(".png", StringComparison.Ordinal) &&
                           name.Length > 7 && name[3..^4].All(char.IsAsciiDigit);
                }).ToArray()
            : Array.Empty<string>();
        var actualNames = actualFiles.Select(Path.GetFileName).ToHashSet(StringComparer.Ordinal);
        if (actualNames.Count != expectedCount || !actualNames.SetEquals(expectedNames))
            throw new InvalidDataException($"فهرست تصاویر بکاپ با manifest تطبیق ندارد؛ انتظار {expectedCount} تصویر، دریافت {actualNames.Count} تصویر.");

        foreach (var line in imageLines)
        {
            var parts = line["image=".Length..].Split('|');
            var imagePath = Path.Combine(imagesPath, parts[0]);
            var info = new FileInfo(imagePath);
            if (info.Length != long.Parse(parts[1]))
                throw new InvalidDataException($"اندازه تصویر {parts[0]} با manifest تطبیق ندارد.");
            using var image = File.OpenRead(imagePath);
            var actualHash = Convert.ToHexString(SHA256.HashData(image)).ToLowerInvariant();
            if (!CryptographicOperations.FixedTimeEquals(Convert.FromHexString(parts[2]), Convert.FromHexString(actualHash)))
                throw new InvalidDataException($"هش تصویر {parts[0]} با manifest تطبیق ندارد.");
        }
    }

    public int MergeBackup(string archivePath)
    {
        var temp = Path.Combine(Path.GetTempPath(), "qc-bank-import-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(temp);
        try
        {
            ZipFile.ExtractToDirectory(archivePath, temp);
            var incomingDb = Path.Combine(temp, "database", "qrsaver.db");
            var manifestPath = Path.Combine(temp, "manifest.txt");
            if (!File.Exists(incomingDb) || !File.Exists(manifestPath))
                throw new InvalidDataException("فایل پشتیبان QC BANK معتبر نیست یا manifest ندارد.");
            ValidateBackupPayload(incomingDb, Path.Combine(temp, "images"), manifestPath);
            using var incoming = new SqliteConnection(new SqliteConnectionStringBuilder { DataSource = incomingDb, Mode = SqliteOpenMode.ReadOnly }.ToString());
            incoming.Open();
            var safetyArchive = ExportBackup();
            try
            {
                var backupFolder = Path.Combine(_root, "Backups");
                Directory.CreateDirectory(backupFolder);
                StoreBackup(safetyArchive, "Before-Sync");
                PruneBackups();
            }
            finally { try { File.Delete(safetyArchive); } catch { } }
            using var target = Open();
            using var tx = target.BeginTransaction();
            var added = 0;
            var idMap = new Dictionary<long, long>();
            using (var folders = incoming.CreateCommand())
            {
                folders.CommandText = "SELECT path FROM folders";
                using var rd = folders.ExecuteReader();
                while (rd.Read()) AddFolderPath(target, rd.GetString(0), tx);
            }
            using (var records = incoming.CreateCommand())
            {
                records.CommandText = "SELECT id,name,value,folder,description,format,marked FROM qr";
                using var rd = records.ExecuteReader();
                while (rd.Read())
                {
                    var oldId = rd.GetInt64(0);
                    var name = rd.GetString(1); var value = rd.GetString(2); var folder = rd.GetString(3);
                    var desc = rd.IsDBNull(4) ? "" : rd.GetString(4);
                    var format = rd.IsDBNull(5) ? "QR_CODE" : rd.GetString(5);
                    var marked = rd.IsDBNull(6) ? 0 : rd.GetInt32(6);
                    using var exists = target.CreateCommand();
                    exists.Transaction = tx;
                    exists.CommandText = "SELECT id FROM qr WHERE name=$n AND value=$v AND folder=$f AND description=$d AND format=$fmt LIMIT 1";
                    exists.Parameters.AddWithValue("$n", name); exists.Parameters.AddWithValue("$v", value);
                    exists.Parameters.AddWithValue("$f", folder); exists.Parameters.AddWithValue("$d", desc);
                    exists.Parameters.AddWithValue("$fmt", format);
                    var found = exists.ExecuteScalar();
                    long targetId;
                    if (found is not null && found != DBNull.Value) targetId = Convert.ToInt64(found);
                    else
                    {
                        using var insert = target.CreateCommand();
                        insert.Transaction = tx;
                        insert.CommandText = "INSERT INTO qr(name,value,folder,description,format,marked) VALUES($n,$v,$f,$d,$fmt,$m); SELECT last_insert_rowid();";
                        insert.Parameters.AddWithValue("$n", name); insert.Parameters.AddWithValue("$v", value);
                        insert.Parameters.AddWithValue("$f", folder); insert.Parameters.AddWithValue("$d", desc);
                        insert.Parameters.AddWithValue("$fmt", format); insert.Parameters.AddWithValue("$m", marked);
                        targetId = Convert.ToInt64(insert.ExecuteScalar()); added++;
                    }
                    idMap[oldId] = targetId;
                }
            }
            // Merge locally-created calendar events as well as QR records so a backup/sync
            // transfers the calendar between devices without deleting destination events.
            using (var hasCalendar = incoming.CreateCommand())
            {
                hasCalendar.CommandText = "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='calendar_events'";
                if (Convert.ToInt64(hasCalendar.ExecuteScalar()) > 0)
                {
                    using var calendar = incoming.CreateCommand();
                    calendar.CommandText = "SELECT event_date,title,created_at FROM calendar_events";
                    using var calendarReader = calendar.ExecuteReader();
                    while (calendarReader.Read())
                    {
                        var eventDate = calendarReader.GetString(0);
                        var title = calendarReader.GetString(1);
                        var createdAt = calendarReader.IsDBNull(2) ? DateTime.UtcNow.ToString("yyyy-MM-dd HH:mm:ss") : calendarReader.GetString(2);
                        using var addEvent = target.CreateCommand();
                        addEvent.Transaction = tx;
                        addEvent.CommandText = """
                            INSERT INTO calendar_events(event_date,title,created_at)
                            SELECT $date,$title,$created
                            WHERE NOT EXISTS (
                                SELECT 1 FROM calendar_events WHERE event_date=$date AND title=$title
                            )
                            """;
                        addEvent.Parameters.AddWithValue("$date", eventDate);
                        addEvent.Parameters.AddWithValue("$title", title);
                        addEvent.Parameters.AddWithValue("$created", createdAt);
                        addEvent.ExecuteNonQuery();
                    }
                }
            }

            // Install every required image before committing database rows. If an image
            // copy fails, the transaction is rolled back instead of leaving records without PNGs.
            // Merge hardware templates and their seed metadata additively; never delete destination entries.
            using (var hasTemplates = incoming.CreateCommand())
            {
                hasTemplates.CommandText = "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='bank_templates_v2'";
                if (Convert.ToInt64(hasTemplates.ExecuteScalar()) > 0)
                {
                    using var templates = incoming.CreateCommand();
                    templates.CommandText = "SELECT name,folder FROM bank_templates_v2";
                    using var templateReader = templates.ExecuteReader();
                    while (templateReader.Read())
                    {
                        using var addTemplate = target.CreateCommand();
                        addTemplate.Transaction = tx;
                        addTemplate.CommandText = "INSERT OR IGNORE INTO bank_templates_v2(name,folder) VALUES($name,$folder)";
                        addTemplate.Parameters.AddWithValue("$name", templateReader.GetString(0));
                        addTemplate.Parameters.AddWithValue("$folder", templateReader.GetString(1));
                        addTemplate.ExecuteNonQuery();
                    }
                }
            }
            using (var hasTemplateMeta = incoming.CreateCommand())
            {
                hasTemplateMeta.CommandText = "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='bank_template_meta'";
                if (Convert.ToInt64(hasTemplateMeta.ExecuteScalar()) > 0)
                {
                    using var metadata = incoming.CreateCommand();
                    metadata.CommandText = "SELECT key,value FROM bank_template_meta";
                    using var metaReader = metadata.ExecuteReader();
                    while (metaReader.Read())
                    {
                        using var addMeta = target.CreateCommand();
                        addMeta.Transaction = tx;
                        addMeta.CommandText = "INSERT OR IGNORE INTO bank_template_meta(key,value) VALUES($key,$value)";
                        addMeta.Parameters.AddWithValue("$key", metaReader.GetString(0));
                        addMeta.Parameters.AddWithValue("$value", metaReader.GetString(1));
                        addMeta.ExecuteNonQuery();
                    }
                }
            }

            var incomingImages = Path.Combine(temp, "images");
            var createdImages = new List<string>();
            try
            {
                foreach (var pair in idMap)
                {
                    var source = Path.Combine(incomingImages, $"qr_{pair.Key}.png");
                    var dest = Path.Combine(ImagesPath, $"qr_{pair.Value}.png");
                    if (!File.Exists(source))
                        throw new InvalidDataException($"تصویر رکورد ورودی {pair.Key} وجود ندارد؛ ادغام لغو شد.");
                    if (!File.Exists(dest))
                    {
                        createdImages.Add(dest);
                        File.Copy(source, dest, false);
                    }
                }
                tx.Commit();
            }
            catch
            {
                foreach (var created in createdImages)
                {
                    try { if (File.Exists(created)) File.Delete(created); } catch { }
                }
                throw;
            }
            return added;
        }
        finally { try { Directory.Delete(temp, true); } catch { } }
    }


    public void EnsureHardwareCatalogDefaults()
    {
        using var c = Open();
        using var tx = c.BeginTransaction();
        using var check = c.CreateCommand();
        check.Transaction = tx;
        check.CommandText = "SELECT 1 FROM bank_template_meta WHERE key=$key";
        check.Parameters.AddWithValue("$key", "qc_bank_hardware_catalog_v1:desktop");
        if (check.ExecuteScalar() is not null) { tx.Commit(); return; }
        foreach (var title in HardwareCatalogTitles)
        {
            using var add = c.CreateCommand();
            add.Transaction = tx;
            add.CommandText = "INSERT OR IGNORE INTO bank_templates_v2(name,folder) VALUES($name,'بانک')";
            add.Parameters.AddWithValue("$name", title);
            add.ExecuteNonQuery();
        }
        using var flag = c.CreateCommand();
        flag.Transaction = tx;
        flag.CommandText = "INSERT OR IGNORE INTO bank_template_meta(key,value) VALUES($key,'1')";
        flag.Parameters.AddWithValue("$key", "qc_bank_hardware_catalog_v1:desktop");
        flag.ExecuteNonQuery();
        tx.Commit();
    }

    private static readonly string[] HardwareCatalogTitles =
    {
        "RAM1",
        "RAM2",
        "Mainboard",
        "Hard",
        "CD ROM",
        "PC",
        "PC Power",
        "Fitwin",
        "Card Capture",
        "Network",
        "Sound Card",
        "Frame Face",
        "پاور دیستری بیوتر",
        "بارکد دستگاه اصلی",
        "آر اف یونیت (RF Unit)",
        "آر بی (RB)",
        "آی بی سی (IBC)",
        "آی دایرکت (iDirect)",
        "ادورستاتینگ لایت",
        "اروکی چپ",
        "اروکی راست",
        "اس آی یو (SIU)",
        "اس اُ پی (SOP)",
        "استکر (Stacker)",
        "اسپشیال الکترونیک",
        "ای پی پی (EPP)",
        "برد زک",
        "برد وی دی",
        "تاچ اسکرین",
        "دستگاه اصلی",
        "دوربین",
        "دی آی یو (DIU)",
        "دیستری بورد",
        "سنترال پاور",
        "شاتر آی دی کی جی",
        "شاتر دیسپنسر",
        "شوک سنسور",
        "مانیتور",
        "هوسینگ",
        "وای آداپتور",
        "وی ان بی (VNB)",
        "وی ماژول ۱ و ۲",
        "وی ماژول ۳ و ۴",
        "پرزنتر استکر",
        "پرینتر",
        "پین پد ۱",
        "پین پد ۲",
        "کاتر پرینتر",
        "کارتخوان",
        "کاست ریجکت",
        "کاست ۱",
        "کاست ۲",
        "کاست ۳",
        "کاست ۴",
        "کاست ۵",
        "کاستومتر پنل لایت",
        "کلمپ",
        "فینگر پرینت"
    };

    public List<HardwareTemplate> GetHardwareTemplates()
    {
        var result = new List<HardwareTemplate>();
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = "SELECT id,name FROM bank_templates_v2 WHERE folder='بانک' ORDER BY id";
        using var reader = cmd.ExecuteReader();
        while (reader.Read()) result.Add(new HardwareTemplate { Id = reader.GetInt64(0), Name = reader.GetString(1) });
        return result;
    }

    public bool AddHardwareTemplate(string name)
    {
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = "INSERT OR IGNORE INTO bank_templates_v2(name,folder) VALUES($name,'بانک')";
        cmd.Parameters.AddWithValue("$name", name.Trim());
        return cmd.ExecuteNonQuery() > 0;
    }

    public bool RenameHardwareTemplate(long id, string name)
    {
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = "UPDATE OR IGNORE bank_templates_v2 SET name=$name WHERE id=$id AND folder='بانک'";
        cmd.Parameters.AddWithValue("$name", name.Trim());
        cmd.Parameters.AddWithValue("$id", id);
        return cmd.ExecuteNonQuery() > 0;
    }

    public void DeleteHardwareTemplate(long id)
    {
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = "DELETE FROM bank_templates_v2 WHERE id=$id AND folder='بانک'";
        cmd.Parameters.AddWithValue("$id", id);
        cmd.ExecuteNonQuery();
    }

    public List<CalendarEvent> GetCalendarEvents(string date)
    {
        var result = new List<CalendarEvent>();
        using var c = Open(); using var cmd = c.CreateCommand();
        cmd.CommandText = "SELECT id,event_date,title FROM calendar_events WHERE event_date=$d ORDER BY id";
        cmd.Parameters.AddWithValue("$d", date); using var r = cmd.ExecuteReader();
        while (r.Read()) result.Add(new CalendarEvent { Id = r.GetInt64(0), EventDate = r.GetString(1), Title = r.GetString(2) });
        return result;
    }

    public void AddCalendarEvent(string date, string title)
    {
        using var c = Open(); using var cmd = c.CreateCommand();
        cmd.CommandText = "INSERT INTO calendar_events(event_date,title) VALUES($d,$t)";
        cmd.Parameters.AddWithValue("$d", date); cmd.Parameters.AddWithValue("$t", title); cmd.ExecuteNonQuery();
    }

    public void DeleteCalendarEvent(long id)
    {
        using var c = Open(); using var cmd = c.CreateCommand();
        cmd.CommandText = "DELETE FROM calendar_events WHERE id=$id";
        cmd.Parameters.AddWithValue("$id", id); cmd.ExecuteNonQuery();
    }
}

public sealed class CalendarEvent
{
    public long Id { get; set; }
    public string EventDate { get; set; } = "";
    public string Title { get; set; } = "";
    public override string ToString() => Title;
}

public sealed class HardwareTemplate
{
    public long Id { get; set; }
    public string Name { get; set; } = "";
}
