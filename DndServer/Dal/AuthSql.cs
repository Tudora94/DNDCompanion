using System.Data.SqlClient;
using System.Data;
using DndServer.User.Models;

namespace DndServer.Dal
{
    public class AuthSql
    {
        private SqlConnection conn = new SqlConnection();
        ConnectionsSql connections = new ConnectionsSql();

        public bool AddUser(UserModel user)
        {
            try
            {
                connections.SqlOpenConnection(conn);

                string createUser = @"INSERT INTO DndDb.dbo.Users VALUES (@username, @PasswordHash, @PasswordSalt);" +
                    @"INSERT INTO DndDb.dbo.UserDetails VALUES ((SELECT TOP(1) Id FROM DndDb.dbo.Users WHERE username = @username), @firstName)";
                SqlCommand cmd = new SqlCommand(createUser, conn);

                cmd.Parameters.Add("@username", SqlDbType.VarChar).Value = user.UserName;
                cmd.Parameters.Add("@PasswordHash", SqlDbType.VarBinary).Value = user.PasswordHash;
                cmd.Parameters.Add("@PasswordSalt", SqlDbType.VarBinary).Value = user.PaswordSalt;
                cmd.Parameters.Add("@firstName", SqlDbType.VarChar).Value = user.firstName;

                cmd.ExecuteNonQuery();
                connections.SQLCloseConnection(conn);

                return true;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }


        }

        public bool AddEmail(UserModel user, string email)
        {
            try
            {
                connections.SqlOpenConnection(conn);

                string addUserEmail = @"INSERT INTO DndDb.dbo.UserEmail VALUES ((SELECT TOP(1) Id FROM DndDb.dbo.Users WHERE username = @username), @email)";
                SqlCommand cmdEmail = new SqlCommand(addUserEmail, conn);

                cmdEmail.Parameters.Add("@username", SqlDbType.VarChar).Value = user.UserName;
                cmdEmail.Parameters.Add("@email", SqlDbType.VarChar).Value = email;

                cmdEmail.ExecuteNonQuery();

                connections.SQLCloseConnection(conn);
                return true;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        public bool CheckEmail(string email)
        {
            connections.SqlOpenConnection(conn);
            string checkEmail = @"IF EXISTS(SELECT * FROM DndDb.dbo.UserEmail WHERE Email = @email) SELECT 1";

            SqlCommand cmd = new SqlCommand(checkEmail, conn);

            cmd.Parameters.Add("@email", SqlDbType.VarChar).Value=email;
            SqlDataReader reader = cmd.ExecuteReader();

            if (reader.Read())
            {
                connections.SQLCloseConnection(conn);
                return false;
            }
            else
            {
                connections.SQLCloseConnection(conn);
                return true;
            }
        }

        public bool CheckUser(string user)
        {
            connections.SqlOpenConnection(conn);
            string checkEmail = @"IF EXISTS(SELECT * FROM DndDb.dbo.Users WHERE username = @user) SELECT 1";

            SqlCommand cmd = new SqlCommand(checkEmail, conn);

            cmd.Parameters.Add("@user", SqlDbType.VarChar).Value = user;
            SqlDataReader reader = cmd.ExecuteReader();

            if (reader.Read())
            {
                connections.SQLCloseConnection(conn);
                return false;
            }
            else
            {
                connections.SQLCloseConnection(conn);
                return true;
            }
        }

        public void LoginUser(string username, UserModel user)
        {
            DataTable dt = new DataTable();
            connections.SqlOpenConnection(conn);
            String login = @"SELECT Id, username, Hash, Salt FROM DndDb.dbo.Users WHERE username = @user";

            SqlCommand cmd = new SqlCommand(login, conn);

            cmd.Parameters.Add("@user", SqlDbType.VarChar).Value = username;
            SqlDataAdapter da = new SqlDataAdapter(cmd);
            da.Fill(dt);

            connections.SQLCloseConnection(conn);
            foreach(DataRow dr in dt.Rows)
            {
                user.Id = (int)dr[0];
                user.UserName = (string)dr[1];
                user.PasswordHash = (byte[])dr[2];
                user.PaswordSalt = (byte[])dr[3];
            }
        }

        /// <summary>
        /// Replaces a user's stored password hash and salt, used to move an old HMAC-SHA512 hash to PBKDF2 after a
        /// successful sign-in (#253). A failure is logged and ignored: the old hash still works.
        /// </summary>
        public bool UpdatePasswordHash(int userId, byte[] passwordHash, byte[] passwordSalt)
        {
            try
            {
                using var connection = new SqlConnection();
                connections.SqlOpenConnection(connection);
                var cmd = new SqlCommand(@"UPDATE DndDb.dbo.Users SET Hash = @hash, Salt = @salt WHERE Id = @id", connection);
                cmd.Parameters.Add("@hash", SqlDbType.VarBinary, -1).Value = passwordHash;
                cmd.Parameters.Add("@salt", SqlDbType.VarBinary, -1).Value = passwordSalt;
                cmd.Parameters.Add("@id", SqlDbType.Int).Value = userId;
                var rows = cmd.ExecuteNonQuery();
                connections.SQLCloseConnection(connection);
                return rows == 1;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        public string getUserNameFromId(int id)
        {
            var userNameResponse = "";
            DataTable dt = new DataTable();
            connections.SqlOpenConnection(conn);
            String getUserName = @"SELECT TOP (1) username FROM DndDb.dbo.Users WHERE Id = @id";

            SqlCommand cmd = new SqlCommand(getUserName, conn);

            cmd.Parameters.Add("@id", SqlDbType.Int).Value = id;
            SqlDataAdapter da = new SqlDataAdapter(cmd);
            da.Fill(dt);

            connections.SQLCloseConnection (conn);
            foreach(DataRow dr in dt.Rows)
            {
                userNameResponse = (string)dr[0];
            }

            return userNameResponse;
        }
    

        /// <summary>
        /// Permanently deletes a user and everything that belongs to them, all-or-nothing:
        /// campaigns they run (with their sessions, encounters, journals and items), their characters,
        /// and journal entries they wrote. Items they created in someone else's campaign stay in that
        /// campaign and pass to its DM, so other players keep them. Returns false if nothing was deleted.
        /// </summary>
        public bool DeleteUser(int userId)
        {
            const string sql = @"SET XACT_ABORT ON; SET NOCOUNT ON;
BEGIN TRANSACTION;
DECLARE @camps TABLE (Id int PRIMARY KEY);
INSERT INTO @camps SELECT Id FROM DndDb.dbo.CampaignName WHERE UserId = @u;
DECLARE @chars TABLE (Id int PRIMARY KEY);
INSERT INTO @chars SELECT Id FROM DndDb.dbo.PlayerCharacterName WHERE UserId = @u;

-- Campaigns the user runs, as DeleteCampaign does. Other players' characters are unlinked, not deleted.
DELETE FROM DndDb.dbo.CampaignSourceData WHERE CampaignId IN (SELECT Id FROM @camps);
DELETE FROM DndDb.dbo.CampaignData WHERE CampaignId IN (SELECT Id FROM @camps);
UPDATE DndDb.dbo.PlayerCharacterName SET CampaignId = NULL WHERE CampaignId IN (SELECT Id FROM @camps);
DELETE FROM DndDb.dbo.CampaignRoomCode WHERE CampaignId IN (SELECT Id FROM @camps);
DELETE FROM DndDb.dbo.CampaignJournalEntry WHERE CampaignId IN (SELECT Id FROM @camps);
DELETE N FROM DndDb.dbo.SessionNotice AS N JOIN DndDb.dbo.CampaignSession AS S ON N.SessionId = S.Id WHERE S.CampaignId IN (SELECT Id FROM @camps);
DELETE R FROM DndDb.dbo.RollResult AS R JOIN DndDb.dbo.RollRequest AS Q ON R.RequestId = Q.Id JOIN DndDb.dbo.CampaignSession AS S ON Q.SessionId = S.Id WHERE S.CampaignId IN (SELECT Id FROM @camps);
DELETE Q FROM DndDb.dbo.RollRequest AS Q JOIN DndDb.dbo.CampaignSession AS S ON Q.SessionId = S.Id WHERE S.CampaignId IN (SELECT Id FROM @camps);
DELETE X FROM DndDb.dbo.CombatCondition AS X JOIN DndDb.dbo.Combatant AS C ON X.CombatantId = C.Id JOIN DndDb.dbo.Encounter AS E ON C.EncounterId = E.Id JOIN DndDb.dbo.CampaignSession AS S ON E.SessionId = S.Id WHERE S.CampaignId IN (SELECT Id FROM @camps);
DELETE E FROM DndDb.dbo.SessionEvent AS E JOIN DndDb.dbo.CampaignSession AS S ON E.SessionId = S.Id WHERE S.CampaignId IN (SELECT Id FROM @camps);
DELETE A FROM DndDb.dbo.SessionAttendee AS A JOIN DndDb.dbo.CampaignSession AS S ON A.SessionId = S.Id WHERE S.CampaignId IN (SELECT Id FROM @camps);
DELETE C FROM DndDb.dbo.Combatant AS C JOIN DndDb.dbo.Encounter AS E ON C.EncounterId = E.Id JOIN DndDb.dbo.CampaignSession AS S ON E.SessionId = S.Id WHERE S.CampaignId IN (SELECT Id FROM @camps);
DELETE E FROM DndDb.dbo.Encounter AS E JOIN DndDb.dbo.CampaignSession AS S ON E.SessionId = S.Id WHERE S.CampaignId IN (SELECT Id FROM @camps);
DELETE FROM DndDb.dbo.CampaignSession WHERE CampaignId IN (SELECT Id FROM @camps);
DELETE X FROM DndDb.dbo.InventoryItemSection AS X JOIN DndDb.dbo.Inventory AS I ON X.ItemId = I.Id WHERE I.CampaignId IN (SELECT Id FROM @camps);
DELETE FROM DndDb.dbo.Inventory WHERE CampaignId IN (SELECT Id FROM @camps);
DELETE M FROM DndDb.dbo.PreparedMonster AS M JOIN DndDb.dbo.PreparedEncounter AS P ON M.PreparedEncounterId = P.Id WHERE P.CampaignId IN (SELECT Id FROM @camps);
DELETE FROM DndDb.dbo.PreparedEncounter WHERE CampaignId IN (SELECT Id FROM @camps);
DELETE X FROM DndDb.dbo.NpcSection AS X JOIN DndDb.dbo.Npc AS N ON X.NpcId = N.Id WHERE N.CampaignId IN (SELECT Id FROM @camps);
DELETE FROM DndDb.dbo.Npc WHERE CampaignId IN (SELECT Id FROM @camps);
DELETE FROM DndDb.dbo.PartyFund WHERE CampaignId IN (SELECT Id FROM @camps);
DELETE FROM DndDb.dbo.CampaignName WHERE Id IN (SELECT Id FROM @camps);

-- The user's characters (including those in other people's campaigns), as DeleteCharacter does.
UPDATE DndDb.dbo.Inventory SET PlayerId = NULL WHERE PlayerId IN (SELECT Id FROM @chars);
DELETE FROM DndDb.dbo.CharacterBuild WHERE CharacterId IN (SELECT Id FROM @chars);
DELETE FROM DndDb.dbo.CharacterSheet WHERE CharacterId IN (SELECT Id FROM @chars);
DELETE FROM DndDb.dbo.SessionNotice WHERE CharacterId IN (SELECT Id FROM @chars);
DELETE FROM DndDb.dbo.RollResult WHERE CharacterId IN (SELECT Id FROM @chars);
UPDATE DndDb.dbo.RollRequest SET CharacterId = NULL, Closed = 1 WHERE CharacterId IN (SELECT Id FROM @chars);
DELETE X FROM DndDb.dbo.CombatCondition AS X JOIN DndDb.dbo.Combatant AS C ON X.CombatantId = C.Id WHERE C.CharacterId IN (SELECT Id FROM @chars);
DELETE FROM DndDb.dbo.SessionAttendee WHERE CharacterId IN (SELECT Id FROM @chars);
DELETE FROM DndDb.dbo.Combatant WHERE CharacterId IN (SELECT Id FROM @chars);
DELETE FROM DndDb.dbo.PlayerCharacterName WHERE Id IN (SELECT Id FROM @chars);

-- Journal entries the user wrote in other people's campaigns.
DELETE FROM DndDb.dbo.CampaignJournalEntry WHERE AuthorUserId = @u;

-- Items the user created in someone else's campaign stay there, owned by that campaign's DM.
UPDATE I SET UserId = C.UserId FROM DndDb.dbo.Inventory AS I JOIN DndDb.dbo.CampaignName AS C ON I.CampaignId = C.Id WHERE I.UserId = @u;
DELETE X FROM DndDb.dbo.InventoryItemSection AS X JOIN DndDb.dbo.Inventory AS I ON X.ItemId = I.Id WHERE I.UserId = @u;
DELETE FROM DndDb.dbo.Inventory WHERE UserId = @u;
-- Their monster library.
-- Encounters and NPCs kept in GM tools, not in any campaign (#222).
DELETE M FROM DndDb.dbo.PreparedMonster AS M JOIN DndDb.dbo.PreparedEncounter AS P ON M.PreparedEncounterId = P.Id WHERE P.CampaignId IS NULL AND P.UserId = @u;
DELETE FROM DndDb.dbo.PreparedEncounter WHERE CampaignId IS NULL AND UserId = @u;
DELETE X FROM DndDb.dbo.NpcSection AS X JOIN DndDb.dbo.Npc AS N ON X.NpcId = N.Id WHERE N.CampaignId IS NULL AND N.UserId = @u;
DELETE FROM DndDb.dbo.Npc WHERE CampaignId IS NULL AND UserId = @u;

DELETE A FROM DndDb.dbo.MonsterAttack AS A JOIN DndDb.dbo.Monster AS M ON A.MonsterId = M.Id WHERE M.UserId = @u;
UPDATE DndDb.dbo.PreparedMonster SET MonsterId = NULL WHERE MonsterId IN (SELECT Id FROM DndDb.dbo.Monster WHERE UserId = @u);
UPDATE DndDb.dbo.Npc SET StatMonsterId = NULL WHERE StatMonsterId IN (SELECT Id FROM DndDb.dbo.Monster WHERE UserId = @u);
DELETE FROM DndDb.dbo.Monster WHERE UserId = @u;

-- The account itself.
DELETE FROM DndDb.dbo.UserEmail WHERE userId = @u;
DELETE FROM DndDb.dbo.UserDetails WHERE userId = @u;
DELETE FROM DndDb.dbo.Users WHERE Id = @u;
SELECT @@ROWCOUNT;
COMMIT;";

            var conn = new SqlConnection();
            try
            {
                connections.SqlOpenConnection(conn);
                using var cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = userId;
                var deleted = Convert.ToInt32(cmd.ExecuteScalar());
                return deleted > 0;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
            finally
            {
                connections.SQLCloseConnection(conn);
            }
        }
    }
}
