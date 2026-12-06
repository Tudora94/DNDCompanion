using DndServer.Rules.Models;
using System.Data;
using System.Data.SqlClient;
using System.Text.Json;

namespace DndServer.Dal
{
    /// <summary>
    /// Reads the rules content (RulesEntry), seeded from the SRD by SQL/SeedSrd521Level1Rules.sql (what the character
    /// creation wizard needs) and SQL/SeedSrd521Reference.sql (the reference kinds below).
    /// </summary>
    public class RulesSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        /// <summary>
        /// The kinds looked up during play rather than in the wizard (#204). GetRules leaves them out, so the wizard's
        /// download stays small; the app reads them by kind (GetKind), by search or one at a time.
        /// </summary>
        public static readonly string[] ReferenceKinds = { "monster", "spell", "condition", "equipment", "magic-item", "class-level" };

        // Constants, not user input, so they can go into the SQL text.
        static readonly string NotReference = "Kind NOT IN (" + string.Join(", ", ReferenceKinds.Select(k => $"'{k}'")) + ")";

        /// <summary>The most entries one search returns.</summary>
        public const int MaxSearchResults = 200;

        /// <summary>
        /// A string that changes whenever an entry of the rules version is added, changed or removed (the latest
        /// UpdateTime and the number of entries), "" if the version has no entries, or null on error.
        /// With a kind, only that kind's entries count; without, every entry except the reference kinds.
        /// </summary>
        public string? GetRevision(string rulesVersion, string? kind = null)
        {
            string sql = @"SELECT COUNT(*), ISNULL(MAX(UpdateTime), 0) FROM DndDb.dbo.RulesEntry WHERE RulesVersion = @version AND "
                + (kind == null ? NotReference : "Kind = @kind");
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@version", SqlDbType.VarChar, 20).Value = rulesVersion;
                if (kind != null)
                    cmd.Parameters.Add("@kind", SqlDbType.VarChar, 30).Value = kind;
                using SqlDataReader reader = cmd.ExecuteReader();
                reader.Read();
                int count = reader.GetInt32(0);
                long latest = reader.GetInt64(1);
                return count == 0 ? "" : $"{latest}-{count}";
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>
        /// The entries of the rules version, in Kind then SortOrder order, or null on error. With a kind, only that
        /// kind's; without, every kind except the reference kinds.
        /// </summary>
        public List<RulesEntryModel>? GetEntries(string rulesVersion, string? kind = null)
        {
            string sql = @"SELECT Kind, EntryKey, Name, Source, SortOrder, DataJson FROM DndDb.dbo.RulesEntry
WHERE RulesVersion = @version AND " + (kind == null ? NotReference : "Kind = @kind") + " ORDER BY Kind, SortOrder, Name";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@version", SqlDbType.VarChar, 20).Value = rulesVersion;
                if (kind != null)
                    cmd.Parameters.Add("@kind", SqlDbType.VarChar, 30).Value = kind;
                using SqlDataReader reader = cmd.ExecuteReader();
                var entries = new List<RulesEntryModel>();
                while (reader.Read())
                {
                    using var data = JsonDocument.Parse(reader.GetString(5));
                    entries.Add(new RulesEntryModel
                    {
                        Kind = reader.GetString(0),
                        Key = reader.GetString(1),
                        Name = reader.GetString(2),
                        Source = reader.GetString(3),
                        SortOrder = reader.GetInt32(4),
                        Data = data.RootElement.Clone()
                    });
                }
                return entries;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>One entry; null if there's none (failed is false) or on error (failed is true).</summary>
        public RulesEntryModel? GetEntry(string rulesVersion, string kind, string key, out bool failed)
        {
            const string sql = @"SELECT Kind, EntryKey, Name, Source, SortOrder, DataJson FROM DndDb.dbo.RulesEntry
WHERE RulesVersion = @version AND Kind = @kind AND EntryKey = @key";
            failed = false;
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@version", SqlDbType.VarChar, 20).Value = rulesVersion;
                cmd.Parameters.Add("@kind", SqlDbType.VarChar, 30).Value = kind;
                cmd.Parameters.Add("@key", SqlDbType.VarChar, 100).Value = key;
                using SqlDataReader reader = cmd.ExecuteReader();
                if (!reader.Read())
                    return null;
                using var data = JsonDocument.Parse(reader.GetString(5));
                return new RulesEntryModel
                {
                    Kind = reader.GetString(0),
                    Key = reader.GetString(1),
                    Name = reader.GetString(2),
                    Source = reader.GetString(3),
                    SortOrder = reader.GetInt32(4),
                    Data = data.RootElement.Clone()
                };
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                failed = true;
                return null;
            }
        }

        /// <summary>
        /// Entries of one kind whose name contains the query (any case), in SortOrder order, without their details:
        /// key, name, source and the one-line summary the reference seed puts in DataJson's "line". Spells can also be
        /// narrowed to a class ("wizard") and a spell level (0 for cantrips). Null on error.
        /// </summary>
        public List<RulesSearchResult>? Search(string rulesVersion, string kind, string query, string? spellClass, int? spellLevel, int limit)
        {
            // JSON_QUERY and JSON_VALUE (not OPENJSON) so this works at any database compatibility level.
            string sql = @"SELECT TOP (@limit) EntryKey, Name, Source, ISNULL(JSON_VALUE(DataJson, '$.line'), '')
FROM DndDb.dbo.RulesEntry
WHERE RulesVersion = @version AND Kind = @kind AND Name LIKE @name ESCAPE '\'"
                + (spellClass != null ? @" AND CHARINDEX('""' + @class + '""', ISNULL(JSON_QUERY(DataJson, '$.classes'), '')) > 0" : "")
                + (spellLevel != null ? " AND TRY_CAST(JSON_VALUE(DataJson, '$.level') AS int) = @level" : "")
                + " ORDER BY SortOrder, Name";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@limit", SqlDbType.Int).Value = limit;
                cmd.Parameters.Add("@version", SqlDbType.VarChar, 20).Value = rulesVersion;
                cmd.Parameters.Add("@kind", SqlDbType.VarChar, 30).Value = kind;
                var escaped = query.Replace("\\", "\\\\").Replace("%", "\\%").Replace("_", "\\_").Replace("[", "\\[");
                cmd.Parameters.Add("@name", SqlDbType.NVarChar, 210).Value = "%" + escaped + "%";
                if (spellClass != null)
                    cmd.Parameters.Add("@class", SqlDbType.VarChar, 30).Value = spellClass;
                if (spellLevel != null)
                    cmd.Parameters.Add("@level", SqlDbType.Int).Value = spellLevel.Value;
                using SqlDataReader reader = cmd.ExecuteReader();
                var results = new List<RulesSearchResult>();
                while (reader.Read())
                {
                    results.Add(new RulesSearchResult
                    {
                        Key = reader.GetString(0),
                        Name = reader.GetString(1),
                        Source = reader.GetString(2),
                        Line = reader.GetString(3)
                    });
                }
                return results;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>True if the rules version has an entry of this kind and key. Fails closed (false on error).</summary>
        public bool EntryExists(string rulesVersion, string kind, string key)
        {
            const string sql = @"SELECT 1 FROM DndDb.dbo.RulesEntry WHERE RulesVersion = @version AND Kind = @kind AND EntryKey = @key";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@version", SqlDbType.VarChar, 20).Value = rulesVersion;
                cmd.Parameters.Add("@kind", SqlDbType.VarChar, 30).Value = kind;
                cmd.Parameters.Add("@key", SqlDbType.VarChar, 100).Value = key;
                var result = cmd.ExecuteScalar();
                return result != null && result != DBNull.Value;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }
    }
}
