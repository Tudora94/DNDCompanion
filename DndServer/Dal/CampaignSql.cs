using System.Data.SqlClient;
using System.Data;
using DndServer.User.Models;
using DndServer.Campaign.Models;



namespace DndServer.Dal

{
    public class CampaignSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        public int CreateCampaign(string username, string campaignName, long updateTime)
        {
            try
            {
                SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);

                int CampaignId = 0;

                string setCampaignId = @"DndDb.dbo.CreateCampaign";
                SqlCommand cmdSetCampaignId = new SqlCommand(setCampaignId, conn);
                cmdSetCampaignId.CommandType = CommandType.StoredProcedure;

                cmdSetCampaignId.Parameters.Add("@username", SqlDbType.VarChar).Value = username;
                cmdSetCampaignId.Parameters.Add("@CampaignName", SqlDbType.VarChar).Value = campaignName;
                cmdSetCampaignId.Parameters.Add("@updateTime", SqlDbType.BigInt).Value = updateTime;

                cmdSetCampaignId.Parameters.Add("@CampaignId", SqlDbType.Int);
                cmdSetCampaignId.Parameters["@CampaignId"].Direction = ParameterDirection.Output;

                int i = cmdSetCampaignId.ExecuteNonQuery();

                CampaignId = Convert.ToInt32(cmdSetCampaignId.Parameters["@CampaignId"].Value);

                return CampaignId;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return 0;
            }
        }

        public CampaignListModel getCampaigns(int userId)
        {
            SqlConnection conn = new SqlConnection();
            connections.SqlOpenConnection(conn);

            string sqlString = @"Select Id, CampaignName, UpdateTime, Archived FROM DndDb.dbo.CampaignName WHERE UserId = @userId";
            SqlCommand CmdGetCampaigns = new SqlCommand(sqlString, conn);

            CmdGetCampaigns.Parameters.Add("userId", SqlDbType.Int).Value=userId;

            DataTable dt = new DataTable();

            SqlDataAdapter da = new SqlDataAdapter(CmdGetCampaigns);
            da.Fill(dt);
            connections.SQLCloseConnection(conn);

            CampaignListModel campaignListModel = new CampaignListModel();

            foreach(DataRow dr in dt.Rows)
            {
                GetCampaignModel getCampaignModel = new GetCampaignModel();
                getCampaignModel.CampaignId = Convert.ToInt32(dr[0]);
                getCampaignModel.Name = dr[1].ToString() ?? "";
                getCampaignModel.UpdateTime = (long)(dr[2] ?? 0);
                getCampaignModel.userId = userId;
                getCampaignModel.Archived = Convert.ToBoolean(dr[3]);
                campaignListModel.CampaignModels.Add(getCampaignModel);
            }

            return campaignListModel;
        }

        public DataSet GetCampaign(int campaignId)
        {

            SqlConnection conn = new SqlConnection();
            CampaignModel campaign = new CampaignModel();

            connections.SqlOpenConnection(conn);

            string sqlString = @"SELECT CN.Id, CN.CampaignName, CD.advancementType, CD.hpType, CD.weightType, CD.goldWeight FROM DndDb.dbo.CampaignName AS CN  JOIN Dnddb.dbo.CampaignData AS CD ON CN.Id = CD.CampaignId WHERE CN.Id = @campaignId ;" +
                @"SELECT PHB_5TH_EDITION_CONTENT, HOMEBREW_CONTENT, ONLINE_CONTENT, OTHER_SOURCE_CONTENT FROM DndDb.dbo.CampaignSourceData WHERE CampaignId = @campaignId";
            SqlCommand CmdGetCampaign = new SqlCommand(sqlString, conn);

            CmdGetCampaign.Parameters.Add("@campaignId", SqlDbType.Int).Value=campaignId;

            SqlDataAdapter adapter = new SqlDataAdapter(CmdGetCampaign);

            DataSet ds = new DataSet();
            adapter.Fill(ds);

            connections.SQLCloseConnection(conn);

            return ds;
        }

        public bool setRoomCode(CampaignCode code, int campaignId)
        {
            SqlConnection conn = new SqlConnection();
            try
            {
                connections.SqlOpenConnection(conn);

                string sqlString = @"IF EXISTS (SELECT * FROM DndDb.dbo.CampaignRoomCode WHERE CampaignId = @CampaignId) " +
                    @"BEGIN " +
                    @"UPDATE DndDb.dbo.CampaignRoomCode SET CampaignCode = @CampaignCode, ExpiryDateTime = DATEADD(d,1,GETDATE()) " +
                    @"WHERE CampaignId = @CampaignId END " +
                    @"ELSE BEGIN INSERT INTO DndDb.dbo.CampaignRoomCode VALUES(@CampaignId, @CampaignCode, DATEADD(d,1,GETDATE())) END";

                SqlCommand cmdSetRoomCode = new SqlCommand(sqlString, conn);
                cmdSetRoomCode.Parameters.Add("@CampaignCode", SqlDbType.VarChar).Value = code.CampaignRoomCode;
                cmdSetRoomCode.Parameters.Add("@CampaignId", SqlDbType.Int).Value = campaignId;

                cmdSetRoomCode.ExecuteNonQuery();

                connections.SQLCloseConnection(conn);
                return true;
            } catch (Exception ex)
            { 
                DbSettings.LogFailure(ex);
                return false; 
            }


        }

        /// <summary>The campaign's join code if it hasn't expired, "" if there isn't one, or null if the lookup failed.</summary>
        public string? GetRoomCode(int campaignId)
        {
            try
            {
                using var conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using var cmd = new SqlCommand("SELECT TOP (1) CampaignCode FROM DndDb.dbo.CampaignRoomCode WHERE CampaignId = @CampaignId AND ExpiryDateTime > GETDATE()", conn);
                cmd.Parameters.Add("@CampaignId", SqlDbType.Int).Value = campaignId;
                return cmd.ExecuteScalar() as string ?? "";
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        public string setCampaignAttributes(CampaignModel model)
        {
            try
            {
                SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);

                string sqlString = @"DndDb.dbo.SetCampaignAttributes";
                SqlCommand cmdSetAttributes = new SqlCommand(sqlString, conn);
                cmdSetAttributes.CommandType = CommandType.StoredProcedure;


                cmdSetAttributes.Parameters.Add("@campaignId", SqlDbType.Int).Value = model.CampaignID;
                cmdSetAttributes.Parameters.Add("@campaign", SqlDbType.VarChar).Value = model.CampaignName;
                cmdSetAttributes.Parameters.Add("@phb", SqlDbType.Bit).Value = model.Sources.PHB_5TH_EDITION_CONTENT1;
                cmdSetAttributes.Parameters.Add("@home", SqlDbType.Bit).Value = model.Sources.HOMEBREW_CONTENT1;
                cmdSetAttributes.Parameters.Add("@online", SqlDbType.Bit).Value = model.Sources.ONLINE_CONTENT1;
                cmdSetAttributes.Parameters.Add("@other", SqlDbType.Bit).Value = model.Sources.OTHER_SOURCE_CONTENT1;
                cmdSetAttributes.Parameters.Add("@advancement", SqlDbType.Bit).Value = model.AdvancementType;
                cmdSetAttributes.Parameters.Add("@hpType", SqlDbType.Bit).Value = model.HpType;
                cmdSetAttributes.Parameters.Add("@weightType", SqlDbType.Bit).Value = model.WeightType;
                cmdSetAttributes.Parameters.Add("@goldWeight", SqlDbType.Bit).Value = model.GoldWeight;

                cmdSetAttributes.ExecuteNonQuery();
                connections.SQLCloseConnection(conn);

                return "Update Successful";
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Update Failed";
            }

        }

        public List<CampaignPlayerModel> getPlayers(int campaignId)
        {
            List<CampaignPlayerModel> players = new List<CampaignPlayerModel>();

            SqlConnection conn = new SqlConnection();
            connections.SqlOpenConnection(conn);

            string sql = @"SELECT P.Id, username, firstName, CharacterName, P.UpdateTime, P.LevelUpPending,
    S.ClassName, S.Level, S.CurrentHp, S.MaxHp, S.TempHp, S.ArmorClass, S.Conditions
FROM DndDb.dbo.PlayerCharacterName AS P
JOIN DndDb.dbo.Users AS U ON P.UserId = U.Id
JOIN DndDb.dbo.UserDetails AS UD ON P.UserId = UD.userId
LEFT JOIN DndDb.dbo.CharacterSheet AS S ON S.CharacterId = P.Id
WHERE CampaignId = @campaignId";
            SqlCommand cmd = new SqlCommand(sql, conn);

            cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = campaignId;
            DataTable dt = new DataTable();

            SqlDataAdapter da = new SqlDataAdapter(cmd);
            da.Fill(dt);
            connections.SQLCloseConnection(conn);

            foreach(DataRow dr in dt.Rows)
            {
                CampaignPlayerModel model = new CampaignPlayerModel();
                model.Id = Convert.ToInt32(dr[0]);
                model.Username = Convert.ToString(dr[1]);
                model.FirstName = Convert.ToString(dr[2]);
                model.CharachterName = Convert.ToString(dr[3]);
                model.UpdateTime = Convert.ToInt64(dr[4]);
                model.LevelUpPending = Convert.ToBoolean(dr["LevelUpPending"]);
                if (dr["Level"] != DBNull.Value) // character has a saved sheet
                {
                    model.HasSheet = true;
                    model.ClassName = Convert.ToString(dr["ClassName"]) ?? "";
                    model.Level = Convert.ToInt32(dr["Level"]);
                    model.CurrentHp = Convert.ToInt32(dr["CurrentHp"]);
                    model.MaxHp = Convert.ToInt32(dr["MaxHp"]);
                    model.TempHp = Convert.ToInt32(dr["TempHp"]);
                    model.ArmorClass = Convert.ToInt32(dr["ArmorClass"]);
                    model.Conditions = CharacterSheetSql.SplitConditions(Convert.ToString(dr["Conditions"]));
                }

                players.Add(model);
            }
            return players;
        }

        public bool checkCampaignName(string campaignName, int userId)
        {
            var ret = false;

            SqlConnection conn = new SqlConnection();
            connections.SqlOpenConnection(conn);

            string Sql = @"IF EXISTS(SELECT * FROM DndDb.dbo.CampaignName WHERE CampaignName = @campaignName AND UserId = @userId)SELECT 1";

            var cmd = new SqlCommand(Sql, conn);
            cmd.Parameters.Add("@campaignName", SqlDbType.VarChar).Value = campaignName;
            cmd.Parameters.Add("@userId", SqlDbType.Int).Value = userId;

            SqlDataReader reader = cmd.ExecuteReader();
            if (reader.Read())
            {
                connections.SQLCloseConnection(conn);
                ret = false;
            }
            else
            {
                connections.SQLCloseConnection(conn);
                ret = true;
            }

            return ret;
        }

        /// <summary>
        /// Archives or restores a campaign. Archiving also ends a live session and drops the invite code,
        /// so no one new can join. Players keep reading its journal and recaps.
        /// </summary>
        /// <summary>
        /// Renames a campaign, leaving its other settings alone. Returns 1 if renamed, 0 if the GM already has another
        /// campaign by that name, -1 on error.
        /// </summary>
        public int renameCampaign(int campaignId, string name, long updateTime)
        {
            const string sql = @"UPDATE C SET CampaignName = @name, UpdateTime = @updateTime
FROM DndDb.dbo.CampaignName AS C
WHERE C.Id = @campaignId AND NOT EXISTS
    (SELECT 1 FROM DndDb.dbo.CampaignName AS O WHERE O.UserId = C.UserId AND O.CampaignName = @name AND O.Id <> C.Id)";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = campaignId;
                cmd.Parameters.Add("@name", SqlDbType.VarChar, 255).Value = name;
                cmd.Parameters.Add("@updateTime", SqlDbType.BigInt).Value = updateTime;
                return cmd.ExecuteNonQuery() == 1 ? 1 : 0;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return -1;
            }
        }

        public bool setArchived(int campaignId, bool archived, long updateTime)
        {
            const string sql = @"SET XACT_ABORT ON;
BEGIN TRANSACTION;
UPDATE DndDb.dbo.CampaignName SET Archived = @archived, UpdateTime = @updateTime WHERE Id = @campaignId;
IF @archived = 1
BEGIN
    UPDATE DndDb.dbo.CampaignSession SET Status = 2, EndedTime = @updateTime, UpdateTime = @updateTime WHERE CampaignId = @campaignId AND Status = 1;
    DELETE FROM DndDb.dbo.CampaignRoomCode WHERE CampaignId = @campaignId;
END
COMMIT;";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = campaignId;
                cmd.Parameters.Add("@archived", SqlDbType.Bit).Value = archived;
                cmd.Parameters.Add("@updateTime", SqlDbType.BigInt).Value = updateTime;
                cmd.ExecuteNonQuery();
                return true;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        /// <summary>
        /// Takes a character out of the campaign. The character stays its player's; the campaign's items it holds go
        /// back to the campaign's unassigned items, and it leaves any live session. False if it isn't in the campaign.
        /// </summary>
        public bool removePlayer(int campaignId, int characterId, long updateTime)
        {
            const string sql = @"SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF EXISTS (SELECT 1 FROM DndDb.dbo.PlayerCharacterName WHERE Id = @characterId AND CampaignId = @campaignId)
BEGIN
    UPDATE DndDb.dbo.Inventory SET PlayerId = NULL, UpdateTime = @updateTime WHERE PlayerId = @characterId AND CampaignId = @campaignId;
    DELETE A FROM DndDb.dbo.SessionAttendee AS A JOIN DndDb.dbo.CampaignSession AS S ON A.SessionId = S.Id
        WHERE A.CharacterId = @characterId AND S.CampaignId = @campaignId AND S.Status = 1;
    UPDATE DndDb.dbo.CampaignSession SET UpdateTime = @updateTime WHERE CampaignId = @campaignId AND Status = 1;
    UPDATE DndDb.dbo.PlayerCharacterName SET CampaignId = NULL, LevelUpPending = 0, UpdateTime = @updateTime WHERE Id = @characterId;
    UPDATE DndDb.dbo.CampaignName SET UpdateTime = @updateTime WHERE Id = @campaignId;
    SELECT 1;
END
COMMIT;";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = campaignId;
                cmd.Parameters.Add("@characterId", SqlDbType.Int).Value = characterId;
                cmd.Parameters.Add("@updateTime", SqlDbType.BigInt).Value = updateTime;
                var result = cmd.ExecuteScalar();
                return result != null && result != DBNull.Value;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        /// <summary>
        /// Awards each character one level for its player to take. All of them must be in the campaign and below
        /// level 20, or nothing changes. Returns how many were awarded, or -1 if any wasn't allowed.
        /// </summary>
        public int awardLevel(int campaignId, List<int> characterIds, long updateTime)
        {
            const string sql = @"SET XACT_ABORT ON;
BEGIN TRANSACTION;
DECLARE @ids TABLE (Id int PRIMARY KEY);
INSERT INTO @ids SELECT DISTINCT CAST(value AS int) FROM OPENJSON(@idsJson);
IF EXISTS (SELECT 1 FROM @ids AS I
    LEFT JOIN DndDb.dbo.PlayerCharacterName AS P ON P.Id = I.Id AND P.CampaignId = @campaignId
    LEFT JOIN DndDb.dbo.CharacterSheet AS S ON S.CharacterId = P.Id
    WHERE P.Id IS NULL OR ISNULL(S.Level, 1) >= 20)
BEGIN
    ROLLBACK;
    SELECT -1;
    RETURN;
END
UPDATE P SET LevelUpPending = 1, UpdateTime = @updateTime
FROM DndDb.dbo.PlayerCharacterName AS P JOIN @ids AS I ON P.Id = I.Id;
DECLARE @n int = @@ROWCOUNT;
COMMIT;
SELECT @n;";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = campaignId;
                cmd.Parameters.Add("@idsJson", SqlDbType.NVarChar).Value = System.Text.Json.JsonSerializer.Serialize(characterIds);
                cmd.Parameters.Add("@updateTime", SqlDbType.BigInt).Value = updateTime;
                return Convert.ToInt32(cmd.ExecuteScalar());
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return -1;
            }
        }

        public bool deleteCampaign(int campaignId)
        {
            SqlConnection conn = new SqlConnection();
            connections.SqlOpenConnection(conn);

            // All-or-nothing: the campaign, its items, sessions and journal go together, or nothing is removed.
            string Sql = @"SET XACT_ABORT ON;
  BEGIN TRANSACTION;
  DELETE FROM DndDb.dbo.CampaignSourceData WHERE CampaignId = @CampaignId;
  DELETE FROM DndDb.dbo.CampaignData WHERE CampaignId = @CampaignId;
  UPDATE DndDb.dbo.PlayerCharacterName SET CampaignId = NULL WHERE CampaignId = @CampaignID;
  DELETE FROM DndDb.dbo.CampaignRoomCode WHERE CampaignId = @CampaignID;
  DELETE FROM DndDb.dbo.CampaignJournalEntry WHERE CampaignId = @CampaignId;
  DELETE N FROM DndDb.dbo.SessionNotice AS N JOIN DndDb.dbo.CampaignSession AS S ON N.SessionId = S.Id WHERE S.CampaignId = @CampaignId;
  DELETE R FROM DndDb.dbo.RollResult AS R JOIN DndDb.dbo.RollRequest AS Q ON R.RequestId = Q.Id JOIN DndDb.dbo.CampaignSession AS S ON Q.SessionId = S.Id WHERE S.CampaignId = @CampaignId;
  DELETE Q FROM DndDb.dbo.RollRequest AS Q JOIN DndDb.dbo.CampaignSession AS S ON Q.SessionId = S.Id WHERE S.CampaignId = @CampaignId;
  DELETE X FROM DndDb.dbo.CombatCondition AS X JOIN DndDb.dbo.Combatant AS C ON X.CombatantId = C.Id JOIN DndDb.dbo.Encounter AS E ON C.EncounterId = E.Id JOIN DndDb.dbo.CampaignSession AS S ON E.SessionId = S.Id WHERE S.CampaignId = @CampaignId;
  DELETE E FROM DndDb.dbo.SessionEvent AS E JOIN DndDb.dbo.CampaignSession AS S ON E.SessionId = S.Id WHERE S.CampaignId = @CampaignId;
  DELETE A FROM DndDb.dbo.SessionAttendee AS A JOIN DndDb.dbo.CampaignSession AS S ON A.SessionId = S.Id WHERE S.CampaignId = @CampaignId;
  DELETE C FROM DndDb.dbo.Combatant AS C JOIN DndDb.dbo.Encounter AS E ON C.EncounterId = E.Id JOIN DndDb.dbo.CampaignSession AS S ON E.SessionId = S.Id WHERE S.CampaignId = @CampaignId;
  DELETE E FROM DndDb.dbo.Encounter AS E JOIN DndDb.dbo.CampaignSession AS S ON E.SessionId = S.Id WHERE S.CampaignId = @CampaignId;
  DELETE FROM DndDb.dbo.CampaignSession WHERE CampaignId = @CampaignId;
  DELETE X FROM DndDb.dbo.InventoryItemSection AS X JOIN DndDb.dbo.Inventory AS I ON X.ItemId = I.Id WHERE I.CampaignId = @CampaignId;
  DELETE FROM DndDb.dbo.Inventory WHERE CampaignId = @CampaignId;
  DELETE M FROM DndDb.dbo.PreparedMonster AS M JOIN DndDb.dbo.PreparedEncounter AS P ON M.PreparedEncounterId = P.Id WHERE P.CampaignId = @CampaignId;
  DELETE FROM DndDb.dbo.PreparedEncounter WHERE CampaignId = @CampaignId;
  DELETE X FROM DndDb.dbo.NpcSection AS X JOIN DndDb.dbo.Npc AS N ON X.NpcId = N.Id WHERE N.CampaignId = @CampaignId;
  DELETE FROM DndDb.dbo.Npc WHERE CampaignId = @CampaignId;
  DELETE FROM DndDb.dbo.PartyFund WHERE CampaignId = @CampaignId;
  DELETE FROM DndDb.dbo.CampaignName WHERE Id = @CampaignId;
  COMMIT;";

            var cmd = new SqlCommand(Sql, conn);
            cmd.Parameters.Add("@CampaignId", SqlDbType.Int).Value = campaignId;

            try
            {
                cmd.ExecuteNonQuery();
                connections.SQLCloseConnection(conn);

                return true;
            } catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                connections.SQLCloseConnection(conn);
                return false;
            }
        }

    }
}
