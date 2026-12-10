namespace QcBank.Desktop;

public sealed class QrRecord
{
    public long Id { get; set; }
    public string Name { get; set; } = "";
    public string Value { get; set; } = "";
    public string Folder { get; set; } = "";
    public string Description { get; set; } = "";
    public string Format { get; set; } = "QR_CODE";
    public bool Marked { get; set; }
    public string DisplayFolder => string.IsNullOrWhiteSpace(Folder) ? "ریشه" : Folder;
}

public sealed class FolderEntry
{
    public string Path { get; set; } = "";
    public string DisplayName => string.IsNullOrEmpty(Path) ? "همه کدها" : Path;
    public override string ToString() => DisplayName;
}
