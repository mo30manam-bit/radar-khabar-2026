using Microsoft.Data.Sqlite;

namespace QcBank.Desktop;

public sealed class DesktopFeatureService
{
    private readonly string _dbPath = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "QC BANK", "qrsaver.db");

    private SqliteConnection Open()
    {
        var c = new SqliteConnection(new SqliteConnectionStringBuilder { DataSource = _dbPath, ForeignKeys = true }.ToString());
        c.Open();
        return c;
    }

    public void EnsureHistory()
    {
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = """
        CREATE TABLE IF NOT EXISTS qr_history(
          id INTEGER PRIMARY KEY AUTOINCREMENT, qr_id INTEGER NOT NULL, action TEXT NOT NULL,
          old_name TEXT, old_description TEXT, old_value TEXT, old_format TEXT,
          new_name TEXT, new_description TEXT, new_value TEXT, new_format TEXT, created_at INTEGER NOT NULL
        );
        CREATE TRIGGER IF NOT EXISTS qc_bank_qr_update_history
        AFTER UPDATE ON qr
        BEGIN
          INSERT INTO qr_history(qr_id,action,old_name,old_description,old_value,old_format,
            new_name,new_description,new_value,new_format,created_at)
          VALUES(OLD.id,'ویرایش',OLD.name,OLD.description,OLD.value,OLD.format,
            NEW.name,NEW.description,NEW.value,NEW.format,
            CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER));
        END;
        """;
        cmd.ExecuteNonQuery();
    }

    public void RenameFolder(string oldPath, string newPath)
    {
        if (string.IsNullOrWhiteSpace(oldPath)) throw new InvalidOperationException("پوشه ریشه قابل تغییر نام نیست.");
        newPath = newPath.Trim().Trim('/');
        if (string.IsNullOrWhiteSpace(newPath)) throw new InvalidOperationException("نام جدید معتبر نیست.");
        if (newPath == oldPath || newPath.StartsWith(oldPath + "/", StringComparison.OrdinalIgnoreCase))
            throw new InvalidOperationException("نمی‌توان پوشه را به داخل خودش منتقل یا هم‌نام کرد.");
        using var c = Open();
        using var tx = c.BeginTransaction();
        using var exists = c.CreateCommand();
        exists.Transaction = tx;
        exists.CommandText = "SELECT 1 FROM folders WHERE path=$p LIMIT 1";
        exists.Parameters.AddWithValue("$p", newPath);
        if (exists.ExecuteScalar() is not null) throw new InvalidOperationException("پوشه‌ای با این نام از قبل وجود دارد.");
        using var read = c.CreateCommand();
        read.Transaction = tx;
        read.CommandText = "SELECT path FROM folders WHERE path=$p OR path LIKE $prefix ORDER BY length(path)";
        read.Parameters.AddWithValue("$p", oldPath);
        read.Parameters.AddWithValue("$prefix", oldPath + "/%");
        var paths = new List<string>();
        using (var r = read.ExecuteReader()) while (r.Read()) paths.Add(r.GetString(0));
        if (paths.Count == 0) throw new InvalidOperationException("پوشه پیدا نشد.");
        foreach (var path in paths.OrderByDescending(x => x.Length))
        {
            var replacement = newPath + path[oldPath.Length..];
            using var updateRecords = c.CreateCommand();
            updateRecords.Transaction = tx;
            updateRecords.CommandText = "UPDATE qr SET folder=$new WHERE folder=$old";
            updateRecords.Parameters.AddWithValue("$new", replacement);
            updateRecords.Parameters.AddWithValue("$old", path);
            updateRecords.ExecuteNonQuery();
            using var delete = c.CreateCommand();
            delete.Transaction = tx;
            delete.CommandText = "DELETE FROM folders WHERE path=$p";
            delete.Parameters.AddWithValue("$p", path);
            delete.ExecuteNonQuery();
        }
        foreach (var path in paths.OrderBy(x => x.Length))
        {
            var replacement = newPath + path[oldPath.Length..];
            var parent = Path.GetDirectoryName(replacement.Replace('/', Path.DirectorySeparatorChar));
            if (!string.IsNullOrEmpty(parent)) AddPath(c, parent.Replace(Path.DirectorySeparatorChar, '/'), tx);
            using var insert = c.CreateCommand();
            insert.Transaction = tx;
            insert.CommandText = "INSERT OR IGNORE INTO folders(path) VALUES($p)";
            insert.Parameters.AddWithValue("$p", replacement);
            insert.ExecuteNonQuery();
        }
        tx.Commit();
    }

    public bool DeleteEmptyFolder(string path)
    {
        if (string.IsNullOrWhiteSpace(path)) return false;
        using var c = Open();
        using var tx = c.BeginTransaction();
        using var records = c.CreateCommand();
        records.Transaction = tx;
        records.CommandText = "SELECT COUNT(*) FROM qr WHERE folder=$p OR folder LIKE $prefix";
        records.Parameters.AddWithValue("$p", path);
        records.Parameters.AddWithValue("$prefix", path + "/%");
        if (Convert.ToInt64(records.ExecuteScalar()) > 0) return false;
        using var children = c.CreateCommand();
        children.Transaction = tx;
        children.CommandText = "SELECT COUNT(*) FROM folders WHERE path LIKE $prefix";
        children.Parameters.AddWithValue("$prefix", path + "/%");
        if (Convert.ToInt64(children.ExecuteScalar()) > 0) return false;
        using var delete = c.CreateCommand();
        delete.Transaction = tx;
        delete.CommandText = "DELETE FROM folders WHERE path=$p";
        delete.Parameters.AddWithValue("$p", path);
        var changed = delete.ExecuteNonQuery() > 0;
        tx.Commit();
        return changed;
    }

    public List<string> GetHistory(long id)
    {
        var result = new List<string>();
        using var c = Open();
        using var cmd = c.CreateCommand();
        cmd.CommandText = "SELECT action,old_name,new_name,old_value,new_value,created_at FROM qr_history WHERE qr_id=$id ORDER BY id DESC LIMIT 50";
        cmd.Parameters.AddWithValue("$id", id);
        using var r = cmd.ExecuteReader();
        while (r.Read())
        {
            var when = DateTimeOffset.FromUnixTimeMilliseconds(r.GetInt64(5)).ToLocalTime().ToString("yyyy/MM/dd HH:mm");
            result.Add($"{when} · {r.GetString(0)}\nعنوان: {r.GetString(1)} ← {r.GetString(2)}\nمحتوا: {Short(r.GetString(3))} ← {Short(r.GetString(4))}");
        }
        return result;
    }

    private static string Short(string? value) => string.IsNullOrEmpty(value) ? "—" : value.Length > 90 ? value[..90] + "…" : value;

    private static void AddPath(SqliteConnection c, string path, SqliteTransaction tx)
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
}