using DndServer.Journal.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    public class JournalSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        /// <summary>
        /// Entries in the campaign that the user may see: their own, plus every shared entry.
        /// Newest session first. Returns null on error.
        /// </summary>
        public List<JournalEntry>? GetEntries(int userId, int campaignId)
        {
            const string sql = @"SELECT J.Id, J.CampaignId, J.AuthorUserId, ISNULL(UD.firstName, U.username) AS AuthorName,
    CASE WHEN C.UserId = J.AuthorUserId THEN 1 ELSE 0 END AS IsDmEntry,
    J.Title, J.Body, CONVERT(char(10), J.SessionDate, 23) AS SessionDate, J.IsShared, J.CreatedTime, J.UpdateTime
FROM DndDb.dbo.CampaignJournalEntry AS J
JOIN DndDb.dbo.CampaignName AS C ON J.CampaignId = C.Id
JOIN DndDb.dbo.Users AS U ON J.AuthorUserId = U.Id
OUTER APPLY (SELECT TOP (1) firstName FROM DndDb.dbo.UserDetails WHERE userId = J.AuthorUserId) AS UD
WHERE J.CampaignId = @campaignId AND (J.IsShared = 1 OR J.AuthorUserId = @userId)
ORDER BY J.SessionDate DESC, J.CreatedTime DESC, J.Id DESC";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = campaignId;
                cmd.Parameters.Add("@userId", SqlDbType.Int).Value = userId;
                var entries = new List<JournalEntry>();
                using SqlDataReader r = cmd.ExecuteReader();
                while (r.Read())
                {
                    entries.Add(new JournalEntry
                    {
                        Id = r.GetInt32(0),
                        CampaignId = r.GetInt32(1),
                        AuthorUserId = r.GetInt32(2),
                        AuthorName = r.GetString(3),
                        IsDmEntry = r.GetInt32(4) == 1,
                        Title = r.GetString(5),
                        Body = r.GetString(6),
                        SessionDate = r.GetString(7),
                        IsShared = r.GetBoolean(8),
                        CreatedTime = r.GetInt64(9),
                        UpdateTime = r.GetInt64(10)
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

        /// <summary>Returns the new entry's id, or 0 on failure. The caller must check campaign membership first.</summary>
        public int CreateEntry(CreateJournalEntryRequest r)
        {
            const string sql = @"INSERT INTO DndDb.dbo.CampaignJournalEntry (CampaignId, AuthorUserId, Title, Body, SessionDate, IsShared, CreatedTime, UpdateTime, SessionId)
OUTPUT INSERTED.Id
VALUES (@campaignId, @userId, @title, @body, @sessionDate, @isShared, @updateTime, @updateTime, @sessionId)";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = r.CampaignId;
                cmd.Parameters.Add("@sessionId", SqlDbType.Int).Value = (object?)r.SessionId ?? DBNull.Value;
                AddFields(cmd, r);
                return Convert.ToInt32(cmd.ExecuteScalar());
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return 0;
            }
        }

        /// <summary>Updates an entry the user wrote. Returns false if there is no such entry.</summary>
        public bool UpdateEntry(UpdateJournalEntryRequest r)
        {
            const string sql = @"UPDATE DndDb.dbo.CampaignJournalEntry
SET Title = @title, Body = @body, SessionDate = @sessionDate, IsShared = @isShared, UpdateTime = @updateTime
WHERE Id = @entryId AND AuthorUserId = @userId";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@entryId", SqlDbType.Int).Value = r.EntryId;
                AddFields(cmd, r);
                return cmd.ExecuteNonQuery() > 0;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        /// <summary>Deletes an entry the user wrote. Returns false if there is no such entry.</summary>
        public bool DeleteEntry(int userId, int entryId)
        {
            const string sql = @"DELETE FROM DndDb.dbo.CampaignJournalEntry WHERE Id = @entryId AND AuthorUserId = @userId";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@entryId", SqlDbType.Int).Value = entryId;
                cmd.Parameters.Add("@userId", SqlDbType.Int).Value = userId;
                return cmd.ExecuteNonQuery() > 0;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        private static void AddFields(SqlCommand cmd, JournalEntryFields r)
        {
            cmd.Parameters.Add("@userId", SqlDbType.Int).Value = r.UserId;
            cmd.Parameters.Add("@title", SqlDbType.VarChar).Value = r.Title.Trim();
            cmd.Parameters.Add("@body", SqlDbType.VarChar).Value = r.Body ?? "";
            cmd.Parameters.Add("@sessionDate", SqlDbType.Date).Value = r.ParsedDate()!.Value;
            cmd.Parameters.Add("@isShared", SqlDbType.Bit).Value = r.IsShared;
            cmd.Parameters.Add("@updateTime", SqlDbType.BigInt).Value = r.UpdateTime;
        }
    }
}
