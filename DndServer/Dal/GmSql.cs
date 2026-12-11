using DndServer.Gm.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    /// <summary>
    /// The GM's NPCs (per campaign, or kept in GM tools with no campaign) and monster library (per GM). Callers check
    /// access first: the NPC's owner, or the campaign's GM for a new one; monster queries are limited to the caller's
    /// own monsters here.
    /// </summary>
    public class GmSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        SqlConnection Open()
        {
            var conn = new SqlConnection();
            connections.SqlOpenConnection(conn);
            return conn;
        }

        static string? Clean(string? s) => string.IsNullOrWhiteSpace(s) ? null : s.Trim();

        static SqlCommand Cmd(SqlConnection conn, SqlTransaction? tx, string sql, params (string name, SqlDbType type, object? value)[] ps)
        {
            var cmd = new SqlCommand(sql, conn, tx);
            foreach (var (name, type, value) in ps) cmd.Parameters.Add(name, type).Value = value ?? DBNull.Value;
            return cmd;
        }

        // ---------- NPCs ----------

        const string NpcColumns = @"N.Id, N.CampaignId, C.CampaignName, N.Name, N.ShownName, N.NameRevealed, N.Role, N.Location, N.Faction,
N.Status, N.Attitude, N.StatMonsterId, M.Name, N.MaxHp, N.CurrentHp, N.ArmorClass, N.InitiativeBonus, N.Description, N.Notes, N.Introduced";

        static Npc ReadNpc(SqlDataReader r) => new Npc
        {
            Id = r.GetInt32(0), CampaignId = r.IsDBNull(1) ? null : r.GetInt32(1), CampaignName = r.IsDBNull(2) ? "" : r.GetString(2), Name = r.GetString(3),
            ShownName = r.IsDBNull(4) ? null : r.GetString(4), NameRevealed = r.GetBoolean(5), Role = r.GetString(6), Location = r.GetString(7),
            Faction = r.GetString(8), Status = r.GetByte(9), Attitude = r.GetByte(10), StatMonsterId = r.IsDBNull(11) ? null : r.GetInt32(11),
            StatMonsterName = r.IsDBNull(12) ? null : r.GetString(12), MaxHp = r.GetInt32(13), CurrentHp = r.GetInt32(14), ArmorClass = r.GetInt32(15),
            InitiativeBonus = r.GetInt32(16), Description = r.GetString(17), Notes = r.GetString(18), Introduced = r.GetBoolean(19)
        };

        /// <summary>Every NPC the GM has: those kept in GM tools first, then by campaign. Null on error.</summary>
        public List<Npc>? GetNpcs(int userId)
        {
            try
            {
                using var conn = Open();
                var npcs = new Dictionary<int, Npc>();
                using (var cmd = Cmd(conn, null, $@"SELECT {NpcColumns} FROM DndDb.dbo.Npc AS N
LEFT JOIN DndDb.dbo.CampaignName AS C ON N.CampaignId = C.Id
LEFT JOIN DndDb.dbo.Monster AS M ON N.StatMonsterId = M.Id AND M.UserId = @u
WHERE COALESCE(N.UserId, C.UserId) = @u ORDER BY CASE WHEN N.CampaignId IS NULL THEN 0 ELSE 1 END, C.CampaignName, C.Id, N.Name, N.Id", ("@u", SqlDbType.Int, userId)))
                using (var r = cmd.ExecuteReader())
                    while (r.Read()) { var n = ReadNpc(r); npcs[n.Id] = n; }
                if (npcs.Count == 0) return new List<Npc>();
                var ids = string.Join(",", npcs.Keys);
                using (var cmd = Cmd(conn, null, $"SELECT NpcId, Id, Title, Body, IsRevealed FROM DndDb.dbo.NpcSection WHERE NpcId IN ({ids}) ORDER BY SortOrder, Id"))
                using (var r = cmd.ExecuteReader())
                    while (r.Read()) npcs[r.GetInt32(0)].Sections.Add(new NpcSection { Id = r.GetInt32(1), Title = r.GetString(2), Body = r.GetString(3), IsRevealed = r.GetBoolean(4) });
                using (var cmd = Cmd(conn, null, $@"SELECT DISTINCT PM.NpcId, P.Name FROM DndDb.dbo.PreparedMonster AS PM
JOIN DndDb.dbo.PreparedEncounter AS P ON PM.PreparedEncounterId = P.Id WHERE PM.NpcId IN ({ids}) ORDER BY P.Name"))
                using (var r = cmd.ExecuteReader())
                    while (r.Read()) npcs[r.GetInt32(0)].UsedIn.Add(r.GetString(1));
                // Which campaigns have a copy of each NPC kept in GM tools (#238).
                using (var cmd = Cmd(conn, null, $@"SELECT DISTINCT N.LibraryNpcId, C.Id, C.CampaignName FROM DndDb.dbo.Npc AS N
JOIN DndDb.dbo.CampaignName AS C ON N.CampaignId = C.Id WHERE N.LibraryNpcId IN ({ids}) ORDER BY C.CampaignName, C.Id"))
                using (var r = cmd.ExecuteReader())
                    while (r.Read()) npcs[r.GetInt32(0)].InCampaigns.Add(new CampaignCopy { CampaignId = r.GetInt32(1), CampaignName = r.GetString(2) });
                return npcs.Values.ToList();
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>
        /// Who owns the NPC: its UserId, or its campaign's GM for a row an older server made without one. Null if there's
        /// no such NPC, so access checks fail closed.
        /// </summary>
        public int? OwnerOfNpc(int npcId) => ScalarInt(@"SELECT COALESCE(N.UserId, C.UserId) FROM DndDb.dbo.Npc AS N
LEFT JOIN DndDb.dbo.CampaignName AS C ON N.CampaignId = C.Id WHERE N.Id = @id", npcId);

        public int? OwnerOfNpcSection(int sectionId) => ScalarInt(@"SELECT COALESCE(N.UserId, C.UserId) FROM DndDb.dbo.NpcSection AS S
JOIN DndDb.dbo.Npc AS N ON S.NpcId = N.Id LEFT JOIN DndDb.dbo.CampaignName AS C ON N.CampaignId = C.Id WHERE S.Id = @id", sectionId);

        /// <summary>
        /// Moves an NPC kept in GM tools into a campaign. False if they're already in one. Copies made from them stop
        /// pointing at them, since they're no longer in GM tools (#238).
        /// </summary>
        public bool MoveToCampaign(int npcId, int campaignId) =>
            Execute(@"UPDATE DndDb.dbo.Npc SET LibraryNpcId = NULL
WHERE LibraryNpcId = @id AND EXISTS (SELECT 1 FROM DndDb.dbo.Npc WHERE Id = @id AND CampaignId IS NULL);
UPDATE DndDb.dbo.Npc SET CampaignId = @c, UpdateTime = @t WHERE Id = @id AND CampaignId IS NULL", npcId, ("@c", SqlDbType.Int, campaignId));

        int? ScalarInt(string sql, int id)
        {
            try
            {
                using var conn = Open();
                using var cmd = Cmd(conn, null, sql, ("@id", SqlDbType.Int, id));
                var v = cmd.ExecuteScalar();
                return v == null || v == DBNull.Value ? null : Convert.ToInt32(v);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>Creates or updates an NPC. Returns its id, or an error message.</summary>
        public (int id, string? error) SaveNpc(SaveNpcRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                var now = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
                var shown = Clean(req.ShownName);
                // Stats can only come from the GM's own monsters.
                int? statMonster = null;
                if (req.StatMonsterId != null)
                {
                    using var check = Cmd(conn, tx, "SELECT 1 FROM DndDb.dbo.Monster WHERE Id = @m AND UserId = @u", ("@m", SqlDbType.Int, req.StatMonsterId), ("@u", SqlDbType.Int, req.UserId));
                    if (check.ExecuteScalar() == null) return (0, "That monster isn't in your library");
                    statMonster = req.StatMonsterId;
                }
                var ps = new (string, SqlDbType, object?)[]
                {
                    ("@n", SqlDbType.NVarChar, req.Name.Trim()), ("@shown", SqlDbType.NVarChar, shown),
                    ("@role", SqlDbType.NVarChar, req.Role.Trim()), ("@loc", SqlDbType.NVarChar, req.Location.Trim()), ("@fac", SqlDbType.NVarChar, req.Faction.Trim()),
                    ("@status", SqlDbType.TinyInt, req.Status), ("@att", SqlDbType.TinyInt, req.Attitude), ("@stat", SqlDbType.Int, statMonster),
                    ("@max", SqlDbType.Int, req.MaxHp), ("@cur", SqlDbType.Int, req.CurrentHp), ("@ac", SqlDbType.Int, req.ArmorClass), ("@init", SqlDbType.Int, req.InitiativeBonus),
                    ("@desc", SqlDbType.NVarChar, req.Description ?? ""), ("@notes", SqlDbType.NVarChar, req.Notes ?? ""), ("@t", SqlDbType.BigInt, now),
                    ("@id", SqlDbType.Int, req.Id), ("@c", SqlDbType.Int, req.CampaignId), ("@u", SqlDbType.Int, req.UserId)
                };
                int id = req.Id;
                if (id == 0)
                {
                    using var cmd = Cmd(conn, tx, @"INSERT INTO DndDb.dbo.Npc (CampaignId, UserId, Name, ShownName, NameRevealed, Role, Location, Faction, Status, Attitude, StatMonsterId,
    MaxHp, CurrentHp, ArmorClass, InitiativeBonus, Description, Notes, UpdateTime)
OUTPUT INSERTED.Id
VALUES (@c, @u, @n, @shown, CASE WHEN @shown IS NULL THEN 1 ELSE 0 END, @role, @loc, @fac, @status, @att, @stat,
    @max, ISNULL(@cur, @max), @ac, @init, @desc, @notes, @t)", ps);
                    id = Convert.ToInt32(cmd.ExecuteScalar());
                }
                else
                {
                    // Giving someone a cover name for the first time hides their real name; otherwise the reveal state stays.
                    using var cmd = Cmd(conn, tx, @"UPDATE DndDb.dbo.Npc SET Name = @n,
    NameRevealed = CASE WHEN @shown IS NULL THEN 1 WHEN ISNULL(ShownName, N'') = N'' THEN 0 ELSE NameRevealed END,
    ShownName = @shown, Role = @role, Location = @loc, Faction = @fac, Status = @status, Attitude = @att, StatMonsterId = @stat,
    MaxHp = @max, CurrentHp = CASE WHEN @cur IS NULL THEN CASE WHEN CurrentHp > @max THEN @max ELSE CurrentHp END ELSE @cur END,
    ArmorClass = @ac, InitiativeBonus = @init, Description = @desc, Notes = @notes, UpdateTime = @t
WHERE Id = @id", ps);
                    if (cmd.ExecuteNonQuery() == 0) return (0, "That NPC wasn't found");
                }
                var keep = req.Sections.Where(s => s.Id != 0).Select(s => s.Id).ToList();
                using (var del = Cmd(conn, tx, "DELETE FROM DndDb.dbo.NpcSection WHERE NpcId = @id" + (keep.Count > 0 ? $" AND Id NOT IN ({string.Join(",", keep)})" : ""), ("@id", SqlDbType.Int, id)))
                    del.ExecuteNonQuery();
                for (int i = 0; i < req.Sections.Count; i++)
                {
                    var s = req.Sections[i];
                    var sp = new (string, SqlDbType, object?)[] { ("@npc", SqlDbType.Int, id), ("@sid", SqlDbType.Int, s.Id), ("@title", SqlDbType.NVarChar, s.Title.Trim()), ("@body", SqlDbType.NVarChar, s.Body ?? ""), ("@i", SqlDbType.Int, i) };
                    using var cmd = s.Id == 0
                        ? Cmd(conn, tx, "INSERT INTO DndDb.dbo.NpcSection (NpcId, Title, Body, SortOrder) VALUES (@npc, @title, @body, @i)", sp)
                        : Cmd(conn, tx, "UPDATE DndDb.dbo.NpcSection SET Title = @title, Body = @body, SortOrder = @i WHERE Id = @sid AND NpcId = @npc", sp);
                    if (cmd.ExecuteNonQuery() == 0) return (0, "A secret section wasn't found on this NPC");
                }
                tx.Commit();
                return (id, null);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return (0, "Couldn't save the NPC");
            }
        }

        /// <summary>Only an NPC in a campaign can be introduced: there's no party to meet one kept in GM tools.</summary>
        public bool Introduce(int npcId) => Execute("UPDATE DndDb.dbo.Npc SET Introduced = 1, UpdateTime = @t WHERE Id = @id AND CampaignId IS NOT NULL", npcId);
        public bool RevealName(int npcId) => Execute("UPDATE DndDb.dbo.Npc SET NameRevealed = 1, UpdateTime = @t WHERE Id = @id", npcId);
        public bool HealToFull(int npcId) => Execute("UPDATE DndDb.dbo.Npc SET CurrentHp = MaxHp, UpdateTime = @t WHERE Id = @id", npcId);

        public bool SetSectionRevealed(int sectionId, bool revealed) =>
            Execute(@"UPDATE DndDb.dbo.NpcSection SET IsRevealed = @r WHERE Id = @id;
UPDATE N SET UpdateTime = @t FROM DndDb.dbo.Npc AS N JOIN DndDb.dbo.NpcSection AS S ON S.NpcId = N.Id WHERE S.Id = @id", sectionId, ("@r", SqlDbType.Bit, revealed));

        bool Execute(string sql, int id, params (string, SqlDbType, object?)[] extra)
        {
            try
            {
                using var conn = Open();
                using var cmd = Cmd(conn, null, "SET XACT_ABORT ON; BEGIN TRANSACTION; " + sql + "; SELECT @@ROWCOUNT; COMMIT;",
                    extra.Concat(new (string, SqlDbType, object?)[] { ("@id", SqlDbType.Int, id), ("@t", SqlDbType.BigInt, DateTimeOffset.UtcNow.ToUnixTimeSeconds()) }).ToArray());
                // The first statement decides success; the row count reported is the last statement's.
                return Convert.ToInt32(cmd.ExecuteScalar()) > 0;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        /// <summary>
        /// Copies an NPC into another campaign as someone that party hasn't met: full HP, alive, secrets hidden,
        /// real name hidden if they have a cover name. The copy remembers the GM tools NPC it came from, through any
        /// copies in between (#238). Returns the new id, or 0.
        /// </summary>
        public int CopyNpc(int userId, int npcId, int toCampaignId)
        {
            try
            {
                using var conn = Open();
                using var cmd = Cmd(conn, null, @"SET XACT_ABORT ON; BEGIN TRANSACTION;
DECLARE @new int;
INSERT INTO DndDb.dbo.Npc (CampaignId, UserId, Name, ShownName, NameRevealed, Role, Location, Faction, Status, Attitude, StatMonsterId,
    MaxHp, CurrentHp, ArmorClass, InitiativeBonus, Description, Notes, Introduced, UpdateTime, LibraryNpcId)
SELECT @to, @u, Name, ShownName, CASE WHEN ISNULL(ShownName, N'') = N'' THEN 1 ELSE 0 END, Role, Location, Faction, 1, Attitude, StatMonsterId,
    MaxHp, MaxHp, ArmorClass, InitiativeBonus, Description, Notes, 0, @t, COALESCE(LibraryNpcId, CASE WHEN CampaignId IS NULL THEN Id END)
FROM DndDb.dbo.Npc WHERE Id = @id;
SET @new = CASE WHEN @@ROWCOUNT = 1 THEN SCOPE_IDENTITY() END;
IF @new IS NOT NULL
    INSERT INTO DndDb.dbo.NpcSection (NpcId, Title, Body, IsRevealed, SortOrder)
    SELECT @new, Title, Body, 0, SortOrder FROM DndDb.dbo.NpcSection WHERE NpcId = @id;
COMMIT;
SELECT @new;", ("@id", SqlDbType.Int, npcId), ("@to", SqlDbType.Int, toCampaignId), ("@u", SqlDbType.Int, userId), ("@t", SqlDbType.BigInt, DateTimeOffset.UtcNow.ToUnixTimeSeconds()));
                var v = cmd.ExecuteScalar();
                return v == null || v == DBNull.Value ? 0 : Convert.ToInt32(v);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return 0;
            }
        }

        /// <summary>
        /// Deletes an NPC, taking them out of prepared encounters. Past fights keep their combatant, and campaigns keep
        /// their copies.
        /// </summary>
        public bool DeleteNpc(int npcId)
        {
            try
            {
                using var conn = Open();
                using var cmd = Cmd(conn, null, @"SET XACT_ABORT ON; BEGIN TRANSACTION;
DELETE FROM DndDb.dbo.NpcSection WHERE NpcId = @id;
DELETE FROM DndDb.dbo.PreparedMonster WHERE NpcId = @id;
UPDATE DndDb.dbo.Combatant SET NpcId = NULL WHERE NpcId = @id;
UPDATE DndDb.dbo.Npc SET LibraryNpcId = NULL WHERE LibraryNpcId = @id;
DELETE FROM DndDb.dbo.Npc WHERE Id = @id;
SELECT @@ROWCOUNT;
COMMIT;", ("@id", SqlDbType.Int, npcId));
                return Convert.ToInt32(cmd.ExecuteScalar()) > 0;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        /// <summary>
        /// The NPCs a campaign's party has met: the name they know (the cover name until the real one is revealed),
        /// the description and revealed secrets only. Null on error.
        /// </summary>
        public List<KnownNpc>? GetKnownNpcs(int campaignId)
        {
            try
            {
                using var conn = Open();
                var npcs = new Dictionary<int, KnownNpc>();
                using (var cmd = Cmd(conn, null, @"SELECT Id, CASE WHEN NameRevealed = 0 AND ISNULL(ShownName, N'') <> N'' THEN ShownName ELSE Name END, Description
FROM DndDb.dbo.Npc WHERE CampaignId = @c AND Introduced = 1", ("@c", SqlDbType.Int, campaignId)))
                using (var r = cmd.ExecuteReader())
                    while (r.Read()) npcs[r.GetInt32(0)] = new KnownNpc { Id = r.GetInt32(0), Name = r.GetString(1), Description = r.GetString(2) };
                if (npcs.Count == 0) return new List<KnownNpc>();
                using (var cmd = Cmd(conn, null, $"SELECT NpcId, Id, Title, Body FROM DndDb.dbo.NpcSection WHERE IsRevealed = 1 AND NpcId IN ({string.Join(",", npcs.Keys)}) ORDER BY SortOrder, Id"))
                using (var r = cmd.ExecuteReader())
                    while (r.Read()) npcs[r.GetInt32(0)].Sections.Add(new NpcSection { Id = r.GetInt32(1), Title = r.GetString(2), Body = r.GetString(3), IsRevealed = true });
                return npcs.Values.OrderBy(n => n.Name, StringComparer.OrdinalIgnoreCase).ToList();
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        // ---------- monsters ----------

        /// <summary>The GM's monster library. Null on error.</summary>
        public List<Monster>? GetMonsters(int userId)
        {
            try
            {
                using var conn = Open();
                var monsters = new Dictionary<int, Monster>();
                using (var cmd = Cmd(conn, null, @"SELECT Id, Name, ShownName, Hp, HpDice, ArmorClass, InitiativeBonus, Cr, Abilities, SrdKey
FROM DndDb.dbo.Monster WHERE UserId = @u ORDER BY Name, Id", ("@u", SqlDbType.Int, userId)))
                using (var r = cmd.ExecuteReader())
                    while (r.Read())
                        monsters[r.GetInt32(0)] = new Monster
                        {
                            Id = r.GetInt32(0), Name = r.GetString(1), ShownName = r.IsDBNull(2) ? null : r.GetString(2), Hp = r.GetInt32(3),
                            HpDice = r.IsDBNull(4) ? null : r.GetString(4), ArmorClass = r.GetInt32(5), InitiativeBonus = r.GetInt32(6),
                            Cr = r.IsDBNull(7) ? null : r.GetString(7), Abilities = r.GetString(8), SrdKey = r.IsDBNull(9) ? null : r.GetString(9)
                        };
                if (monsters.Count == 0) return new List<Monster>();
                var ids = string.Join(",", monsters.Keys);
                using (var cmd = Cmd(conn, null, $"SELECT MonsterId, Name, ToHit, Damage FROM DndDb.dbo.MonsterAttack WHERE MonsterId IN ({ids}) ORDER BY SortOrder, Id"))
                using (var r = cmd.ExecuteReader())
                    while (r.Read()) monsters[r.GetInt32(0)].Attacks.Add(new MonsterAttack { Name = r.GetString(1), ToHit = r.IsDBNull(2) ? null : r.GetInt32(2), Damage = r.GetString(3) });
                using (var cmd = Cmd(conn, null, $@"SELECT DISTINCT PM.MonsterId, P.Name + N' (' + ISNULL(C.CampaignName, N'GM tools') + N')' FROM DndDb.dbo.PreparedMonster AS PM
JOIN DndDb.dbo.PreparedEncounter AS P ON PM.PreparedEncounterId = P.Id LEFT JOIN DndDb.dbo.CampaignName AS C ON P.CampaignId = C.Id
WHERE PM.MonsterId IN ({ids})"))
                using (var r = cmd.ExecuteReader())
                    while (r.Read()) monsters[r.GetInt32(0)].UsedIn.Add(r.GetString(1));
                foreach (var m in monsters.Values) m.UsedIn.Sort(StringComparer.OrdinalIgnoreCase);
                return monsters.Values.ToList();
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>Creates or updates one of the GM's monsters. Returns its id, or an error message.</summary>
        public (int id, string? error) SaveMonster(SaveMonsterRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                var ps = new (string, SqlDbType, object?)[]
                {
                    ("@u", SqlDbType.Int, req.UserId), ("@id", SqlDbType.Int, req.Id), ("@n", SqlDbType.NVarChar, req.Name.Trim()),
                    ("@shown", SqlDbType.NVarChar, Clean(req.ShownName)), ("@hp", SqlDbType.Int, req.Hp), ("@dice", SqlDbType.NVarChar, Clean(req.HpDice)),
                    ("@ac", SqlDbType.Int, req.ArmorClass), ("@init", SqlDbType.Int, req.InitiativeBonus), ("@cr", SqlDbType.NVarChar, Clean(req.Cr)),
                    ("@ab", SqlDbType.NVarChar, req.Abilities ?? ""), ("@t", SqlDbType.BigInt, DateTimeOffset.UtcNow.ToUnixTimeSeconds())
                };
                int id = req.Id;
                if (id == 0)
                {
                    // A copy of an SRD monster (#266) must name one that exists.
                    string? srdKey = null;
                    if (req.SrdKey != null)
                    {
                        using var check = Cmd(conn, tx, "SELECT 1 FROM DndDb.dbo.RulesEntry WHERE Kind = N'monster' AND EntryKey = @k", ("@k", SqlDbType.NVarChar, req.SrdKey));
                        if (check.ExecuteScalar() == null) return (0, "Unknown SRD monster");
                        srdKey = req.SrdKey;
                    }
                    using var cmd = Cmd(conn, tx, @"INSERT INTO DndDb.dbo.Monster (UserId, Name, ShownName, Hp, HpDice, ArmorClass, InitiativeBonus, Cr, Abilities, UpdateTime, SrdKey)
OUTPUT INSERTED.Id VALUES (@u, @n, @shown, @hp, @dice, @ac, @init, @cr, @ab, @t, @srd)", ps.Append(("@srd", SqlDbType.NVarChar, (object?)srdKey)).ToArray());
                    id = Convert.ToInt32(cmd.ExecuteScalar());
                }
                else
                {
                    using var cmd = Cmd(conn, tx, @"UPDATE DndDb.dbo.Monster SET Name = @n, ShownName = @shown, Hp = @hp, HpDice = @dice, ArmorClass = @ac,
    InitiativeBonus = @init, Cr = @cr, Abilities = @ab, UpdateTime = @t WHERE Id = @id AND UserId = @u", ps);
                    if (cmd.ExecuteNonQuery() == 0) return (0, "That monster isn't in your library");
                    using var del = Cmd(conn, tx, "DELETE FROM DndDb.dbo.MonsterAttack WHERE MonsterId = @id", ("@id", SqlDbType.Int, id));
                    del.ExecuteNonQuery();
                }
                for (int i = 0; i < req.Attacks.Count; i++)
                {
                    var a = req.Attacks[i];
                    using var cmd = Cmd(conn, tx, "INSERT INTO DndDb.dbo.MonsterAttack (MonsterId, Name, ToHit, Damage, SortOrder) VALUES (@m, @n, @hit, @dmg, @i)",
                        ("@m", SqlDbType.Int, id), ("@n", SqlDbType.NVarChar, a.Name.Trim()), ("@hit", SqlDbType.Int, a.ToHit), ("@dmg", SqlDbType.NVarChar, (a.Damage ?? "").Trim()), ("@i", SqlDbType.Int, i));
                    cmd.ExecuteNonQuery();
                }
                tx.Commit();
                return (id, null);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return (0, "Couldn't save the monster");
            }
        }

        /// <summary>Deletes one of the GM's monsters and takes it out of their prepared encounters.</summary>
        public bool DeleteMonster(int userId, int monsterId)
        {
            try
            {
                using var conn = Open();
                using var cmd = Cmd(conn, null, @"SET XACT_ABORT ON; BEGIN TRANSACTION;
DECLARE @ok int = 0;
IF EXISTS (SELECT 1 FROM DndDb.dbo.Monster WHERE Id = @id AND UserId = @u)
BEGIN
    DELETE FROM DndDb.dbo.MonsterAttack WHERE MonsterId = @id;
    DELETE FROM DndDb.dbo.PreparedMonster WHERE MonsterId = @id;
    UPDATE DndDb.dbo.Npc SET StatMonsterId = NULL WHERE StatMonsterId = @id;
    UPDATE DndDb.dbo.Combatant SET MonsterId = NULL WHERE MonsterId = @id;
    DELETE FROM DndDb.dbo.Monster WHERE Id = @id;
    SET @ok = 1;
END
COMMIT;
SELECT @ok;", ("@id", SqlDbType.Int, monsterId), ("@u", SqlDbType.Int, userId));
                return Convert.ToInt32(cmd.ExecuteScalar()) == 1;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }
    }
}
