using DndServer.Session.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    /// <summary>
    /// A campaign's past sessions, for the GM's campaign page and the recap page (#187). A session's recap is the
    /// first journal entry the GM linked to it (CampaignJournalEntry.SessionId); their private notes are the next one.
    /// </summary>
    public partial class SessionSql
    {
        /// <summary>The campaign's ended sessions, newest first, with what the campaign page lists for each.</summary>
        public GetSessionHistoryResponse? GetSessionHistory(int campaignId)
        {
            const string sql = @"SELECT S.Id, S.SessionNumber, S.StartedTime, ISNULL(S.EndedTime, 0),
    (SELECT COUNT(*) FROM DndDb.dbo.Encounter WHERE SessionId = S.Id),
    (SELECT ISNULL(SUM(Amount), 0) FROM DndDb.dbo.SessionEvent WHERE SessionId = S.Id AND Kind = 3 AND Amount IS NOT NULL),
    R.Title
FROM DndDb.dbo.CampaignSession AS S
JOIN DndDb.dbo.CampaignName AS C ON S.CampaignId = C.Id
OUTER APPLY (SELECT TOP (1) J.Title FROM DndDb.dbo.CampaignJournalEntry AS J
             WHERE J.SessionId = S.Id AND J.AuthorUserId = C.UserId ORDER BY J.Id) AS R
WHERE S.CampaignId = @c AND S.Status = 2
ORDER BY S.SessionNumber DESC, S.Id DESC;
SELECT COUNT(*) + 1, (SELECT TOP (1) SessionNumber FROM DndDb.dbo.CampaignSession WHERE CampaignId = @c AND Status = 1)
FROM DndDb.dbo.CampaignSession WHERE CampaignId = @c;";
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                var response = new GetSessionHistoryResponse { Success = true, Message = "sessions retrieved" };
                using var r = cmd.ExecuteReader();
                while (r.Read())
                {
                    response.Sessions.Add(new SessionSummary
                    {
                        Id = r.GetInt32(0), SessionNumber = r.GetInt32(1), StartedTime = r.GetInt64(2), EndedTime = r.GetInt64(3),
                        Combats = r.GetInt32(4), LootGold = r.GetInt32(5), Title = r.IsDBNull(6) ? "" : r.GetString(6)
                    });
                }
                if (r.NextResult() && r.Read())
                {
                    // StartSession numbers a new session as the count of the campaign's sessions plus one.
                    response.NextSessionNumber = r.GetInt32(0);
                    response.LiveSessionNumber = r.IsDBNull(1) ? null : r.GetInt32(1);
                }
                return response;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>One ended session's recap: times, fights, loot, the GM's recap entry and their private notes.</summary>
        public GetSessionRecapResponse? GetSessionRecap(SessionInfo session)
        {
            var response = new GetSessionRecapResponse
            {
                Success = true, Message = "recap retrieved", SessionId = session.Id, SessionNumber = session.SessionNumber,
                CampaignId = session.CampaignId, CampaignName = session.CampaignName, IsLive = session.Status == 1
            };
            FillRecap(session.Id, response);
            const string sql = @"SELECT ISNULL(SUM(Amount), 0) FROM DndDb.dbo.SessionEvent WHERE SessionId = @s AND Kind = 3 AND Amount IS NOT NULL;
SELECT TOP (2) J.Id, J.Title, J.Body, J.IsShared, CONVERT(char(10), J.SessionDate, 23)
FROM DndDb.dbo.CampaignJournalEntry AS J
JOIN DndDb.dbo.CampaignName AS C ON J.CampaignId = C.Id
WHERE J.SessionId = @s AND J.AuthorUserId = C.UserId
ORDER BY J.Id";
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@s", SqlDbType.Int).Value = session.Id;
                using var r = cmd.ExecuteReader();
                if (r.Read()) response.LootGold = r.GetInt32(0);
                r.NextResult();
                if (r.Read())
                {
                    response.RecapEntryId = r.GetInt32(0);
                    response.RecapTitle = r.GetString(1);
                    response.RecapBody = r.GetString(2);
                    response.RecapShared = r.GetBoolean(3);
                    response.RecapDate = r.GetString(4);
                }
                if (r.Read())
                {
                    response.NotesEntryId = r.GetInt32(0);
                    response.Notes = r.GetString(2);
                }
                return response;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }
    }
}
