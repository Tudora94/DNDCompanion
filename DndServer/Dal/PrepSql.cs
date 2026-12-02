using DndServer.Prep.Models;
using DndServer.Session.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    /// <summary>Prepared encounters. Callers check the user is the campaign's DM first.</summary>
    public class PrepSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        SqlConnection Open()
        {
            var conn = new SqlConnection();
            connections.SqlOpenConnection(conn);
            return conn;
        }

        public List<PreparedEncounter>? GetEncounters(int campaignId)
        {
            try
            {
                using var conn = Open();
                return Load(conn, null, campaignId, null);
            }
            catch
            {
                return null;
            }
        }

        /// <summary>One prepared encounter in the campaign, or null.</summary>
        public static PreparedEncounter? LoadOne(SqlConnection conn, SqlTransaction? tx, int campaignId, int id) =>
            Load(conn, tx, campaignId, id).FirstOrDefault();

        static List<PreparedEncounter> Load(SqlConnection conn, SqlTransaction? tx, int campaignId, int? onlyId)
        {
            var list = new Dictionary<int, PreparedEncounter>();
            using (var cmd = new SqlCommand(@"SELECT Id, Name, Notes, TimesRun FROM DndDb.dbo.PreparedEncounter
WHERE CampaignId = @c AND (@id IS NULL OR Id = @id) ORDER BY Name, Id", conn, tx))
            {
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                cmd.Parameters.Add("@id", SqlDbType.Int).Value = (object?)onlyId ?? DBNull.Value;
                using var r = cmd.ExecuteReader();
                while (r.Read()) list[r.GetInt32(0)] = new PreparedEncounter { Id = r.GetInt32(0), CampaignId = campaignId, Name = r.GetString(1), Notes = r.GetString(2), TimesRun = r.GetInt32(3) };
            }
            if (list.Count == 0) return new List<PreparedEncounter>();
            var ids = string.Join(",", list.Keys);
            using (var cmd = new SqlCommand($"SELECT PreparedEncounterId, Name, Hp, ArmorClass, InitiativeBonus, Count FROM DndDb.dbo.PreparedMonster WHERE PreparedEncounterId IN ({ids}) ORDER BY SortOrder, Id", conn, tx))
            {
                using var r = cmd.ExecuteReader();
                while (r.Read()) list[r.GetInt32(0)].Monsters.Add(new NewMonster { Name = r.GetString(1), Hp = r.GetInt32(2), ArmorClass = r.GetInt32(3), InitiativeBonus = r.GetInt32(4), Count = r.GetInt32(5) });
            }
            using (var cmd = new SqlCommand($"SELECT PreparedEncounterId, Id, ItemName, ItemType FROM DndDb.dbo.Inventory WHERE PreparedEncounterId IN ({ids}) AND PlayerId IS NULL ORDER BY ItemName", conn, tx))
            {
                using var r = cmd.ExecuteReader();
                while (r.Read()) list[r.GetInt32(0)].Loot.Add(new PreparedLoot { ItemId = r.GetInt32(1), Name = r.GetString(2), ItemType = r.GetByte(3) });
            }
            return list.Values.ToList();
        }

        /// <summary>
        /// Creates or replaces a prepared encounter. Loot must be items the DM created in this campaign that nobody holds;
        /// items dropped from the list go back to plain loot. Returns the id, or an error message.
        /// </summary>
        public (int id, string? error) Save(SavePreparedEncounterRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                var now = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
                int id = req.Id;
                if (id == 0)
                {
                    using var cmd = new SqlCommand("INSERT INTO DndDb.dbo.PreparedEncounter (CampaignId, Name, Notes, UpdateTime) OUTPUT INSERTED.Id VALUES (@c, @n, @notes, @t)", conn, tx);
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CampaignId;
                    cmd.Parameters.Add("@n", SqlDbType.NVarChar).Value = req.Name.Trim();
                    cmd.Parameters.Add("@notes", SqlDbType.NVarChar).Value = req.Notes ?? "";
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = now;
                    id = Convert.ToInt32(cmd.ExecuteScalar());
                }
                else
                {
                    using var cmd = new SqlCommand("UPDATE DndDb.dbo.PreparedEncounter SET Name = @n, Notes = @notes, UpdateTime = @t WHERE Id = @id AND CampaignId = @c", conn, tx);
                    cmd.Parameters.Add("@id", SqlDbType.Int).Value = id;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CampaignId;
                    cmd.Parameters.Add("@n", SqlDbType.NVarChar).Value = req.Name.Trim();
                    cmd.Parameters.Add("@notes", SqlDbType.NVarChar).Value = req.Notes ?? "";
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = now;
                    if (cmd.ExecuteNonQuery() == 0) return (0, "That encounter isn't in this campaign");
                    using var del = new SqlCommand("DELETE FROM DndDb.dbo.PreparedMonster WHERE PreparedEncounterId = @id", conn, tx);
                    del.Parameters.Add("@id", SqlDbType.Int).Value = id;
                    del.ExecuteNonQuery();
                }
                for (int i = 0; i < req.Monsters.Count; i++)
                {
                    var m = req.Monsters[i];
                    using var cmd = new SqlCommand(@"INSERT INTO DndDb.dbo.PreparedMonster (PreparedEncounterId, Name, Hp, ArmorClass, InitiativeBonus, Count, SortOrder)
VALUES (@e, @n, @hp, @ac, @b, @count, @i)", conn, tx);
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = id;
                    cmd.Parameters.Add("@n", SqlDbType.NVarChar).Value = m.Name.Trim();
                    cmd.Parameters.Add("@hp", SqlDbType.Int).Value = m.Hp;
                    cmd.Parameters.Add("@ac", SqlDbType.Int).Value = m.ArmorClass;
                    cmd.Parameters.Add("@b", SqlDbType.Int).Value = m.InitiativeBonus;
                    cmd.Parameters.Add("@count", SqlDbType.Int).Value = m.Count;
                    cmd.Parameters.Add("@i", SqlDbType.Int).Value = i;
                    cmd.ExecuteNonQuery();
                }
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.Inventory SET PreparedEncounterId = NULL WHERE PreparedEncounterId = @e", conn, tx))
                {
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = id;
                    cmd.ExecuteNonQuery();
                }
                foreach (var itemId in req.LootItemIds.Distinct())
                {
                    using var cmd = new SqlCommand(@"UPDATE DndDb.dbo.Inventory SET PreparedEncounterId = @e
WHERE Id = @i AND CampaignId = @c AND UserId = @u AND PlayerId IS NULL", conn, tx);
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = id;
                    cmd.Parameters.Add("@i", SqlDbType.Int).Value = itemId;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CampaignId;
                    cmd.Parameters.Add("@u", SqlDbType.Int).Value = req.UserId;
                    if (cmd.ExecuteNonQuery() == 0) return (0, "Loot must be unassigned items from this campaign");
                }
                tx.Commit();
                return (id, null);
            }
            catch
            {
                return (0, "Couldn't save the encounter");
            }
        }

        /// <summary>Deletes a prepared encounter; its loot goes back to plain loot and past fights forget the link.</summary>
        public bool Delete(int campaignId, int id)
        {
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand(@"SET XACT_ABORT ON; BEGIN TRANSACTION;
IF EXISTS (SELECT 1 FROM DndDb.dbo.PreparedEncounter WHERE Id = @id AND CampaignId = @c)
BEGIN
    UPDATE DndDb.dbo.Inventory SET PreparedEncounterId = NULL WHERE PreparedEncounterId = @id;
    UPDATE DndDb.dbo.Encounter SET PreparedEncounterId = NULL WHERE PreparedEncounterId = @id;
    DELETE FROM DndDb.dbo.PreparedMonster WHERE PreparedEncounterId = @id;
    DELETE FROM DndDb.dbo.PreparedEncounter WHERE Id = @id;
    SELECT 1;
END
COMMIT;", conn);
                cmd.Parameters.Add("@id", SqlDbType.Int).Value = id;
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                return cmd.ExecuteScalar() != null;
            }
            catch
            {
                return false;
            }
        }

        public int? CampaignOf(int preparedEncounterId)
        {
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand("SELECT CampaignId FROM DndDb.dbo.PreparedEncounter WHERE Id = @id", conn);
                cmd.Parameters.Add("@id", SqlDbType.Int).Value = preparedEncounterId;
                var v = cmd.ExecuteScalar();
                return v == null ? null : Convert.ToInt32(v);
            }
            catch
            {
                return null;
            }
        }
    }
}
