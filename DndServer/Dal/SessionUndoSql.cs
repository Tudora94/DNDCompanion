using System.Data;
using System.Data.SqlClient;
using System.Text.Json;

namespace DndServer.Dal
{
    /// <summary>
    /// Undo for the GM's table actions (#176). Each undoable log entry stores what it changed as it was before
    /// (UndoJson). Undo puts those rows back, removes the entry (and the knockout line it caused) and logs that it was undone.
    /// Only the newest undoable entry can be undone, so later changes are never overwritten by an older snapshot.
    /// </summary>
    public partial class SessionSql
    {
        /// <summary>Set by an undoable change: the entry to offer in the GM's Undo toast.</summary>
        public int? LastUndoEventId { get; private set; }
        public string? LastUndoText { get; private set; }

        void Offer(int eventId, string text)
        {
            LastUndoEventId = eventId;
            LastUndoText = text;
        }

        /// <summary>A row as it was before a change. T says which table: sheet, combatant, encounter, npc, section, notices.</summary>
        public class Snap
        {
            public string T { get; set; } = "";
            public int Id { get; set; }
            public int? Hp { get; set; }
            public int? Temp { get; set; }
            public string? Cond { get; set; }
            public int? Ds { get; set; }
            public int? Df { get; set; }
            public int? Fate { get; set; }
            public bool? Removed { get; set; }
            public string? Name { get; set; }
            public string? Real { get; set; }
            public int? Round { get; set; }
            public int? Current { get; set; }
            public bool? Introduced { get; set; }
            public bool? NameRevealed { get; set; }
            public int? Status { get; set; }
            public bool? Revealed { get; set; }
            public List<int>? Ids { get; set; }
            /// <summary>Timed conditions on the combatant: name and rounds left.</summary>
            public Dictionary<string, int>? Timers { get; set; }
            /// <summary>For a sheet: the character's combatant in the active fight, whose timers are in Timers.</summary>
            public int? Combatant { get; set; }
        }

        static readonly JsonSerializerOptions SnapJson = new JsonSerializerOptions { DefaultIgnoreCondition = System.Text.Json.Serialization.JsonIgnoreCondition.WhenWritingNull };
        static string ToJson(List<Snap> snaps) => JsonSerializer.Serialize(snaps, SnapJson);

        // ---------- taking snapshots ----------

        static Dictionary<string, int> Timers(SqlConnection conn, SqlTransaction tx, int combatantId)
        {
            var timers = new Dictionary<string, int>();
            using var cmd = new SqlCommand("SELECT Condition, RoundsLeft FROM DndDb.dbo.CombatCondition WHERE CombatantId = @c", conn, tx);
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = combatantId;
            using var r = cmd.ExecuteReader();
            while (r.Read()) timers[r.GetString(0)] = r.GetInt32(1);
            return timers;
        }

        /// <summary>The character's combatant in the session's active fight, if any.</summary>
        static int? CombatantOfCharacter(SqlConnection conn, SqlTransaction tx, int sessionId, int characterId)
        {
            using var cmd = new SqlCommand(@"SELECT C.Id FROM DndDb.dbo.Combatant AS C JOIN DndDb.dbo.Encounter AS E ON C.EncounterId = E.Id
WHERE E.SessionId = @s AND E.Status IN (1, 2) AND C.CharacterId = @c AND C.Removed = 0", conn, tx);
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
            var v = cmd.ExecuteScalar();
            return v == null ? null : Convert.ToInt32(v);
        }

        static Snap SnapSheet(SqlConnection conn, SqlTransaction tx, int sessionId, int characterId)
        {
            var snap = new Snap { T = "sheet", Id = characterId };
            using (var cmd = new SqlCommand(@"SELECT S.CurrentHp, S.TempHp, S.Conditions, A.DeathSuccesses, A.DeathFailures
FROM DndDb.dbo.CharacterSheet AS S JOIN DndDb.dbo.SessionAttendee AS A ON A.CharacterId = S.CharacterId AND A.SessionId = @s
WHERE S.CharacterId = @c", conn, tx))
            {
                cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
                using var r = cmd.ExecuteReader();
                if (r.Read()) { snap.Hp = r.GetInt32(0); snap.Temp = r.GetInt32(1); snap.Cond = r.GetString(2); snap.Ds = r.GetByte(3); snap.Df = r.GetByte(4); }
            }
            snap.Combatant = CombatantOfCharacter(conn, tx, sessionId, characterId);
            if (snap.Combatant != null) snap.Timers = Timers(conn, tx, snap.Combatant.Value);
            return snap;
        }

        static Snap SnapCombatant(SqlConnection conn, SqlTransaction tx, int combatantId)
        {
            var snap = new Snap { T = "combatant", Id = combatantId };
            using (var cmd = new SqlCommand("SELECT Hp, TempHp, Conditions, Fate, Removed, Name, RealName FROM DndDb.dbo.Combatant WHERE Id = @c", conn, tx))
            {
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = combatantId;
                using var r = cmd.ExecuteReader();
                if (r.Read())
                {
                    snap.Hp = r.GetInt32(0); snap.Temp = r.GetInt32(1); snap.Cond = r.GetString(2);
                    snap.Fate = r.IsDBNull(3) ? 0 : r.GetByte(3); snap.Removed = r.GetBoolean(4);
                    snap.Name = r.GetString(5); snap.Real = r.IsDBNull(6) ? "" : r.GetString(6);
                }
            }
            snap.Timers = Timers(conn, tx, combatantId);
            return snap;
        }

        static Snap SnapEncounter(SqlConnection conn, SqlTransaction tx, int encounterId)
        {
            using var cmd = new SqlCommand("SELECT Round, ISNULL(CurrentCombatantId, 0) FROM DndDb.dbo.Encounter WHERE Id = @e", conn, tx);
            cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId;
            using var r = cmd.ExecuteReader();
            r.Read();
            return new Snap { T = "encounter", Id = encounterId, Round = r.GetInt32(0), Current = r.GetInt32(1) };
        }

        static Snap SnapNpc(SqlConnection conn, SqlTransaction tx, int npcId)
        {
            using var cmd = new SqlCommand("SELECT Introduced, NameRevealed, Status, CurrentHp FROM DndDb.dbo.Npc WHERE Id = @n", conn, tx);
            cmd.Parameters.Add("@n", SqlDbType.Int).Value = npcId;
            using var r = cmd.ExecuteReader();
            r.Read();
            return new Snap { T = "npc", Id = npcId, Introduced = r.GetBoolean(0), NameRevealed = r.GetBoolean(1), Status = r.GetByte(2), Hp = r.GetInt32(3) };
        }

        // ---------- undoing ----------

        /// <summary>Undoes the GM's newest undoable entry. Returns null on success, otherwise why not.</summary>
        public string? Undo(int sessionId, int userId, int eventId)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction(IsolationLevel.Serializable);
                if (!SessionLive(conn, tx, sessionId)) return "This session isn't live";
                string text, json; int? targetId, combatantId;
                using (var cmd = new SqlCommand(@"SELECT TOP (1) Id, Text, UndoJson, TargetId, TargetCombatantId FROM DndDb.dbo.SessionEvent WITH (UPDLOCK)
WHERE SessionId = @s AND UndoJson IS NOT NULL ORDER BY Id DESC", conn, tx))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                    using var r = cmd.ExecuteReader();
                    if (!r.Read() || r.GetInt32(0) != eventId) return "Only your latest change can be undone";
                    text = r.GetString(1); json = r.GetString(2);
                    targetId = r.IsDBNull(3) ? null : r.GetInt32(3); combatantId = r.IsDBNull(4) ? null : r.GetInt32(4);
                }
                var snaps = JsonSerializer.Deserialize<List<Snap>>(json) ?? new List<Snap>();
                foreach (var snap in snaps) Restore(conn, tx, sessionId, snap);

                // The entry goes, with the knockout line it caused.
                using (var cmd = new SqlCommand(@"DELETE FROM DndDb.dbo.SessionEvent WHERE Id = @id;
DELETE FROM DndDb.dbo.SessionEvent WHERE SessionId = @s AND Id > @id AND Kind = 5
    AND ISNULL(TargetId, 0) = ISNULL(@target, 0) AND ISNULL(TargetCombatantId, 0) = ISNULL(@combatant, 0);", conn, tx))
                {
                    cmd.Parameters.Add("@id", SqlDbType.Int).Value = eventId;
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                    cmd.Parameters.Add("@target", SqlDbType.Int).Value = (object?)targetId ?? DBNull.Value;
                    cmd.Parameters.Add("@combatant", SqlDbType.Int).Value = (object?)combatantId ?? DBNull.Value;
                    cmd.ExecuteNonQuery();
                }
                var now = NowMs();
                AddEvent(conn, tx, sessionId, Session.Models.SessionEventKind.Undo, null, userId, null, "Undone: " + text, false, now);
                Touch(conn, tx, sessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't undo that";
            }
        }

        static void Restore(SqlConnection conn, SqlTransaction tx, int sessionId, Snap s)
        {
            switch (s.T)
            {
                case "sheet":
                {
                    using (var cmd = new SqlCommand(@"UPDATE DndDb.dbo.CharacterSheet SET CurrentHp = @hp, TempHp = @temp, Conditions = @cond, UpdateTime = @t WHERE CharacterId = @c;
UPDATE DndDb.dbo.PlayerCharacterName SET UpdateTime = @t WHERE Id = @c;
UPDATE DndDb.dbo.SessionAttendee SET DeathSuccesses = @ds, DeathFailures = @df WHERE SessionId = @s AND CharacterId = @c;", conn, tx))
                    {
                        cmd.Parameters.Add("@hp", SqlDbType.Int).Value = s.Hp ?? 0;
                        cmd.Parameters.Add("@temp", SqlDbType.Int).Value = s.Temp ?? 0;
                        cmd.Parameters.Add("@cond", SqlDbType.VarChar).Value = s.Cond ?? "";
                        cmd.Parameters.Add("@ds", SqlDbType.TinyInt).Value = s.Ds ?? 0;
                        cmd.Parameters.Add("@df", SqlDbType.TinyInt).Value = s.Df ?? 0;
                        cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NextSheetTime(conn, tx, s.Id);
                        cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = s.Id;
                        cmd.ExecuteNonQuery();
                    }
                    if (s.Combatant != null) RestoreTimers(conn, tx, s.Combatant.Value, s.Timers);
                    break;
                }
                case "combatant":
                {
                    using (var cmd = new SqlCommand(@"UPDATE DndDb.dbo.Combatant SET Hp = @hp, TempHp = @temp, Conditions = @cond, Fate = @fate, Removed = @removed,
    Name = @name, RealName = @real WHERE Id = @c", conn, tx))
                    {
                        cmd.Parameters.Add("@hp", SqlDbType.Int).Value = s.Hp ?? 0;
                        cmd.Parameters.Add("@temp", SqlDbType.Int).Value = s.Temp ?? 0;
                        cmd.Parameters.Add("@cond", SqlDbType.NVarChar).Value = s.Cond ?? "";
                        cmd.Parameters.Add("@fate", SqlDbType.TinyInt).Value = s.Fate is int f && f > 0 ? f : DBNull.Value;
                        cmd.Parameters.Add("@removed", SqlDbType.Bit).Value = s.Removed ?? false;
                        cmd.Parameters.Add("@name", SqlDbType.NVarChar).Value = s.Name ?? "";
                        cmd.Parameters.Add("@real", SqlDbType.NVarChar).Value = string.IsNullOrEmpty(s.Real) ? DBNull.Value : s.Real;
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = s.Id;
                        cmd.ExecuteNonQuery();
                    }
                    RestoreTimers(conn, tx, s.Id, s.Timers);
                    using (var cmd = new SqlCommand("SELECT EncounterId FROM DndDb.dbo.Combatant WHERE Id = @c", conn, tx))
                    {
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = s.Id;
                        var encounterId = Convert.ToInt32(cmd.ExecuteScalar());
                        if (EncounterStatusOf(conn, tx, encounterId) == Session.Models.EncounterStatus.Fighting) Resort(conn, tx, encounterId);
                    }
                    break;
                }
                case "encounter":
                {
                    using var cmd = new SqlCommand("UPDATE DndDb.dbo.Encounter SET Round = @r, CurrentCombatantId = @c WHERE Id = @e AND Status IN (1, 2)", conn, tx);
                    cmd.Parameters.Add("@r", SqlDbType.Int).Value = s.Round ?? 1;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = s.Current is int c && c > 0 ? c : DBNull.Value;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = s.Id;
                    cmd.ExecuteNonQuery();
                    break;
                }
                case "npc":
                {
                    using var cmd = new SqlCommand("UPDATE DndDb.dbo.Npc SET Introduced = @i, NameRevealed = @n, Status = @st, CurrentHp = @hp, UpdateTime = @t WHERE Id = @id", conn, tx);
                    cmd.Parameters.Add("@i", SqlDbType.Bit).Value = s.Introduced ?? false;
                    cmd.Parameters.Add("@n", SqlDbType.Bit).Value = s.NameRevealed ?? true;
                    cmd.Parameters.Add("@st", SqlDbType.TinyInt).Value = s.Status ?? 1;
                    cmd.Parameters.Add("@hp", SqlDbType.Int).Value = s.Hp ?? 0;
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NowSeconds();
                    cmd.Parameters.Add("@id", SqlDbType.Int).Value = s.Id;
                    cmd.ExecuteNonQuery();
                    break;
                }
                case "section":
                {
                    using var cmd = new SqlCommand("UPDATE DndDb.dbo.NpcSection SET IsRevealed = @r WHERE Id = @id", conn, tx);
                    cmd.Parameters.Add("@r", SqlDbType.Bit).Value = s.Revealed ?? false;
                    cmd.Parameters.Add("@id", SqlDbType.Int).Value = s.Id;
                    cmd.ExecuteNonQuery();
                    break;
                }
                case "notices":
                {
                    // Pop-ups the change sent that nobody has seen yet are taken back.
                    var ids = (s.Ids ?? new List<int>()).Where(i => i > 0).ToList();
                    if (ids.Count == 0) break;
                    using var cmd = new SqlCommand($"DELETE FROM DndDb.dbo.SessionNotice WHERE SessionId = @s AND Seen = 0 AND Id IN ({string.Join(",", ids)})", conn, tx);
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                    cmd.ExecuteNonQuery();
                    break;
                }
            }
        }

        static void RestoreTimers(SqlConnection conn, SqlTransaction tx, int combatantId, Dictionary<string, int>? timers)
        {
            using (var del = new SqlCommand("DELETE FROM DndDb.dbo.CombatCondition WHERE CombatantId = @c", conn, tx))
            {
                del.Parameters.Add("@c", SqlDbType.Int).Value = combatantId;
                del.ExecuteNonQuery();
            }
            foreach (var (name, rounds) in timers ?? new Dictionary<string, int>()) SetTimer(conn, tx, combatantId, name, rounds);
        }
    }
}
