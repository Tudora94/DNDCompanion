using DndServer.Session.Models;
using System.Data;
using System.Data.SqlClient;
using System.Text.RegularExpressions;

namespace DndServer.Dal
{
    /// <summary>
    /// The live table (#176 sections 5-7): who's online, roll requests, death saves, using items, coins, NPCs at the
    /// table, and the combat controls added with the design canvas (roll for monsters, previous turn, remove, show real
    /// name, an NPC's fate, timed conditions).
    /// </summary>
    public partial class SessionSql
    {
        /// <summary>A player counts as online if their app checked in this recently. Apps poll every 2 seconds.</summary>
        public const long OnlineWindowMs = 20000;

        // ---------- presence ----------

        /// <summary>Records that the user's app just checked in, for each of their characters at the session.</summary>
        public void MarkSeen(int sessionId, int userId)
        {
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand(@"UPDATE A SET LastSeenTime = @now FROM DndDb.dbo.SessionAttendee AS A
JOIN DndDb.dbo.PlayerCharacterName AS P ON A.CharacterId = P.Id WHERE A.SessionId = @s AND P.UserId = @u", conn);
                cmd.Parameters.Add("@now", SqlDbType.BigInt).Value = NowMs();
                cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = userId;
                cmd.ExecuteNonQuery();
            }
            catch (Exception ex)
            {
                DbSettings.LogSkipped(ex);
                // Presence is a hint; a missed check-in only shows them offline for a moment.
            }
        }

        // ---------- death saves ----------

        static void ResetDeathSaves(SqlConnection conn, SqlTransaction tx, int sessionId, int characterId)
        {
            using var cmd = new SqlCommand("UPDATE DndDb.dbo.SessionAttendee SET DeathSuccesses = 0, DeathFailures = 0 WHERE SessionId = @s AND CharacterId = @c", conn, tx);
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
            cmd.ExecuteNonQuery();
        }

        /// <summary>
        /// A death save for a character at 0 HP: 10 or more is a success, 1 counts as two failures, 20 brings them back
        /// on 1 HP. Three successes and they're stable; three failures and they die.
        /// </summary>
        public string? DeathSave(DeathSaveRequest req)
        {
            if (req.Roll < 1 || req.Roll > 20) return "A death save is a d20 roll, 1 to 20";
            for (var attempt = 1; ; attempt++)
            {
                try
                {
                    using var conn = Open();
                    using var tx = conn.BeginTransaction();
                    LastUndoEventId = null; LastUndoText = null; // nothing offered by an attempt that was rolled back
                    // Lock the sheet row first: a tap that has to wait then holds no other locks, so concurrent taps
                    // queue up instead of deadlocking (#199). A non-attending character's new sheet is rolled back.
                    EnsureSheet(conn, tx, req.CharacterId);
                    if (!AttendingLive(conn, tx, req.SessionId, req.CharacterId)) return "That character isn't in this live session";
                    string name; int hp, max, temp, successes, failures;
                    using (var cmd = new SqlCommand(@"SELECT P.CharacterName, S.CurrentHp, S.MaxHp, S.TempHp, A.DeathSuccesses, A.DeathFailures
FROM DndDb.dbo.CharacterSheet AS S WITH (UPDLOCK, HOLDLOCK)
JOIN DndDb.dbo.PlayerCharacterName AS P ON S.CharacterId = P.Id
JOIN DndDb.dbo.SessionAttendee AS A WITH (UPDLOCK) ON A.CharacterId = P.Id AND A.SessionId = @s
WHERE S.CharacterId = @c", conn, tx))
                    {
                        cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CharacterId;
                        using var r = cmd.ExecuteReader();
                        r.Read();
                        name = r.GetString(0); hp = r.GetInt32(1); max = r.GetInt32(2); temp = r.GetInt32(3); successes = r.GetByte(4); failures = r.GetByte(5);
                    }
                    if (hp > 0) return $"{name} isn't down";
                    if (successes >= 3) return $"{name} is already stable";
                    if (failures >= 3) return $"{name} has died";
                    var now = NowMs();
                    string text;
                    if (req.Roll == 20)
                    {
                        SaveHp(conn, tx, req.CharacterId, 1, temp);
                        ResetDeathSaves(conn, tx, req.SessionId, req.CharacterId);
                        text = $"{name} rolled a natural 20 on a death save and is back up with 1 HP!";
                    }
                    else
                    {
                        if (req.Roll == 1) failures = Math.Min(3, failures + 2);
                        else if (req.Roll >= 10) successes++;
                        else failures++;
                        using (var cmd = new SqlCommand("UPDATE DndDb.dbo.SessionAttendee SET DeathSuccesses = @ds, DeathFailures = @df WHERE SessionId = @s AND CharacterId = @c", conn, tx))
                        {
                            cmd.Parameters.Add("@ds", SqlDbType.TinyInt).Value = successes;
                            cmd.Parameters.Add("@df", SqlDbType.TinyInt).Value = failures;
                            cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                            cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CharacterId;
                            cmd.ExecuteNonQuery();
                        }
                        text = failures >= 3 ? $"{name} failed their third death save and has died."
                            : successes >= 3 ? $"{name} made their third death save and is stable."
                            : $"{name} rolled {req.Roll} on a death save: {(req.Roll == 1 ? "two failures" : req.Roll >= 10 ? "a success" : "a failure")} ({successes} of 3 successes, {failures} of 3 failures).";
                    }
                    var outcome = req.Roll == 20 || successes >= 3 || failures >= 3;
                    AddEvent(conn, tx, req.SessionId, SessionEventKind.Down, req.CharacterId, req.UserId, null, text, outcome, now);
                    Touch(conn, tx, req.SessionId, now);
                    tx.Commit();
                    return null;
                }
                catch (Exception ex) when (DbSettings.IsDeadlock(ex) && attempt < DbSettings.DeadlockAttempts)
                {
                    DbSettings.BeforeDeadlockRetry(ex, attempt);
                }
                catch (Exception ex)
                {
                    DbSettings.LogFailure(ex);
                    return "Couldn't record the death save";
                }
            }
        }

        // ---------- timed conditions ----------

        static void SetTimer(SqlConnection conn, SqlTransaction tx, int combatantId, string condition, int rounds)
        {
            using var cmd = new SqlCommand(@"DELETE FROM DndDb.dbo.CombatCondition WHERE CombatantId = @c AND Condition = @n;
INSERT INTO DndDb.dbo.CombatCondition (CombatantId, Condition, RoundsLeft) VALUES (@c, @n, @r);", conn, tx);
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = combatantId;
            cmd.Parameters.Add("@n", SqlDbType.NVarChar).Value = condition;
            cmd.Parameters.Add("@r", SqlDbType.Int).Value = Math.Clamp(rounds, 1, 100);
            cmd.ExecuteNonQuery();
        }

        static void ClearTimer(SqlConnection conn, SqlTransaction tx, int combatantId, string condition)
        {
            using var cmd = new SqlCommand("DELETE FROM DndDb.dbo.CombatCondition WHERE CombatantId = @c AND Condition = @n", conn, tx);
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = combatantId;
            cmd.Parameters.Add("@n", SqlDbType.NVarChar).Value = condition;
            cmd.ExecuteNonQuery();
        }

        static string RoundsText(int rounds) => rounds <= 0 ? "" : rounds == 1 ? " for 1 round" : $" for {rounds} rounds";

        /// <summary>At the end of a combatant's turn their timed conditions count down; those that run out are removed.</summary>
        static void CountDownConditions(SqlConnection conn, SqlTransaction tx, int sessionId, int userId, int combatantId, long now)
        {
            var timers = Timers(conn, tx, combatantId);
            if (timers.Count == 0) return;
            int? characterId; string name;
            using (var cmd = new SqlCommand("SELECT CharacterId, Name FROM DndDb.dbo.Combatant WHERE Id = @c", conn, tx))
            {
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = combatantId;
                using var r = cmd.ExecuteReader();
                r.Read(); characterId = r.IsDBNull(0) ? null : r.GetInt32(0); name = r.GetString(1);
            }
            foreach (var (condition, left) in timers)
            {
                if (left > 1) { SetTimer(conn, tx, combatantId, condition, left - 1); continue; }
                ClearTimer(conn, tx, combatantId, condition);
                if (characterId != null)
                {
                    using var cmd = new SqlCommand("SELECT Conditions FROM DndDb.dbo.CharacterSheet WITH (UPDLOCK) WHERE CharacterId = @c", conn, tx);
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId.Value;
                    var kept = CharacterSheetSql.SplitConditions(Convert.ToString(cmd.ExecuteScalar()) ?? "").Where(c => !c.Equals(condition, StringComparison.OrdinalIgnoreCase)).ToList();
                    using var upd = new SqlCommand(@"UPDATE DndDb.dbo.CharacterSheet SET Conditions = @v, UpdateTime = @t WHERE CharacterId = @c;
UPDATE DndDb.dbo.PlayerCharacterName SET UpdateTime = @t WHERE Id = @c;", conn, tx);
                    upd.Parameters.Add("@v", SqlDbType.VarChar).Value = CharacterSheetSql.JoinConditions(kept);
                    upd.Parameters.Add("@t", SqlDbType.BigInt).Value = NextSheetTime(conn, tx, characterId.Value);
                    upd.Parameters.Add("@c", SqlDbType.Int).Value = characterId.Value;
                    upd.ExecuteNonQuery();
                }
                else
                {
                    using var cmd = new SqlCommand("SELECT Conditions FROM DndDb.dbo.Combatant WITH (UPDLOCK) WHERE Id = @c", conn, tx);
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = combatantId;
                    var kept = CharacterSheetSql.SplitConditions(Convert.ToString(cmd.ExecuteScalar()) ?? "").Where(c => !c.Equals(condition, StringComparison.OrdinalIgnoreCase)).ToList();
                    using var upd = new SqlCommand("UPDATE DndDb.dbo.Combatant SET Conditions = @v WHERE Id = @c", conn, tx);
                    upd.Parameters.Add("@v", SqlDbType.NVarChar).Value = CharacterSheetSql.JoinConditions(kept);
                    upd.Parameters.Add("@c", SqlDbType.Int).Value = combatantId;
                    upd.ExecuteNonQuery();
                }
                AddEvent(conn, tx, sessionId, SessionEventKind.Condition, characterId, userId, null, $"{name} is no longer {condition.ToLowerInvariant()}.", false, now, characterId == null ? combatantId : null);
            }
        }

        // ---------- dice ----------

        static readonly Random HpDice = new Random();
        static readonly Regex DicePattern = new Regex(@"(\d+)\s*d\s*(\d+)\s*(?:([+-])\s*(\d+))?", RegexOptions.IgnoreCase);

        /// <summary>Rolls dice written like "2d8+4". Null if there are none, or they're unreasonable.</summary>
        public static int? RollDice(string? dice)
        {
            var m = DicePattern.Match(dice ?? "");
            if (!m.Success) return null;
            int count = int.Parse(m.Groups[1].Value), sides = int.Parse(m.Groups[2].Value);
            if (count < 1 || count > 100 || sides < 2 || sides > 100) return null;
            var total = m.Groups[4].Success ? (m.Groups[3].Value == "-" ? -1 : 1) * int.Parse(m.Groups[4].Value) : 0;
            lock (HpDice) for (int i = 0; i < count; i++) total += HpDice.Next(1, sides + 1);
            return total;
        }

        /// <summary>Monsters with HP dice (not NPCs, who keep their own HP) get rolled HP instead of the average.</summary>
        static void RollMonsterHp(SqlConnection conn, SqlTransaction tx, int encounterId)
        {
            var rows = new List<(int id, string dice)>();
            using (var cmd = new SqlCommand("SELECT Id, HpDice FROM DndDb.dbo.Combatant WHERE EncounterId = @e AND Kind = 1 AND NpcId IS NULL AND HpDice IS NOT NULL AND Removed = 0", conn, tx))
            {
                cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId;
                using var r = cmd.ExecuteReader();
                while (r.Read()) rows.Add((r.GetInt32(0), r.GetString(1)));
            }
            foreach (var (id, dice) in rows)
            {
                var hp = RollDice(dice);
                if (hp == null) continue;
                using var cmd = new SqlCommand("UPDATE DndDb.dbo.Combatant SET Hp = @hp, MaxHp = @hp WHERE Id = @c", conn, tx);
                cmd.Parameters.Add("@hp", SqlDbType.Int).Value = Math.Clamp(hp.Value, 1, 9999);
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = id;
                cmd.ExecuteNonQuery();
            }
        }

        // ---------- combat controls ----------

        /// <summary>
        /// Rolls initiative for the monsters: all of them while initiative is being rolled (so "Roll again" works),
        /// and only those without a roll once the fight has begun.
        /// </summary>
        public string? RollForMonsters(SimpleSessionRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction(IsolationLevel.Serializable);
                var encounterId = ActiveEncounterId(conn, tx, req.SessionId);
                if (encounterId == null) return "There's no fight under way";
                var fighting = EncounterStatusOf(conn, tx, encounterId.Value) == EncounterStatus.Fighting;
                var monsters = new List<(int id, string name, int bonus)>();
                using (var cmd = new SqlCommand($"SELECT Id, Name, InitiativeBonus FROM DndDb.dbo.Combatant WHERE EncounterId = @e AND Kind = 1 AND Removed = 0 {(fighting ? "AND Initiative IS NULL" : "")} ORDER BY JoinedOrder", conn, tx))
                {
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    using var r = cmd.ExecuteReader();
                    while (r.Read()) monsters.Add((r.GetInt32(0), r.GetString(1), r.GetInt32(2)));
                }
                if (monsters.Count == 0) return "There are no monsters to roll for";
                var rolls = new List<string>();
                foreach (var (id, name, bonus) in monsters)
                {
                    var roll = D20() + bonus;
                    using var cmd = new SqlCommand("UPDATE DndDb.dbo.Combatant SET Initiative = @i WHERE Id = @c", conn, tx);
                    cmd.Parameters.Add("@i", SqlDbType.Int).Value = roll;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = id;
                    cmd.ExecuteNonQuery();
                    rolls.Add($"{name} {roll}");
                }
                if (fighting) Resort(conn, tx, encounterId.Value);
                var now = NowMs();
                AddEvent(conn, tx, req.SessionId, SessionEventKind.General, null, req.UserId, null, "Rolled initiative for the monsters: " + string.Join(", ", rolls) + ".", false, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't roll for the monsters";
            }
        }

        /// <summary>Goes back a turn, skipping anyone out of the fight. Timed conditions don't count back up.</summary>
        public string? PreviousTurn(SimpleSessionRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction(IsolationLevel.Serializable);
                var encounterId = ActiveEncounterId(conn, tx, req.SessionId);
                if (encounterId == null) return "There's no fight under way";
                var before = SnapEncounter(conn, tx, encounterId.Value);
                if (EncounterStatusOf(conn, tx, encounterId.Value) != EncounterStatus.Fighting) return "Combat hasn't begun yet";
                var round = before.Round ?? 1;
                var order = Order(conn, tx, encounterId.Value);
                var i = order.FindIndex(o => o.id == before.Current);
                if (i < 0) i = 0;
                for (int step = 0; step < order.Count; step++)
                {
                    i--;
                    if (i < 0)
                    {
                        if (round <= 1) return "This is the first turn of the fight";
                        round--; i = order.Count - 1;
                    }
                    if (!IsOut(order[i])) break;
                }
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.Encounter SET Round = @r, CurrentCombatantId = @c WHERE Id = @e", conn, tx))
                {
                    cmd.Parameters.Add("@r", SqlDbType.Int).Value = round;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = order[i].id;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    cmd.ExecuteNonQuery();
                }
                var now = NowMs();
                AddEvent(conn, tx, req.SessionId, SessionEventKind.General, null, req.UserId, null, $"Back to {order[i].name}'s turn (round {round}).", false, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't go back a turn";
            }
        }

        /// <summary>Takes a monster out of the fight (characters stay). If it was their turn, the next one starts.</summary>
        public string? RemoveCombatant(CombatantRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction(IsolationLevel.Serializable);
                var encounterId = ActiveEncounterId(conn, tx, req.SessionId);
                if (encounterId == null) return "There's no fight under way";
                string? name;
                using (var cmd = new SqlCommand("SELECT Name FROM DndDb.dbo.Combatant WHERE Id = @c AND EncounterId = @e AND Kind = 1 AND Removed = 0", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CombatantId;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    name = cmd.ExecuteScalar() as string;
                }
                if (name == null) return "Only monsters in this fight can be removed";
                var snaps = new List<Snap> { SnapCombatant(conn, tx, req.CombatantId), SnapEncounter(conn, tx, encounterId.Value) };
                var order = Order(conn, tx, encounterId.Value);
                var index = order.FindIndex(o => o.id == req.CombatantId);
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.Combatant SET Removed = 1 WHERE Id = @c; DELETE FROM DndDb.dbo.CombatCondition WHERE CombatantId = @c;", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CombatantId;
                    cmd.ExecuteNonQuery();
                }
                var now = NowMs();
                if (snaps[1].Current == req.CombatantId)
                {
                    // Their turn: hand it to the next one still in the fight.
                    var round = snaps[1].Round ?? 1;
                    int? next = null;
                    for (int step = 1; step < order.Count; step++)
                    {
                        var j = (index + step) % order.Count;
                        if (order[j].id == req.CombatantId || IsOut(order[j])) continue;
                        next = order[j].id;
                        if (index + step >= order.Count) round++; // wrapped round to the top
                        break;
                    }
                    using var cmd = new SqlCommand("UPDATE DndDb.dbo.Encounter SET CurrentCombatantId = @c, Round = @r WHERE Id = @e", conn, tx);
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = (object?)next ?? DBNull.Value;
                    cmd.Parameters.Add("@r", SqlDbType.Int).Value = round;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    cmd.ExecuteNonQuery();
                }
                var text = $"Removed {name} from the fight.";
                Offer(AddEvent(conn, tx, req.SessionId, SessionEventKind.General, null, req.UserId, null, text, false, now, req.CombatantId, ToJson(snaps)), $"Removed {name}");
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't remove them";
            }
        }

        /// <summary>Players see a monster's real name from now on (and an NPC's, everywhere).</summary>
        public string? RevealCombatantName(CombatantRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                var encounterId = ActiveEncounterId(conn, tx, req.SessionId);
                if (encounterId == null) return "There's no fight under way";
                string cover; string? real; int? npcId;
                using (var cmd = new SqlCommand("SELECT Name, RealName, NpcId FROM DndDb.dbo.Combatant WITH (UPDLOCK) WHERE Id = @c AND EncounterId = @e AND Removed = 0", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CombatantId;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    using var r = cmd.ExecuteReader();
                    if (!r.Read()) return "They aren't in this fight";
                    cover = r.GetString(0); real = r.IsDBNull(1) ? null : r.GetString(1); npcId = r.IsDBNull(2) ? null : r.GetInt32(2);
                }
                if (real == null) return "Players already see their real name";
                var snaps = new List<Snap> { SnapCombatant(conn, tx, req.CombatantId) };
                if (npcId != null) snaps.Add(SnapNpc(conn, tx, npcId.Value));
                using (var cmd = new SqlCommand(@"UPDATE DndDb.dbo.Combatant SET Name = RealName, RealName = NULL WHERE Id = @c;
UPDATE DndDb.dbo.Npc SET NameRevealed = 1, UpdateTime = @t WHERE Id = @n;", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CombatantId;
                    cmd.Parameters.Add("@n", SqlDbType.Int).Value = (object?)npcId ?? DBNull.Value;
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NowSeconds();
                    cmd.ExecuteNonQuery();
                }
                var now = NowMs();
                var text = $"The {cover} is {real}.";
                Offer(AddEvent(conn, tx, req.SessionId, SessionEventKind.Npc, null, req.UserId, null, text, true, now, req.CombatantId, ToJson(snaps)), $"Players now see {real}");
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't show their real name";
            }
        }

        /// <summary>What happened to an NPC at 0 HP. Saved to the NPC, so the party's journal shows it too.</summary>
        public string? SetFate(SetFateRequest req)
        {
            if (req.Fate < NpcFate.Dead || req.Fate > NpcFate.Fled) return "Choose dead, knocked out or fled";
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                var encounterId = ActiveEncounterId(conn, tx, req.SessionId);
                if (encounterId == null) return "There's no fight under way";
                string name; int hp; int? npcId;
                using (var cmd = new SqlCommand("SELECT Name, Hp, NpcId FROM DndDb.dbo.Combatant WITH (UPDLOCK) WHERE Id = @c AND EncounterId = @e AND Removed = 0", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CombatantId;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    using var r = cmd.ExecuteReader();
                    if (!r.Read()) return "They aren't in this fight";
                    name = r.GetString(0); hp = r.GetInt32(1); npcId = r.IsDBNull(2) ? null : r.GetInt32(2);
                }
                if (npcId == null) return "Only NPCs have a fate to choose";
                if (hp > 0) return $"{name} is still standing";
                var snaps = new List<Snap> { SnapCombatant(conn, tx, req.CombatantId), SnapNpc(conn, tx, npcId.Value) };
                var newHp = req.Fate == NpcFate.Fled ? 1 : 0;
                using (var cmd = new SqlCommand($@"UPDATE DndDb.dbo.Combatant SET Fate = @f, Hp = @hp WHERE Id = @c;
UPDATE DndDb.dbo.Npc SET CurrentHp = @hp, {(req.Fate == NpcFate.Dead ? "Status = 2, " : "")}UpdateTime = @t WHERE Id = @n;", conn, tx))
                {
                    cmd.Parameters.Add("@f", SqlDbType.TinyInt).Value = req.Fate;
                    cmd.Parameters.Add("@hp", SqlDbType.Int).Value = newHp;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CombatantId;
                    cmd.Parameters.Add("@n", SqlDbType.Int).Value = npcId.Value;
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NowSeconds();
                    cmd.ExecuteNonQuery();
                }
                var now = NowMs();
                // Name is what the players know them as, so the recap doesn't give away a hidden name.
                var text = req.Fate switch { NpcFate.Dead => $"{name} died.", NpcFate.KnockedOut => $"{name} was knocked out.", _ => $"{name} fled." };
                Offer(AddEvent(conn, tx, req.SessionId, SessionEventKind.Npc, null, req.UserId, null, text, true, now, req.CombatantId, ToJson(snaps)), text.TrimEnd('.'));
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't save what happened";
            }
        }

        // ---------- NPCs at the table ----------

        /// <summary>Introduces an NPC, reveals their real name, or reveals one of their secrets. Everyone at the table gets a pop-up.</summary>
        public string? NpcAction(NpcActionRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                if (!SessionLive(conn, tx, req.SessionId)) return "This session isn't live";
                var campaignId = CampaignOfSession(conn, tx, req.SessionId);
                string name, description; string? cover; bool introduced, nameRevealed;
                using (var cmd = new SqlCommand("SELECT Name, ShownName, Description, Introduced, NameRevealed FROM DndDb.dbo.Npc WITH (UPDLOCK) WHERE Id = @n AND CampaignId = @c", conn, tx))
                {
                    cmd.Parameters.Add("@n", SqlDbType.Int).Value = req.NpcId;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                    using var r = cmd.ExecuteReader();
                    if (!r.Read()) return "That NPC isn't in this campaign";
                    name = r.GetString(0); cover = r.IsDBNull(1) || r.GetString(1).Trim().Length == 0 ? null : r.GetString(1).Trim();
                    description = r.GetString(2); introduced = r.GetBoolean(3); nameRevealed = r.GetBoolean(4);
                }
                var known = cover != null && !nameRevealed ? cover : name;
                var snaps = new List<Snap> { SnapNpc(conn, tx, req.NpcId) };
                string title, body, logText, undoText; int kind;
                switch (req.Action)
                {
                    case NpcActionKind.Introduce:
                        if (introduced) return $"{known} has already been introduced";
                        Execute(conn, tx, "UPDATE DndDb.dbo.Npc SET Introduced = 1, UpdateTime = @t WHERE Id = @id", req.NpcId);
                        kind = NoticeKind.SomeoneNew; title = known;
                        body = description.Trim().Length > 0 ? description.Trim() : "They're in the campaign journal under NPCs.";
                        logText = $"Introduced {known} to the party."; undoText = $"Introduced {known}";
                        break;
                    case NpcActionKind.RevealName:
                        if (cover == null || nameRevealed) return "The party already knows their name";
                        if (!introduced) return "Introduce them first";
                        Execute(conn, tx, "UPDATE DndDb.dbo.Npc SET NameRevealed = 1, UpdateTime = @t WHERE Id = @id", req.NpcId);
                        // Keep a fight's turn order in step: players see the real name there too.
                        using (var cmd = new SqlCommand(@"UPDATE C SET Name = C.RealName, RealName = NULL FROM DndDb.dbo.Combatant AS C
JOIN DndDb.dbo.Encounter AS E ON C.EncounterId = E.Id WHERE E.SessionId = @s AND E.Status IN (1, 2) AND C.NpcId = @n AND C.RealName IS NOT NULL", conn, tx))
                        {
                            cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                            cmd.Parameters.Add("@n", SqlDbType.Int).Value = req.NpcId;
                            cmd.ExecuteNonQuery();
                        }
                        kind = NoticeKind.SecretRevealed; title = $"{cover} is {name}";
                        body = "Their journal entry now shows their real name.";
                        logText = $"Revealed that “{cover}” is {name}."; undoText = $"Revealed {name}'s name";
                        break;
                    case NpcActionKind.RevealSection:
                        if (!introduced) return "Introduce them first";
                        string sectionTitle, sectionBody;
                        using (var cmd = new SqlCommand("SELECT Title, Body, IsRevealed FROM DndDb.dbo.NpcSection WITH (UPDLOCK) WHERE Id = @x AND NpcId = @n", conn, tx))
                        {
                            cmd.Parameters.Add("@x", SqlDbType.Int).Value = req.SectionId ?? 0;
                            cmd.Parameters.Add("@n", SqlDbType.Int).Value = req.NpcId;
                            using var r = cmd.ExecuteReader();
                            if (!r.Read()) return "That secret isn't one of theirs";
                            if (r.GetBoolean(2)) return "That's already revealed";
                            sectionTitle = r.GetString(0); sectionBody = r.GetString(1);
                        }
                        snaps.Add(new Snap { T = "section", Id = req.SectionId!.Value, Revealed = false });
                        Execute(conn, tx, "UPDATE DndDb.dbo.NpcSection SET IsRevealed = 1 WHERE Id = @id", req.SectionId!.Value);
                        kind = NoticeKind.SecretRevealed; title = $"Something new about {known}";
                        body = sectionTitle.Trim().Length > 0 ? $"{sectionTitle}: {sectionBody}" : sectionBody;
                        logText = $"Revealed “{sectionTitle}” about {known}."; undoText = $"Revealed {sectionTitle}";
                        break;
                    default:
                        return "Unknown action";
                }
                var now = NowMs();
                var noticeIds = new List<int>();
                foreach (var characterId in Attendees(conn, tx, req.SessionId))
                    noticeIds.Add(Notify(conn, tx, req.SessionId, characterId, title, body, now, kind));
                snaps.Add(new Snap { T = "notices", Ids = noticeIds });
                Offer(AddEvent(conn, tx, req.SessionId, SessionEventKind.Npc, null, req.UserId, null, logText, true, now, null, ToJson(snaps)), undoText);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't do that";
            }
        }

        static void Execute(SqlConnection conn, SqlTransaction tx, string sql, int id)
        {
            using var cmd = new SqlCommand(sql, conn, tx);
            cmd.Parameters.Add("@id", SqlDbType.Int).Value = id;
            if (sql.Contains("@t")) cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NowSeconds();
            cmd.ExecuteNonQuery();
        }

        static List<int> Attendees(SqlConnection conn, SqlTransaction tx, int sessionId)
        {
            var ids = new List<int>();
            using var cmd = new SqlCommand("SELECT CharacterId FROM DndDb.dbo.SessionAttendee WHERE SessionId = @s", conn, tx);
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            using var r = cmd.ExecuteReader();
            while (r.Read()) ids.Add(r.GetInt32(0));
            return ids;
        }

        // ---------- roll requests ----------

        /// <summary>The GM asks one character or everyone at the table for an ability check or saving throw. Any earlier request closes.</summary>
        public string? RequestRoll(RequestRollRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                if (!SessionLive(conn, tx, req.SessionId)) return "This session isn't live";
                if (req.CharacterId != null && !AttendingLive(conn, tx, req.SessionId, req.CharacterId.Value)) return "That character isn't at the table";
                var ability = req.Ability.ToUpperInvariant();
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.RollRequest SET Closed = 1 WHERE SessionId = @s AND Closed = 0", conn, tx))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    cmd.ExecuteNonQuery();
                }
                var now = NowMs();
                int requestId;
                using (var cmd = new SqlCommand(@"INSERT INTO DndDb.dbo.RollRequest (SessionId, CharacterId, Kind, Ability, Dc, CreatedTime) OUTPUT INSERTED.Id VALUES (@s, @c, @k, @a, @dc, @now)", conn, tx))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = (object?)req.CharacterId ?? DBNull.Value;
                    cmd.Parameters.Add("@k", SqlDbType.TinyInt).Value = req.Kind;
                    cmd.Parameters.Add("@a", SqlDbType.Char).Value = ability;
                    cmd.Parameters.Add("@dc", SqlDbType.Int).Value = req.Dc;
                    cmd.Parameters.Add("@now", SqlDbType.BigInt).Value = now;
                    requestId = Convert.ToInt32(cmd.ExecuteScalar());
                }
                var targets = req.CharacterId != null ? new List<int> { req.CharacterId.Value } : Attendees(conn, tx, req.SessionId);
                foreach (var id in targets)
                {
                    using var cmd = new SqlCommand("INSERT INTO DndDb.dbo.RollResult (RequestId, CharacterId) VALUES (@r, @c)", conn, tx);
                    cmd.Parameters.Add("@r", SqlDbType.Int).Value = requestId;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = id;
                    cmd.ExecuteNonQuery();
                }
                var who = req.CharacterId != null ? CharacterName(conn, tx, req.CharacterId.Value) : "the party";
                AddEvent(conn, tx, req.SessionId, SessionEventKind.Roll, req.CharacterId, req.UserId, null, $"Asked {who} for a {RollLabel(req.Kind, ability)} (DC {req.Dc}).", false, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't ask for the roll";
            }
        }

        static string RollLabel(int kind, string ability) => $"{ability} {(kind == 2 ? "save" : "check")}";

        /// <summary>A player (or the GM for them) sends the total for an open request.</summary>
        public string? SendRoll(SendRollRequest req)
        {
            if (req.Total < -20 || req.Total > 60) return "That total doesn't look right";
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                int kind, dc; string ability;
                using (var cmd = new SqlCommand(@"SELECT Q.Kind, Q.Ability, Q.Dc FROM DndDb.dbo.RollRequest AS Q
JOIN DndDb.dbo.RollResult AS R WITH (UPDLOCK) ON R.RequestId = Q.Id AND R.CharacterId = @c
JOIN DndDb.dbo.CampaignSession AS S ON Q.SessionId = S.Id
WHERE Q.Id = @q AND Q.SessionId = @s AND Q.Closed = 0 AND S.Status = 1", conn, tx))
                {
                    cmd.Parameters.Add("@q", SqlDbType.Int).Value = req.RequestId;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CharacterId;
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    using var r = cmd.ExecuteReader();
                    if (!r.Read()) return "The GM isn't waiting for that roll any more";
                    kind = r.GetByte(0); ability = r.GetString(1); dc = r.GetInt32(2);
                }
                var now = NowMs();
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.RollResult SET Total = @t, SentTime = @now WHERE RequestId = @q AND CharacterId = @c", conn, tx))
                {
                    cmd.Parameters.Add("@t", SqlDbType.Int).Value = req.Total;
                    cmd.Parameters.Add("@now", SqlDbType.BigInt).Value = now;
                    cmd.Parameters.Add("@q", SqlDbType.Int).Value = req.RequestId;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CharacterId;
                    cmd.ExecuteNonQuery();
                }
                var name = CharacterName(conn, tx, req.CharacterId);
                AddEvent(conn, tx, req.SessionId, SessionEventKind.Roll, req.CharacterId, req.UserId, null,
                    $"{name} rolled {req.Total} on the {RollLabel(kind, ability)}: {(req.Total >= dc ? "pass" : "fail")}.", false, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't send the roll";
            }
        }

        /// <summary>The GM is done with the open request.</summary>
        public string? CloseRoll(SimpleSessionRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.RollRequest SET Closed = 1 WHERE SessionId = @s AND Closed = 0", conn, tx))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    if (cmd.ExecuteNonQuery() == 0) return null;
                }
                Touch(conn, tx, req.SessionId, NowMs());
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't close the roll";
            }
        }

        /// <summary>
        /// The open roll request. The GM gets the DC and pass or fail for everyone; a player gets it only if one of their
        /// characters was asked, with just their own rows and no DC.
        /// </summary>
        static RollRequestState? ReadRollRequest(SqlConnection conn, int sessionId, bool forDm, int userId)
        {
            RollRequestState? q = null;
            var dc = 0;
            using (var cmd = new SqlCommand("SELECT TOP (1) Id, Kind, Ability, Dc, CharacterId FROM DndDb.dbo.RollRequest WHERE SessionId = @s AND Closed = 0 ORDER BY Id DESC", conn))
            {
                cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                using var r = cmd.ExecuteReader();
                if (r.Read())
                {
                    dc = r.GetInt32(3);
                    q = new RollRequestState { Id = r.GetInt32(0), Kind = r.GetByte(1), Ability = r.GetString(2).Trim(), Dc = forDm ? dc : 0, Everyone = r.IsDBNull(4) };
                }
            }
            if (q == null) return null;
            // The bonus: the ability modifier, plus the proficiency bonus for a saving throw the character's class is proficient in.
            using (var cmd = new SqlCommand(@"SELECT R.CharacterId, P.CharacterName, R.Total,
    CAST(FLOOR((CASE @ab WHEN 'STR' THEN ISNULL(S.Strength, 10) WHEN 'DEX' THEN ISNULL(S.Dexterity, 10) WHEN 'CON' THEN ISNULL(S.Constitution, 10)
        WHEN 'INT' THEN ISNULL(S.Intelligence, 10) WHEN 'WIS' THEN ISNULL(S.Wisdom, 10) ELSE ISNULL(S.Charisma, 10) END - 10) / 2.0) AS int),
    ISNULL(S.Level, 1),
    CASE WHEN @kind = 2 AND EXISTS (SELECT 1 FROM DndDb.dbo.CharacterBuild AS B
        JOIN DndDb.dbo.RulesEntry AS E ON E.RulesVersion = B.RulesVersion AND E.Kind = 'class' AND E.EntryKey = B.ClassKey
        WHERE B.CharacterId = R.CharacterId AND JSON_QUERY(E.DataJson, '$.saves') LIKE @save) THEN 1 ELSE 0 END
FROM DndDb.dbo.RollResult AS R
JOIN DndDb.dbo.PlayerCharacterName AS P ON R.CharacterId = P.Id
LEFT JOIN DndDb.dbo.CharacterSheet AS S ON S.CharacterId = P.Id
WHERE R.RequestId = @q AND (@dm = 1 OR P.UserId = @u)
ORDER BY P.CharacterName", conn))
            {
                cmd.Parameters.Add("@ab", SqlDbType.Char).Value = q.Ability;
                cmd.Parameters.Add("@kind", SqlDbType.Int).Value = q.Kind;
                cmd.Parameters.Add("@save", SqlDbType.NVarChar).Value = "%\"" + q.Ability.ToLowerInvariant() + "\"%";
                cmd.Parameters.Add("@q", SqlDbType.Int).Value = q.Id;
                cmd.Parameters.Add("@dm", SqlDbType.Bit).Value = forDm;
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = userId;
                using var r = cmd.ExecuteReader();
                while (r.Read())
                {
                    int? total = r.IsDBNull(2) ? null : r.GetInt32(2);
                    var level = r.GetInt32(4);
                    var bonus = r.GetInt32(3) + (r.GetInt32(5) == 1 ? 2 + (Math.Clamp(level, 1, 20) - 1) / 4 : 0);
                    q.Results.Add(new RollResultState { CharacterId = r.GetInt32(0), Name = r.GetString(1), Total = total, Passed = forDm && total != null ? total >= dc : null, Bonus = bonus });
                }
            }
            return forDm || q.Results.Count > 0 ? q : null;
        }

        // ---------- items and coins ----------

        /// <summary>
        /// Uses an item a character holds: one charge if it has charges, otherwise one of a consumable (gone when none are
        /// left). An item that heals adds the rolled HP.
        /// </summary>
        public string? UseItem(UseItemRequest req)
        {
            if (req.Amount < 0 || req.Amount > 999) return "That's too much healing";
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                if (!AttendingLive(conn, tx, req.SessionId, req.CharacterId)) return "That character isn't in this live session";
                string itemName; int? charges, category; int quantity, effect;
                using (var cmd = new SqlCommand(@"SELECT " + PlayerItemName + @", I.Charges, I.Quantity, I.Category, I.UseEffect FROM DndDb.dbo.Inventory AS I WITH (UPDLOCK, HOLDLOCK)
JOIN DndDb.dbo.CampaignSession AS S ON S.CampaignId = I.CampaignId
WHERE I.Id = @i AND I.PlayerId = @c AND S.Id = @s AND I.IsLibrary = 0", conn, tx))
                {
                    cmd.Parameters.Add("@i", SqlDbType.Int).Value = req.ItemId;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CharacterId;
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    using var r = cmd.ExecuteReader();
                    if (!r.Read()) return "They aren't holding that item";
                    itemName = r.GetString(0); charges = r.IsDBNull(1) ? null : r.GetInt32(1); quantity = r.GetInt32(2);
                    category = r.IsDBNull(3) ? null : r.GetByte(3); effect = r.GetByte(4);
                }
                var used = "";
                if (charges != null)
                {
                    if (charges <= 0) return "It has no charges left";
                    using var cmd = new SqlCommand("UPDATE DndDb.dbo.Inventory SET Charges = Charges - 1, UpdateTime = @t WHERE Id = @i", conn, tx);
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NowSeconds();
                    cmd.Parameters.Add("@i", SqlDbType.Int).Value = req.ItemId;
                    cmd.ExecuteNonQuery();
                    used = $" ({charges - 1} charge{(charges - 1 == 1 ? "" : "s")} left)";
                }
                else if (category == 4)
                {
                    using var cmd = new SqlCommand(quantity > 1
                        ? "UPDATE DndDb.dbo.Inventory SET Quantity = Quantity - 1, UpdateTime = @t WHERE Id = @i"
                        : "DELETE FROM DndDb.dbo.InventoryItemSection WHERE ItemId = @i; DELETE FROM DndDb.dbo.Inventory WHERE Id = @i;", conn, tx);
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NowSeconds();
                    cmd.Parameters.Add("@i", SqlDbType.Int).Value = req.ItemId;
                    cmd.ExecuteNonQuery();
                    used = quantity > 1 ? $" ({quantity - 1} left)" : "";
                }
                else return "That item isn't used up, so there's nothing to use";

                var name = CharacterName(conn, tx, req.CharacterId);
                var healed = "";
                if (effect == 1 && req.Amount > 0)
                {
                    EnsureSheet(conn, tx, req.CharacterId);
                    int hp, max, temp;
                    using (var cmd = new SqlCommand("SELECT CurrentHp, MaxHp, TempHp FROM DndDb.dbo.CharacterSheet WITH (UPDLOCK) WHERE CharacterId = @c", conn, tx))
                    {
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CharacterId;
                        using var r = cmd.ExecuteReader();
                        r.Read(); hp = r.GetInt32(0); max = r.GetInt32(1); temp = r.GetInt32(2);
                    }
                    hp = max > 0 ? Math.Min(max, hp + req.Amount) : hp + req.Amount;
                    SaveHp(conn, tx, req.CharacterId, hp, temp);
                    ResetDeathSaves(conn, tx, req.SessionId, req.CharacterId);
                    healed = $" and healed {req.Amount} → {hp}/{max}";
                }
                var now = NowMs();
                AddEvent(conn, tx, req.SessionId, SessionEventKind.Item, req.CharacterId, req.UserId, null, $"{name} used the {itemName}{healed}{used}.", false, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't use the item";
            }
        }

        /// <summary>After a player gives an item to someone at a live session: the receiver gets a pop-up and it's logged. Best effort.</summary>
        public void NotifyGift(int itemId, string giverName, int giverUserId)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                int sessionId, characterId; string itemName, receiverName;
                using (var cmd = new SqlCommand(@"SELECT S.Id, I.PlayerId, " + PlayerItemName + @", P.CharacterName
FROM DndDb.dbo.Inventory AS I
JOIN DndDb.dbo.PlayerCharacterName AS P ON I.PlayerId = P.Id
JOIN DndDb.dbo.CampaignSession AS S ON S.CampaignId = I.CampaignId AND S.Status = 1
JOIN DndDb.dbo.SessionAttendee AS A ON A.SessionId = S.Id AND A.CharacterId = I.PlayerId
WHERE I.Id = @i", conn, tx))
                {
                    cmd.Parameters.Add("@i", SqlDbType.Int).Value = itemId;
                    using var r = cmd.ExecuteReader();
                    if (!r.Read()) return;
                    sessionId = r.GetInt32(0); characterId = r.GetInt32(1); itemName = r.GetString(2); receiverName = r.GetString(3);
                }
                var now = NowMs();
                Notify(conn, tx, sessionId, characterId, "You received: " + itemName, $"From {giverName}. It's in your items now.", now, NoticeKind.ItemReceived);
                AddEvent(conn, tx, sessionId, SessionEventKind.Item, characterId, giverUserId, null, $"{giverName} gave the {itemName} to {receiverName}.", true, now);
                Touch(conn, tx, sessionId, now);
                tx.Commit();
            }
            catch (Exception ex)
            {
                DbSettings.LogSkipped(ex);
                // The item has moved either way.
            }
        }

        /// <summary>The name of the character holding an item, if any.</summary>
        public string? HolderName(int itemId)
        {
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand("SELECT P.CharacterName FROM DndDb.dbo.Inventory AS I JOIN DndDb.dbo.PlayerCharacterName AS P ON I.PlayerId = P.Id WHERE I.Id = @i", conn);
                cmd.Parameters.Add("@i", SqlDbType.Int).Value = itemId;
                return cmd.ExecuteScalar() as string;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>
        /// Coins from the GM: split evenly between the chosen characters, and/or into the party fund. Anything that doesn't
        /// split evenly goes to the party fund if it's chosen, otherwise to the first character.
        /// </summary>
        public string? GiveCoins(GiveCoinsRequest req)
        {
            if (req.Gold < 1 || req.Gold > 1_000_000) return "Give between 1 and 1,000,000 gp";
            var ids = req.CharacterIds.Distinct().ToList();
            if (ids.Count == 0 && !req.ToPartyFund) return "Choose who gets the coins";
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                if (!SessionLive(conn, tx, req.SessionId)) return "This session isn't live";
                foreach (var id in ids) if (!AttendingLive(conn, tx, req.SessionId, id)) return "Everyone you give coins to must be at the table";
                if (req.FromEncounterId != null && !ClearEncounterGold(conn, tx, req.SessionId, req.FromEncounterId.Value)) return "That fight's gold has already been given out";
                var each = ids.Count > 0 ? req.Gold / ids.Count : 0;
                var left = req.Gold - each * ids.Count;
                var toFund = req.ToPartyFund ? left : 0;
                var now = NowMs();
                var names = new List<string>();
                for (int i = 0; i < ids.Count; i++)
                {
                    var amount = each + (!req.ToPartyFund && i == 0 ? left : 0);
                    names.Add(CharacterName(conn, tx, ids[i]));
                    if (amount <= 0) continue;
                    EnsureSheet(conn, tx, ids[i]);
                    using (var cmd = new SqlCommand(@"UPDATE DndDb.dbo.CharacterSheet SET Gold = Gold + @g, UpdateTime = @t WHERE CharacterId = @c;
UPDATE DndDb.dbo.PlayerCharacterName SET UpdateTime = @t WHERE Id = @c;", conn, tx))
                    {
                        cmd.Parameters.Add("@g", SqlDbType.Int).Value = amount;
                        cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NextSheetTime(conn, tx, ids[i]);
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = ids[i];
                        cmd.ExecuteNonQuery();
                    }
                    Notify(conn, tx, req.SessionId, ids[i], $"You received {amount} gp", "It's on your character sheet.", now, NoticeKind.Coins);
                }
                if (toFund > 0)
                {
                    using var cmd = new SqlCommand(@"DECLARE @c int = (SELECT CampaignId FROM DndDb.dbo.CampaignSession WHERE Id = @s);
UPDATE DndDb.dbo.PartyFund WITH (UPDLOCK, HOLDLOCK) SET Gold = Gold + @g WHERE CampaignId = @c;
IF @@ROWCOUNT = 0 INSERT INTO DndDb.dbo.PartyFund (CampaignId, Gold) VALUES (@c, @g);", conn, tx);
                    cmd.Parameters.Add("@g", SqlDbType.Int).Value = toFund;
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    cmd.ExecuteNonQuery();
                }
                var text = ids.Count == 0 ? $"{req.Gold} gp went into the party fund."
                    : ids.Count == 1 ? $"{names[0]} received {req.Gold - toFund} gp{(toFund > 0 ? $" ({toFund} gp to the party fund)" : "")}."
                    : $"{req.Gold} gp split between {string.Join(", ", names)} ({each} gp each{(left > 0 ? (req.ToPartyFund ? $", {left} gp to the party fund" : $", {left} gp extra to {names[0]}") : "")}).";
                AddEvent(conn, tx, req.SessionId, SessionEventKind.Item, null, req.UserId, req.Gold, text, true, now); // Amount: gp, for the session history
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't give the coins";
            }
        }

        /// <summary>Clears a finished fight's waiting gold. False if it isn't this session's, or was already cleared.</summary>
        static bool ClearEncounterGold(SqlConnection conn, SqlTransaction tx, int sessionId, int encounterId)
        {
            using var cmd = new SqlCommand("UPDATE DndDb.dbo.Encounter SET LootGold = NULL WHERE Id = @e AND SessionId = @s AND Status = 3 AND LootGold > 0", conn, tx);
            cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId;
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            return cmd.ExecuteNonQuery() == 1;
        }

        public string? SkipEncounterGold(SkipEncounterGoldRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                if (!SessionLive(conn, tx, req.SessionId)) return "This session isn't live";
                if (!ClearEncounterGold(conn, tx, req.SessionId, req.EncounterId)) return "That fight's gold has already been given out";
                Touch(conn, tx, req.SessionId, NowMs());
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't skip the gold";
            }
        }

        // ---------- the recap ----------

        /// <summary>Adds the session's times, its fights and what was handed out, for the recap screen.</summary>
        public void FillRecap(int sessionId, EndSessionResponse response)
        {
            try
            {
                using var conn = Open();
                using (var cmd = new SqlCommand("SELECT StartedTime, ISNULL(EndedTime, 0) FROM DndDb.dbo.CampaignSession WHERE Id = @s", conn))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                    using var r = cmd.ExecuteReader();
                    if (r.Read()) { response.StartedTime = r.GetInt64(0); response.EndedTime = r.GetInt64(1); }
                }
                using (var cmd = new SqlCommand(@"SELECT E.Id, P.Name, E.Round,
    (SELECT COUNT(*) FROM DndDb.dbo.Combatant WHERE EncounterId = E.Id AND Kind = 1 AND Removed = 0),
    (SELECT COUNT(*) FROM DndDb.dbo.Combatant WHERE EncounterId = E.Id AND Kind = 1 AND Removed = 0 AND (Hp <= 0 OR Fate IS NOT NULL))
FROM DndDb.dbo.Encounter AS E LEFT JOIN DndDb.dbo.PreparedEncounter AS P ON E.PreparedEncounterId = P.Id
WHERE E.SessionId = @s ORDER BY E.Id", conn))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                    using var r = cmd.ExecuteReader();
                    var n = 0;
                    while (r.Read())
                    {
                        n++;
                        int monsters = r.GetInt32(3), beaten = r.GetInt32(4);
                        response.Fights.Add(new RecapFight
                        {
                            Name = r.IsDBNull(1) ? $"Fight {n}" : r.GetString(1), Rounds = r.GetInt32(2),
                            Summary = monsters == 0 ? "No monsters" : $"{beaten} of {monsters} {(monsters == 1 ? "monster" : "monsters")} defeated"
                        });
                    }
                }
                using (var cmd = new SqlCommand("SELECT Text FROM DndDb.dbo.SessionEvent WHERE SessionId = @s AND Kind = 3 AND InRecap = 1 ORDER BY Id", conn))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                    using var r = cmd.ExecuteReader();
                    while (r.Read()) response.Loot.Add(r.GetString(0));
                }
            }
            catch (Exception ex)
            {
                DbSettings.LogSkipped(ex);
                // The recap text is enough on its own.
            }
        }
    }
}
