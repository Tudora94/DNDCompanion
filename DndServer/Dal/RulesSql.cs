using DndServer.Rules.Models;
using System.Data;
using System.Data.SqlClient;
using System.Text.Json;

namespace DndServer.Dal
{
    /// <summary>Reads the rules content (RulesEntry), seeded from the SRD by SQL/SeedSrd521Level1Rules.sql.</summary>
    public class RulesSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        /// <summary>
        /// A string that changes whenever an entry of the rules version is added, changed or removed (the latest
        /// UpdateTime and the number of entries), "" if the version has no entries, or null on error.
        /// </summary>
        public string? GetRevision(string rulesVersion)
        {
            const string sql = @"SELECT COUNT(*), ISNULL(MAX(UpdateTime), 0) FROM DndDb.dbo.RulesEntry WHERE RulesVersion = @version";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@version", SqlDbType.VarChar, 20).Value = rulesVersion;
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

        /// <summary>Every entry of the rules version, in Kind then SortOrder order, or null on error.</summary>
        public List<RulesEntryModel>? GetEntries(string rulesVersion)
        {
            const string sql = @"SELECT Kind, EntryKey, Name, Source, SortOrder, DataJson FROM DndDb.dbo.RulesEntry
WHERE RulesVersion = @version ORDER BY Kind, SortOrder, Name";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@version", SqlDbType.VarChar, 20).Value = rulesVersion;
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
