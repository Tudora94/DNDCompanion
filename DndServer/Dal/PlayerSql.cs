using System.Data.SqlClient;
using System.Data;
using DndServer.User.Models;
using DndServer.Campaign.Models;
using DndServer.Player.Models;
using System.Reflection;


namespace DndServer.Dal
{
    public class PlayerSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        public bool ValidateRoomCode(string roomCode)
        {
            SqlConnection conn = new SqlConnection();
            connections.SqlOpenConnection(conn);

            string Query = @"IF EXISTS(SELECT * FROM DndDb.dbo.CampaignRoomCode WHERE CampaignCode = @code AND ExpiryDateTime > @time) SELECT 1";

            SqlCommand cmd = new SqlCommand(Query, conn);
            string currentTimeSql = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss.fff");

            cmd.Parameters.Add("@code", SqlDbType.VarChar).Value = roomCode;
            cmd.Parameters.Add("@time", SqlDbType.DateTime).Value = currentTimeSql;
            SqlDataReader reader = cmd.ExecuteReader();

            if (reader.Read())
            {
                connections.SQLCloseConnection(conn);
                return true;
            }
            else
            {
                connections.SQLCloseConnection(conn);
                return false;
            }
        }

        /// <summary>
        /// Joins the character to the campaign with that code and, the first time it joins one, makes its starting
        /// equipment (#228), in one transaction. Returns (0, "") if either fails.
        /// </summary>
        public (int campaignId, string campaignName) AddPlayerToCampaign(PlayerToCampaignRequest request)
        {
            using SqlConnection conn = new SqlConnection();
            try
            {
                connections.SqlOpenConnection(conn);
                using SqlTransaction transaction = conn.BeginTransaction();

                string query = @"DndDb.dbo.AddPlayerToCampaign";
                SqlCommand command = new SqlCommand(query, conn, transaction);
                command.CommandType = CommandType.StoredProcedure;

                command.Parameters.Add("@userId", SqlDbType.Int).Value = request.UserId;
                command.Parameters.Add("@updateTime", SqlDbType.BigInt).Value = request.UpdateTime;
                command.Parameters.Add("@characterId", SqlDbType.Int).Value = request.CharacterId;
                command.Parameters.Add("@roomCode", SqlDbType.VarChar).Value = request.RoomCode;

                command.Parameters.Add("@campaignId", SqlDbType.Int);
                command.Parameters["@campaignId"].Direction = ParameterDirection.Output;
                command.Parameters.Add("@campaignName", SqlDbType.VarChar, 255);
                command.Parameters["@campaignName"].Direction = ParameterDirection.Output;


                command.ExecuteNonQuery();
                var campaignValue = command.Parameters["@campaignId"].Value;
                int campaignId = campaignValue == DBNull.Value ? 0 : Convert.ToInt32(campaignValue);
                string campaignName = command.Parameters["@campaignName"].Value.ToString()??"";

                if (campaignId != 0)
                {
                    StartingEquipmentSql.Give(conn, transaction, request.UserId, request.CharacterId, request.UpdateTime);
                }
                transaction.Commit();
                connections.SQLCloseConnection(conn);
                return (campaignId, campaignName);

            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return (0, string.Empty);
            }

        }
        public int AddPlayer(NewCharacterModel model)
        {
            SqlConnection conn = new SqlConnection();

            try
            {
                connections.SqlOpenConnection(conn);

                string query = @"DndDb.dbo.AddNewPlayer";
                SqlCommand command = new SqlCommand(query, conn);
                command.CommandType = CommandType.StoredProcedure;

                command.Parameters.Add("@name", SqlDbType.VarChar).Value = model.Name;
                command.Parameters.Add("@userId", SqlDbType.Int).Value = model.UserId;
                command.Parameters.Add("@updateTime", SqlDbType.BigInt).Value = model.UpdateTime;

                command.Parameters.Add("@playerId", SqlDbType.Int);
                command.Parameters["@playerId"].Direction = ParameterDirection.Output;

                int i = command.ExecuteNonQuery();
                int playerId = Convert.ToInt32(command.Parameters["@playerId"].Value);

                connections.SQLCloseConnection(conn);
                return playerId;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                connections.SQLCloseConnection(conn);
                return 0;
            }


        }

        public object GetPlayers(int UserId)
        {
            SqlConnection conn = new SqlConnection();

            try
            {
                connections.SqlOpenConnection(conn);

                string sqlString = @"SELECT PCN.ID, PCN.UserId, CampaignId, CharacterName, PCN.UpdateTime, CampaignName FROM DndDb.dbo.PlayerCharacterName AS PCN LEFT JOIN DndDb.dbo.CampaignName AS CN ON PCN.CampaignId = CN.Id WHERE PCN.UserId = @userId";
                SqlCommand command = new SqlCommand(sqlString, conn);

                command.Parameters.Add("userId", SqlDbType.Int).Value=UserId;

                DataTable dt = new DataTable();

                SqlDataAdapter da = new SqlDataAdapter(command);
                da.Fill(dt);
                connections.SQLCloseConnection(conn);
                return dt;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        public bool DeletePlayer(int characterId, int userId, long updateTime)
        {
            SqlConnection conn = new SqlConnection();
            try
            {
                connections.SqlOpenConnection( conn );
                string sqlString = @"UPDATE DndDb.dbo.Inventory SET PlayerId = NULL, UpdateTime = @updateTime WHERE PlayerId = @charId AND EXISTS (SELECT 1 FROM DndDb.dbo.PlayerCharacterName WHERE Id = @charId AND UserId = @userId) " + 
"DELETE B FROM DndDb.dbo.CharacterBuild AS B JOIN DndDb.dbo.PlayerCharacterName AS P ON B.CharacterId = P.Id WHERE P.UserId = @userId AND P.Id = @charId " +
"DELETE S FROM DndDb.dbo.CharacterSheet AS S JOIN DndDb.dbo.PlayerCharacterName AS P ON S.CharacterId = P.Id WHERE P.UserId = @userId AND P.Id = @charId " +
"DELETE N FROM DndDb.dbo.SessionNotice AS N JOIN DndDb.dbo.PlayerCharacterName AS P ON N.CharacterId = P.Id WHERE P.UserId = @userId AND P.Id = @charId " +
"DELETE R FROM DndDb.dbo.RollResult AS R JOIN DndDb.dbo.PlayerCharacterName AS P ON R.CharacterId = P.Id WHERE P.UserId = @userId AND P.Id = @charId " +
"UPDATE Q SET CharacterId = NULL, Closed = 1 FROM DndDb.dbo.RollRequest AS Q JOIN DndDb.dbo.PlayerCharacterName AS P ON Q.CharacterId = P.Id WHERE P.UserId = @userId AND P.Id = @charId " +
"DELETE X FROM DndDb.dbo.CombatCondition AS X JOIN DndDb.dbo.Combatant AS C ON X.CombatantId = C.Id JOIN DndDb.dbo.PlayerCharacterName AS P ON C.CharacterId = P.Id WHERE P.UserId = @userId AND P.Id = @charId " +
"DELETE A FROM DndDb.dbo.SessionAttendee AS A JOIN DndDb.dbo.PlayerCharacterName AS P ON A.CharacterId = P.Id WHERE P.UserId = @userId AND P.Id = @charId " +
"DELETE C FROM DndDb.dbo.Combatant AS C JOIN DndDb.dbo.PlayerCharacterName AS P ON C.CharacterId = P.Id WHERE P.UserId = @userId AND P.Id = @charId " +
"DELETE FROM DndDb.dbo.PlayerCharacterName WHERE UserId = @userId AND ID = @charId";
                SqlCommand command = new SqlCommand( sqlString, conn);

                command.Parameters.Add("userId", SqlDbType.Int).Value=userId;
                command.Parameters.Add("charId", SqlDbType.Int).Value = characterId;
                command.Parameters.Add("updateTime", SqlDbType.BigInt).Value = updateTime;

                command.ExecuteNonQuery();
                return true;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        public bool UpdatePlayer(UpdateCharacterRequest request)
        {
            SqlConnection conn = new SqlConnection();
            try
            {
                connections.SqlOpenConnection( conn );
                string sqlString = @"UPDATE DndDb.dbo.PlayerCharacterName SET CharacterName = @charName, UpdateTime = @updateTime WHERE ID = @playerId AND UserId = @userId";
                SqlCommand command = new SqlCommand(sqlString, conn);

                command.Parameters.Add("charName", SqlDbType.VarChar).Value = request.Name;
                command.Parameters.Add("updateTime", SqlDbType.BigInt).Value = request.UpdateTime;
                command.Parameters.Add("playerId", SqlDbType.Int).Value = request.Id;
                command.Parameters.Add("userId", SqlDbType.Int).Value = request.UserId;

                command.ExecuteNonQuery();
                return true;
            } catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

    }
}
