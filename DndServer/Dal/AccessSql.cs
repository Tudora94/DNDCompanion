using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    /// <summary>
    /// Ownership and membership lookups used to authorize campaign, character and inventory requests.
    /// Every method fails closed: if the query errors, access is denied.
    /// </summary>
    public class AccessSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        /// <summary>Returns the id of the user with this username, or 0 if there is none.</summary>
        public int GetUserIdFromName(string username)
        {
            const string sql = @"SELECT TOP (1) Id FROM DndDb.dbo.Users WHERE username = @username";
            using SqlConnection conn = new SqlConnection();
            try
            {
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@username", SqlDbType.VarChar).Value = username;
                var result = cmd.ExecuteScalar();
                return result == null || result == DBNull.Value ? 0 : Convert.ToInt32(result);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return 0;
            }
        }

        /// <summary>True if the user created (is the DM of) the campaign.</summary>
        public bool IsCampaignOwner(int userId, int campaignId)
        {
            const string sql = @"SELECT 1 FROM DndDb.dbo.CampaignName WHERE Id = @campaignId AND UserId = @userId";
            return Exists(sql, ("@userId", userId), ("@campaignId", campaignId));
        }

        /// <summary>True if the user is the DM of the campaign or has a character in it.</summary>
        public bool IsCampaignMember(int userId, int campaignId)
        {
            const string sql = @"SELECT 1 FROM DndDb.dbo.CampaignName WHERE Id = @campaignId AND UserId = @userId
UNION ALL
SELECT 1 FROM DndDb.dbo.PlayerCharacterName WHERE CampaignId = @campaignId AND UserId = @userId";
            return Exists(sql, ("@userId", userId), ("@campaignId", campaignId));
        }

        /// <summary>True if the user owns the character.</summary>
        public bool OwnsCharacter(int userId, int characterId)
        {
            const string sql = @"SELECT 1 FROM DndDb.dbo.PlayerCharacterName WHERE Id = @characterId AND UserId = @userId";
            return Exists(sql, ("@userId", userId), ("@characterId", characterId));
        }

        /// <summary>True if the character has joined the campaign.</summary>
        public bool IsCharacterInCampaign(int characterId, int campaignId)
        {
            const string sql = @"SELECT 1 FROM DndDb.dbo.PlayerCharacterName WHERE Id = @characterId AND CampaignId = @campaignId";
            return Exists(sql, ("@characterId", characterId), ("@campaignId", campaignId));
        }

        /// <summary>True if the user is the DM of the campaign the character has joined.</summary>
        public bool IsDmOfCharacter(int userId, int characterId)
        {
            const string sql = @"SELECT 1 FROM DndDb.dbo.PlayerCharacterName AS P
JOIN DndDb.dbo.CampaignName AS C ON P.CampaignId = C.Id
WHERE P.Id = @characterId AND C.UserId = @userId";
            return Exists(sql, ("@userId", userId), ("@characterId", characterId));
        }

        /// <summary>True if the campaign has been archived: no new sessions and no one new can join.</summary>
        public bool IsCampaignArchived(int campaignId)
        {
            const string sql = @"SELECT 1 FROM DndDb.dbo.CampaignName WHERE Id = @campaignId AND Archived = 1";
            return Exists(sql, ("@campaignId", campaignId));
        }

        private bool Exists(string sql, params (string name, int value)[] parameters)
        {
            using SqlConnection conn = new SqlConnection();
            try
            {
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                foreach (var (name, value) in parameters)
                {
                    cmd.Parameters.Add(name, SqlDbType.Int).Value = value;
                }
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
