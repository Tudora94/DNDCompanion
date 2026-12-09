using DndServer.Gm.Models;
using DndServer.Prep.Models;
using DndServer.Session.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    /// <summary>
    /// Prepared encounters, in a campaign or kept in the GM's tools (CampaignId NULL, #222). Callers check the user is the
    /// encounter's owner, or the campaign's GM, first.
    /// </summary>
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
                return Load(conn, null, campaignId, null, null);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>The encounters the GM keeps in GM tools, not in any campaign.</summary>
        public List<PreparedEncounter>? GetLibraryEncounters(int userId)
        {
            try
            {
                using var conn = Open();
                return Load(conn, null, null, userId, null);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>One prepared encounter in the campaign, or null.</summary>
        public static PreparedEncounter? LoadOne(SqlConnection conn, SqlTransaction? tx, int campaignId, int id) =>
            Load(conn, tx, campaignId, null, id).FirstOrDefault();

        /// <summary>A campaign's encounters, or (with campaignId null) the ones the user keeps in GM tools.</summary>
        static List<PreparedEncounter> Load(SqlConnection conn, SqlTransaction? tx, int? campaignId, int? libraryOf, int? onlyId)
        {
            var list = new Dictionary<int, PreparedEncounter>();
            using (var cmd = new SqlCommand(@"SELECT Id, Name, Notes, TimesRun, LootGold FROM DndDb.dbo.PreparedEncounter
WHERE (CampaignId = @c OR (@c IS NULL AND CampaignId IS NULL AND UserId = @u)) AND (@id IS NULL OR Id = @id) ORDER BY Name, Id", conn, tx))
            {
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = (object?)campaignId ?? DBNull.Value;
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = (object?)libraryOf ?? DBNull.Value;
                cmd.Parameters.Add("@id", SqlDbType.Int).Value = (object?)onlyId ?? DBNull.Value;
                using var r = cmd.ExecuteReader();
                while (r.Read()) list[r.GetInt32(0)] = new PreparedEncounter { Id = r.GetInt32(0), CampaignId = campaignId, Name = r.GetString(1), Notes = r.GetString(2), TimesRun = r.GetInt32(3), LootGold = r.GetInt32(4) };
            }
            if (list.Count == 0) return new List<PreparedEncounter>();
            var ids = string.Join(",", list.Keys);
            // Library monsters and NPCs show their current stats (an NPC's HP is what they'd come in on).
            // An NPC's cover name applies while the party doesn't know their real name.
            using (var cmd = new SqlCommand($@"SELECT PM.PreparedEncounterId, COALESCE(N.Name, M.Name, PM.Name), COALESCE(N.CurrentHp, M.Hp, PM.Hp),
    COALESCE(N.ArmorClass, M.ArmorClass, PM.ArmorClass), COALESCE(N.InitiativeBonus, M.InitiativeBonus, PM.InitiativeBonus), PM.Count,
    CASE WHEN N.Id IS NOT NULL THEN CASE WHEN N.NameRevealed = 0 THEN N.ShownName END WHEN M.Id IS NOT NULL THEN M.ShownName ELSE PM.ShownName END,
    M.Id, N.Id
FROM DndDb.dbo.PreparedMonster AS PM
LEFT JOIN DndDb.dbo.Monster AS M ON PM.MonsterId = M.Id
LEFT JOIN DndDb.dbo.Npc AS N ON PM.NpcId = N.Id
WHERE PM.PreparedEncounterId IN ({ids}) ORDER BY PM.SortOrder, PM.Id", conn, tx))
            {
                using var r = cmd.ExecuteReader();
                while (r.Read()) list[r.GetInt32(0)].Monsters.Add(new NewMonster
                {
                    Name = r.GetString(1), Hp = r.GetInt32(2), ArmorClass = r.GetInt32(3), InitiativeBonus = r.GetInt32(4), Count = r.GetInt32(5),
                    ShownName = r.IsDBNull(6) || r.GetString(6).Trim() == "" ? null : r.GetString(6),
                    MonsterId = r.IsDBNull(7) ? null : r.GetInt32(7), NpcId = r.IsDBNull(8) ? null : r.GetInt32(8)
                });
            }
            using (var cmd = new SqlCommand($"SELECT PreparedEncounterId, Id, ItemName, ItemType FROM DndDb.dbo.Inventory WHERE PreparedEncounterId IN ({ids}) AND PlayerId IS NULL ORDER BY ItemName", conn, tx))
            {
                using var r = cmd.ExecuteReader();
                while (r.Read()) list[r.GetInt32(0)].Loot.Add(new PreparedLoot { ItemId = r.GetInt32(1), Name = r.GetString(2), ItemType = r.GetByte(3) });
            }
            if (campaignId == null)
            {
                // Which campaigns have a copy of each encounter kept in GM tools (#238).
                using var cmd = new SqlCommand($@"SELECT DISTINCT P.LibraryEncounterId, C.Id, C.CampaignName FROM DndDb.dbo.PreparedEncounter AS P
JOIN DndDb.dbo.CampaignName AS C ON P.CampaignId = C.Id WHERE P.LibraryEncounterId IN ({ids}) ORDER BY C.CampaignName, C.Id", conn, tx);
                using var r = cmd.ExecuteReader();
                while (r.Read()) list[r.GetInt32(0)].InCampaigns.Add(new CampaignCopy { CampaignId = r.GetInt32(1), CampaignName = r.GetString(2) });
            }
            return list.Values.ToList();
        }

        /// <summary>
        /// Creates or replaces a prepared encounter. Loot must be items the GM created in this campaign that nobody holds;
        /// items dropped from the list go back to plain loot. With no campaign it's kept in GM tools (no NPCs or items:
        /// Validate refuses them). Returns the id, or an error message.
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
                    using var cmd = new SqlCommand("INSERT INTO DndDb.dbo.PreparedEncounter (CampaignId, UserId, Name, Notes, LootGold, UpdateTime) OUTPUT INSERTED.Id VALUES (@c, @u, @n, @notes, @gold, @t)", conn, tx);
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = (object?)req.CampaignId ?? DBNull.Value;
                    cmd.Parameters.Add("@u", SqlDbType.Int).Value = req.UserId;
                    cmd.Parameters.Add("@gold", SqlDbType.Int).Value = req.LootGold;
                    cmd.Parameters.Add("@n", SqlDbType.NVarChar).Value = req.Name.Trim();
                    cmd.Parameters.Add("@notes", SqlDbType.NVarChar).Value = req.Notes ?? "";
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = now;
                    id = Convert.ToInt32(cmd.ExecuteScalar());
                }
                else
                {
                    using var cmd = new SqlCommand(@"UPDATE DndDb.dbo.PreparedEncounter SET Name = @n, Notes = @notes, LootGold = @gold, UpdateTime = @t
WHERE Id = @id AND (CampaignId = @c OR (@c IS NULL AND CampaignId IS NULL AND UserId = @u))", conn, tx);
                    cmd.Parameters.Add("@id", SqlDbType.Int).Value = id;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = (object?)req.CampaignId ?? DBNull.Value;
                    cmd.Parameters.Add("@u", SqlDbType.Int).Value = req.UserId;
                    cmd.Parameters.Add("@gold", SqlDbType.Int).Value = req.LootGold;
                    cmd.Parameters.Add("@n", SqlDbType.NVarChar).Value = req.Name.Trim();
                    cmd.Parameters.Add("@notes", SqlDbType.NVarChar).Value = req.Notes ?? "";
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = now;
                    if (cmd.ExecuteNonQuery() == 0) return (0, req.CampaignId == null ? "That encounter isn't in your GM tools" : "That encounter isn't in this campaign");
                    using var del = new SqlCommand("DELETE FROM DndDb.dbo.PreparedMonster WHERE PreparedEncounterId = @id", conn, tx);
                    del.Parameters.Add("@id", SqlDbType.Int).Value = id;
                    del.ExecuteNonQuery();
                }
                if (req.Monsters.Where(m => m.NpcId != null).GroupBy(m => m.NpcId).Any(g => g.Count() > 1)) return (0, "Each NPC can only be in an encounter once");
                for (int i = 0; i < req.Monsters.Count; i++)
                {
                    var m = req.Monsters[i];
                    var name = m.Name?.Trim() ?? "";
                    if (m.NpcId != null)
                    {
                        // NPCs must be in this campaign; their stats are read from the NPC.
                        using var check = new SqlCommand("SELECT Name FROM DndDb.dbo.Npc WHERE Id = @n AND CampaignId = @c", conn, tx);
                        check.Parameters.Add("@n", SqlDbType.Int).Value = m.NpcId;
                        check.Parameters.Add("@c", SqlDbType.Int).Value = (object?)req.CampaignId ?? DBNull.Value;
                        var npcName = check.ExecuteScalar() as string;
                        if (npcName == null) return (0, "That NPC isn't in this campaign");
                        name = npcName;
                    }
                    if (m.MonsterId != null)
                    {
                        using var check = new SqlCommand("SELECT Name FROM DndDb.dbo.Monster WHERE Id = @m AND UserId = @u", conn, tx);
                        check.Parameters.Add("@m", SqlDbType.Int).Value = m.MonsterId;
                        check.Parameters.Add("@u", SqlDbType.Int).Value = req.UserId;
                        var monsterName = check.ExecuteScalar() as string;
                        if (monsterName == null) return (0, "That monster isn't in your library");
                        name = monsterName;
                    }
                    using var cmd = new SqlCommand(@"INSERT INTO DndDb.dbo.PreparedMonster (PreparedEncounterId, Name, Hp, ArmorClass, InitiativeBonus, Count, SortOrder, ShownName, MonsterId, NpcId)
VALUES (@e, @n, @hp, @ac, @b, @count, @i, @shown, @monster, @npc)", conn, tx);
                    cmd.Parameters.Add("@shown", SqlDbType.NVarChar).Value = m.NpcId == null && m.MonsterId == null && !string.IsNullOrWhiteSpace(m.ShownName) ? m.ShownName.Trim() : DBNull.Value;
                    cmd.Parameters.Add("@monster", SqlDbType.Int).Value = (object?)m.MonsterId ?? DBNull.Value;
                    cmd.Parameters.Add("@npc", SqlDbType.Int).Value = (object?)m.NpcId ?? DBNull.Value;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = id;
                    cmd.Parameters.Add("@n", SqlDbType.NVarChar).Value = name;
                    cmd.Parameters.Add("@hp", SqlDbType.Int).Value = m.NpcId != null ? 1 : m.Hp;
                    cmd.Parameters.Add("@ac", SqlDbType.Int).Value = m.ArmorClass;
                    cmd.Parameters.Add("@b", SqlDbType.Int).Value = m.InitiativeBonus;
                    cmd.Parameters.Add("@count", SqlDbType.Int).Value = m.NpcId != null ? 1 : m.Count;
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
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = (object?)req.CampaignId ?? DBNull.Value;
                    cmd.Parameters.Add("@u", SqlDbType.Int).Value = req.UserId;
                    if (cmd.ExecuteNonQuery() == 0) return (0, "Loot must be unassigned items from this campaign");
                }
                tx.Commit();
                return (id, null);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return (0, "Couldn't save the encounter");
            }
        }

        /// <summary>
        /// Deletes a prepared encounter; its loot goes back to plain loot, past fights forget the link, and campaigns keep
        /// their copies of one kept in GM tools.
        /// </summary>
        public bool Delete(int id)
        {
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand(@"SET XACT_ABORT ON; BEGIN TRANSACTION;
IF EXISTS (SELECT 1 FROM DndDb.dbo.PreparedEncounter WHERE Id = @id)
BEGIN
    UPDATE DndDb.dbo.Inventory SET PreparedEncounterId = NULL WHERE PreparedEncounterId = @id;
    UPDATE DndDb.dbo.Encounter SET PreparedEncounterId = NULL WHERE PreparedEncounterId = @id;
    UPDATE DndDb.dbo.PreparedEncounter SET LibraryEncounterId = NULL WHERE LibraryEncounterId = @id;
    DELETE FROM DndDb.dbo.PreparedMonster WHERE PreparedEncounterId = @id;
    DELETE FROM DndDb.dbo.PreparedEncounter WHERE Id = @id;
    SELECT 1;
END
COMMIT;", conn);
                cmd.Parameters.Add("@id", SqlDbType.Int).Value = id;
                return cmd.ExecuteScalar() != null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        /// <summary>
        /// Who owns the encounter: its UserId, or its campaign's GM for a row an older server made without one. Null if
        /// there's no such encounter, so access checks fail closed.
        /// </summary>
        public int? OwnerOf(int preparedEncounterId)
        {
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand(@"SELECT COALESCE(P.UserId, C.UserId) FROM DndDb.dbo.PreparedEncounter AS P
LEFT JOIN DndDb.dbo.CampaignName AS C ON P.CampaignId = C.Id WHERE P.Id = @id", conn);
                cmd.Parameters.Add("@id", SqlDbType.Int).Value = preparedEncounterId;
                var v = cmd.ExecuteScalar();
                return v == null || v == DBNull.Value ? null : Convert.ToInt32(v);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>
        /// Copies an encounter kept in GM tools into a campaign: its monsters, notes and gold. The original stays in GM
        /// tools, and the copy remembers it (#238). Returns the new id, or an error message.
        /// </summary>
        public (int id, string? error) CopyToCampaign(int userId, int id, int campaignId)
        {
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand(@"SET XACT_ABORT ON; BEGIN TRANSACTION;
DECLARE @new int;
IF EXISTS (SELECT 1 FROM DndDb.dbo.PreparedEncounter WHERE Id = @id AND CampaignId IS NULL AND UserId = @u)
BEGIN
    INSERT INTO DndDb.dbo.PreparedEncounter (CampaignId, UserId, Name, Notes, LootGold, UpdateTime, LibraryEncounterId)
    SELECT @c, @u, Name, Notes, LootGold, @t, @id FROM DndDb.dbo.PreparedEncounter WHERE Id = @id;
    SET @new = SCOPE_IDENTITY();
    INSERT INTO DndDb.dbo.PreparedMonster (PreparedEncounterId, Name, Hp, ArmorClass, InitiativeBonus, Count, SortOrder, ShownName, MonsterId, NpcId)
    SELECT @new, Name, Hp, ArmorClass, InitiativeBonus, Count, SortOrder, ShownName, MonsterId, NULL FROM DndDb.dbo.PreparedMonster WHERE PreparedEncounterId = @id;
END
COMMIT;
SELECT @new;", conn);
                cmd.Parameters.Add("@id", SqlDbType.Int).Value = id;
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = userId;
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
                var v = cmd.ExecuteScalar();
                return v == null || v == DBNull.Value ? (0, "Only encounters kept in GM tools can be added to a campaign") : (Convert.ToInt32(v), null);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return (0, "Couldn't add the encounter to the campaign");
            }
        }
    }
}
