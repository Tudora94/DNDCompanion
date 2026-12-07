using DndServer.Session.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    /// <summary>
    /// Combat inside a live session: monsters, initiative, turn order and monster HP and conditions.
    /// Characters in a fight keep their HP and conditions on their sheet (changed through AdjustHp / SetCondition).
    /// </summary>
    public partial class SessionSql
    {
        static readonly Random Dice = new Random();
        static int D20() { lock (Dice) return Dice.Next(1, 21); }
        static int Modifier(int score) => (int)Math.Floor((score - 10) / 2.0);

        /// <summary>"Healthy", "Bloodied" (half HP or less) or "Down".</summary>
        public static string HpStatus(int hp, int max) => hp <= 0 ? "Down" : max > 0 && hp * 2 <= max ? "Bloodied" : "Healthy";

        // ---------- reading ----------

        /// <summary>The session's active fight, or null. Players get monster HP and AC as 0, with only the status word.</summary>
        static EncounterState? ReadEncounter(SqlConnection conn, int sessionId, bool forDm)
        {
            EncounterState? e = null;
            using (var cmd = new SqlCommand("SELECT Id, Status, Round, CurrentCombatantId FROM DndDb.dbo.Encounter WHERE SessionId = @s AND Status IN (1, 2)", conn))
            {
                cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                using var r = cmd.ExecuteReader();
                if (r.Read()) e = new EncounterState { Id = r.GetInt32(0), Status = r.GetByte(1), Round = r.GetInt32(2), CurrentCombatantId = r.IsDBNull(3) ? null : r.GetInt32(3) };
            }
            if (e == null) return null;
            using (var cmd = new SqlCommand(@"SELECT C.Id, C.Kind, C.CharacterId, C.Name, C.Initiative, C.InitiativeBonus,
    CASE WHEN C.Kind = 0 THEN ISNULL(S.CurrentHp, 0) ELSE C.Hp END,
    CASE WHEN C.Kind = 0 THEN ISNULL(S.MaxHp, 0) ELSE C.MaxHp END,
    CASE WHEN C.Kind = 0 THEN ISNULL(S.TempHp, 0) ELSE C.TempHp END,
    CASE WHEN C.Kind = 0 THEN ISNULL(S.ArmorClass, 10) ELSE C.ArmorClass END,
    CASE WHEN C.Kind = 0 THEN ISNULL(S.Conditions, '') ELSE C.Conditions END,
    C.RealName, C.NpcId, C.Fate, ISNULL(A.DeathSuccesses, 0), ISNULL(A.DeathFailures, 0),
    CASE WHEN C.MonsterId IS NOT NULL THEN M.Abilities WHEN N.StatMonsterId IS NOT NULL THEN NM.Abilities END
FROM DndDb.dbo.Combatant AS C LEFT JOIN DndDb.dbo.CharacterSheet AS S ON C.CharacterId = S.CharacterId
LEFT JOIN DndDb.dbo.SessionAttendee AS A ON A.CharacterId = C.CharacterId AND A.SessionId = @s
LEFT JOIN DndDb.dbo.Monster AS M ON C.MonsterId = M.Id
LEFT JOIN DndDb.dbo.Npc AS N ON C.NpcId = N.Id
LEFT JOIN DndDb.dbo.Monster AS NM ON N.StatMonsterId = NM.Id
WHERE C.EncounterId = @e AND C.Removed = 0
ORDER BY CASE WHEN @fighting = 1 THEN C.SortOrder ELSE C.JoinedOrder END, C.Id", conn))
            {
                cmd.Parameters.Add("@e", SqlDbType.Int).Value = e.Id;
                cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                cmd.Parameters.Add("@fighting", SqlDbType.Bit).Value = e.Status == EncounterStatus.Fighting;
                using var r = cmd.ExecuteReader();
                while (r.Read())
                {
                    var kind = r.GetByte(1);
                    int hp = r.GetInt32(6), max = r.GetInt32(7);
                    var hide = kind == CombatantKind.Monster && !forDm;
                    e.Combatants.Add(new CombatantState
                    {
                        Id = r.GetInt32(0), Kind = kind, CharacterId = r.IsDBNull(2) ? null : r.GetInt32(2), Name = r.GetString(3),
                        Initiative = r.IsDBNull(4) ? null : r.GetInt32(4), InitiativeBonus = r.GetInt32(5),
                        Hp = hide ? 0 : hp, MaxHp = hide ? 0 : max, TempHp = hide ? 0 : r.GetInt32(8), ArmorClass = hide ? 0 : r.GetInt32(9),
                        HpStatus = HpStatus(hp, max), Conditions = CharacterSheetSql.SplitConditions(r.GetString(10)),
                        RealName = forDm && !r.IsDBNull(11) ? r.GetString(11) : null,
                        NpcId = forDm && !r.IsDBNull(12) ? r.GetInt32(12) : null,
                        Fate = r.IsDBNull(13) ? null : r.GetByte(13),
                        DeathSuccesses = kind == CombatantKind.Character ? r.GetByte(14) : 0,
                        DeathFailures = kind == CombatantKind.Character ? r.GetByte(15) : 0,
                        Abilities = forDm && !r.IsDBNull(16) && r.GetString(16).Length > 0 ? r.GetString(16) : null
                    });
                }
            }
            var byId = e.Combatants.ToDictionary(c => c.Id);
            using (var cmd = new SqlCommand(@"SELECT X.CombatantId, X.Condition, X.RoundsLeft FROM DndDb.dbo.CombatCondition AS X
JOIN DndDb.dbo.Combatant AS C ON X.CombatantId = C.Id WHERE C.EncounterId = @e", conn))
            {
                cmd.Parameters.Add("@e", SqlDbType.Int).Value = e.Id;
                using var r = cmd.ExecuteReader();
                while (r.Read()) if (byId.TryGetValue(r.GetInt32(0), out var c)) c.ConditionRounds[r.GetString(1)] = r.GetInt32(2);
            }
            if (forDm)
            {
                // The stat block's attacks, from the GM's monster or the NPC's stat block, so they can be rolled.
                using var cmd = new SqlCommand(@"SELECT C.Id, A.Name, A.ToHit, A.Damage FROM DndDb.dbo.Combatant AS C
LEFT JOIN DndDb.dbo.Npc AS N ON C.NpcId = N.Id
JOIN DndDb.dbo.MonsterAttack AS A ON A.MonsterId = COALESCE(C.MonsterId, N.StatMonsterId)
WHERE C.EncounterId = @e AND C.Removed = 0 ORDER BY C.Id, A.SortOrder, A.Id", conn);
                cmd.Parameters.Add("@e", SqlDbType.Int).Value = e.Id;
                using var r = cmd.ExecuteReader();
                while (r.Read())
                    if (byId.TryGetValue(r.GetInt32(0), out var c))
                        c.Attacks.Add(new CombatAttack { Name = r.GetString(1), ToHit = r.IsDBNull(2) ? null : r.GetInt32(2), Damage = r.GetString(3) });
            }
            return e;
        }

        /// <summary>For permission checks: the combatant's session, kind, character (if any) and fight status. Null if unknown.</summary>
        public (int sessionId, int kind, int? characterId, int encounterStatus)? GetCombatant(int combatantId)
        {
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand(@"SELECT E.SessionId, C.Kind, C.CharacterId, E.Status FROM DndDb.dbo.Combatant AS C
JOIN DndDb.dbo.Encounter AS E ON C.EncounterId = E.Id WHERE C.Id = @c", conn);
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = combatantId;
                using var r = cmd.ExecuteReader();
                return r.Read() ? (r.GetInt32(0), r.GetByte(1), r.IsDBNull(2) ? null : r.GetInt32(2), r.GetByte(3)) : null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        // ---------- writing ----------

        /// <summary>Starts a fight with everyone at the table plus the given monsters (whose initiative is rolled now).</summary>
        public string? StartEncounter(StartEncounterRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction(IsolationLevel.Serializable);
                if (!SessionLive(conn, tx, req.SessionId)) return "This session isn't live";
                if (ActiveEncounterId(conn, tx, req.SessionId) != null) return "A fight is already under way";
                var monsters = req.Monsters;
                var campaignId = CampaignOfSession(conn, tx, req.SessionId);
                Prep.Models.PreparedEncounter? prepared = null;
                if (req.PreparedEncounterId != null)
                {
                    prepared = PrepSql.LoadOne(conn, tx, campaignId, req.PreparedEncounterId.Value);
                    if (prepared == null) return "That prepared encounter isn't in this campaign";
                    monsters = prepared.Monsters.Concat(req.Monsters).ToList();
                    using var bump = new SqlCommand("UPDATE DndDb.dbo.PreparedEncounter SET TimesRun = TimesRun + 1 WHERE Id = @p", conn, tx);
                    bump.Parameters.Add("@p", SqlDbType.Int).Value = prepared.Id;
                    bump.ExecuteNonQuery();
                }
                var now = NowMs();
                int encounterId;
                // The prepared gold is copied onto the fight: it waits in the Loot tab once the fight ends (#222).
                using (var cmd = new SqlCommand(@"INSERT INTO DndDb.dbo.Encounter (SessionId, Status, Round, StartedTime, PreparedEncounterId, LootGold) OUTPUT INSERTED.Id VALUES (@s, 1, 1, @now, @p, @gold)", conn, tx))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    cmd.Parameters.Add("@now", SqlDbType.BigInt).Value = now;
                    cmd.Parameters.Add("@p", SqlDbType.Int).Value = (object?)prepared?.Id ?? DBNull.Value;
                    cmd.Parameters.Add("@gold", SqlDbType.Int).Value = prepared != null && prepared.LootGold > 0 ? prepared.LootGold : DBNull.Value;
                    encounterId = Convert.ToInt32(cmd.ExecuteScalar());
                }
                using (var cmd = new SqlCommand(@"INSERT INTO DndDb.dbo.Combatant (EncounterId, Kind, CharacterId, Name, InitiativeBonus, JoinedOrder)
SELECT @e, 0, P.Id, P.CharacterName, FLOOR((ISNULL(S.Dexterity, 10) - 10) / 2.0), ROW_NUMBER() OVER (ORDER BY P.CharacterName)
FROM DndDb.dbo.SessionAttendee AS A JOIN DndDb.dbo.PlayerCharacterName AS P ON A.CharacterId = P.Id
LEFT JOIN DndDb.dbo.CharacterSheet AS S ON S.CharacterId = P.Id
WHERE A.SessionId = @s", conn, tx))
                {
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId;
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    cmd.ExecuteNonQuery();
                }
                AddEvent(conn, tx, req.SessionId, SessionEventKind.General, null, req.UserId, null,
                    prepared != null ? $"Combat started: {prepared.Name}. Roll initiative!" : "Combat started. Roll initiative!", false, now);
                InsertMonsters(conn, tx, req.SessionId, campaignId, encounterId, req.UserId, monsters, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't start combat";
            }
        }

        /// <summary>Adds monsters to the active fight. Mid-fight they slot into the order without changing whose turn it is.</summary>
        public string? AddMonsters(AddMonstersRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction(IsolationLevel.Serializable);
                var encounterId = ActiveEncounterId(conn, tx, req.SessionId);
                if (encounterId == null) return "There's no fight under way";
                var now = NowMs();
                InsertMonsters(conn, tx, req.SessionId, CampaignOfSession(conn, tx, req.SessionId), encounterId.Value, req.UserId, req.Monsters, now);
                if (EncounterStatusOf(conn, tx, encounterId.Value) == EncounterStatus.Fighting) Resort(conn, tx, encounterId.Value);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't add the monsters";
            }
        }

        public string? SetInitiative(SetInitiativeRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction(IsolationLevel.Serializable);
                var encounterId = ActiveEncounterId(conn, tx, req.SessionId);
                if (encounterId == null) return "There's no fight under way";
                string? name;
                using (var cmd = new SqlCommand(@"UPDATE DndDb.dbo.Combatant SET Initiative = @i OUTPUT INSERTED.Name WHERE Id = @c AND EncounterId = @e", conn, tx))
                {
                    cmd.Parameters.Add("@i", SqlDbType.Int).Value = req.Initiative;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CombatantId;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    name = cmd.ExecuteScalar() as string;
                }
                if (name == null) return "That combatant isn't in this fight";
                if (EncounterStatusOf(conn, tx, encounterId.Value) == EncounterStatus.Fighting) Resort(conn, tx, encounterId.Value);
                var now = NowMs();
                AddEvent(conn, tx, req.SessionId, SessionEventKind.General, null, req.UserId, null, $"{name} rolled {req.Initiative} for initiative.", false, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't set initiative";
            }
        }

        /// <summary>
        /// Rolls for any monster still without initiative, optionally rolls monsters' HP from their HP dice, sorts the order
        /// and starts round 1. Players who haven't rolled go last; the GM can still type their roll in.
        /// </summary>
        public string? BeginCombat(BeginCombatRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction(IsolationLevel.Serializable);
                var encounterId = ActiveEncounterId(conn, tx, req.SessionId);
                if (encounterId == null) return "There's no fight under way";
                if (EncounterStatusOf(conn, tx, encounterId.Value) != EncounterStatus.Rolling) return "Combat has already begun";
                var now = NowMs();
                var missing = new List<(int id, string name, int bonus)>();
                using (var cmd = new SqlCommand("SELECT Id, Name, InitiativeBonus FROM DndDb.dbo.Combatant WHERE EncounterId = @e AND Initiative IS NULL AND Kind = 1 AND Removed = 0", conn, tx))
                {
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    using var r = cmd.ExecuteReader();
                    while (r.Read()) missing.Add((r.GetInt32(0), r.GetString(1), r.GetInt32(2)));
                }
                foreach (var (id, name, bonus) in missing)
                {
                    var roll = D20() + bonus;
                    using var cmd = new SqlCommand("UPDATE DndDb.dbo.Combatant SET Initiative = @i WHERE Id = @c", conn, tx);
                    cmd.Parameters.Add("@i", SqlDbType.Int).Value = roll;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = id;
                    cmd.ExecuteNonQuery();
                    AddEvent(conn, tx, req.SessionId, SessionEventKind.General, null, req.UserId, null, $"{name} was rolled for: {roll}.", false, now);
                }
                if (req.RollHp) RollMonsterHp(conn, tx, encounterId.Value);
                Resort(conn, tx, encounterId.Value);
                var order = Order(conn, tx, encounterId.Value);
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.Encounter SET Status = 2, Round = 1, CurrentCombatantId = @c WHERE Id = @e", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = order[0].id;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    cmd.ExecuteNonQuery();
                }
                AddEvent(conn, tx, req.SessionId, SessionEventKind.General, null, req.UserId, null,
                    "Turn order: " + string.Join(", ", order.Select(o => $"{o.name} {(o.initiative?.ToString() ?? "(goes last)")}")) + ".", false, now);
                AddEvent(conn, tx, req.SessionId, SessionEventKind.General, null, req.UserId, null, $"{order[0].name}'s turn.", false, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't begin combat";
            }
        }

        /// <summary>Moves to the next combatant, skipping defeated monsters; wrapping round starts the next round.</summary>
        public string? NextTurn(SimpleSessionRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction(IsolationLevel.Serializable);
                var encounterId = ActiveEncounterId(conn, tx, req.SessionId);
                if (encounterId == null) return "There's no fight under way";
                int round, current;
                using (var cmd = new SqlCommand("SELECT Status, Round, ISNULL(CurrentCombatantId, 0) FROM DndDb.dbo.Encounter WITH (UPDLOCK) WHERE Id = @e", conn, tx))
                {
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    using var r = cmd.ExecuteReader();
                    r.Read();
                    if (r.GetByte(0) != EncounterStatus.Fighting) return "Combat hasn't begun yet";
                    round = r.GetInt32(1); current = r.GetInt32(2);
                }
                var now = NowMs();
                // Timed conditions count down at the end of the turn that's ending.
                if (current > 0) CountDownConditions(conn, tx, req.SessionId, req.UserId, current, now);
                var order = Order(conn, tx, encounterId.Value);
                if (order.Count == 0) return "Nobody is left in the fight";
                var i = Math.Max(0, order.FindIndex(o => o.id == current));
                if (order.FindIndex(o => o.id == current) < 0) i = -1;
                for (int step = 0; step < order.Count; step++)
                {
                    i++;
                    if (i >= order.Count)
                    {
                        i = 0; round++;
                        using var bump = new SqlCommand("UPDATE DndDb.dbo.Encounter SET Round = @r WHERE Id = @e", conn, tx);
                        bump.Parameters.Add("@r", SqlDbType.Int).Value = round;
                        bump.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                        bump.ExecuteNonQuery();
                        AddEvent(conn, tx, req.SessionId, SessionEventKind.General, null, req.UserId, null, $"Round {round} begins.", false, now);
                    }
                    if (!IsOut(order[i])) break; // defeated monsters lose their turns
                }
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.Encounter SET CurrentCombatantId = @c WHERE Id = @e", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = order[i].id;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    cmd.ExecuteNonQuery();
                }
                AddEvent(conn, tx, req.SessionId, SessionEventKind.General, null, req.UserId, null, $"{order[i].name}'s turn.", false, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't move to the next turn";
            }
        }

        public string? AdjustMonsterHp(AdjustMonsterHpRequest req)
        {
            if (req.Delta == 0) return null;
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                var encounterId = ActiveEncounterId(conn, tx, req.SessionId);
                if (encounterId == null) return "There's no fight under way";
                string name; int hp, max, temp;
                using (var cmd = new SqlCommand(@"SELECT Name, Hp, MaxHp, TempHp FROM DndDb.dbo.Combatant WITH (UPDLOCK, HOLDLOCK)
WHERE Id = @c AND EncounterId = @e AND Kind = 1", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CombatantId;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    using var r = cmd.ExecuteReader();
                    if (!r.Read()) return "That monster isn't in this fight";
                    name = r.GetString(0); hp = r.GetInt32(1); max = r.GetInt32(2); temp = r.GetInt32(3);
                }
                var before = SnapCombatant(conn, tx, req.CombatantId);
                var wasUp = hp > 0;
                var left = req.Delta;
                if (left < 0 && temp > 0) { var absorbed = Math.Min(temp, -left); temp -= absorbed; left += absorbed; }
                hp = Math.Max(0, Math.Min(max, hp + left));
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.Combatant SET Hp = @hp, TempHp = @temp WHERE Id = @c", conn, tx))
                {
                    cmd.Parameters.Add("@hp", SqlDbType.Int).Value = hp;
                    cmd.Parameters.Add("@temp", SqlDbType.Int).Value = temp;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CombatantId;
                    cmd.ExecuteNonQuery();
                }
                var now = NowMs();
                string Line(int net) => $"{name} {(net < 0 ? $"took {-net} damage" : $"healed {net}")} → {hp}/{max}";
                var eventId = LogHpChange(conn, tx, req.SessionId, null, req.CombatantId, req.UserId, req.Delta, now, wasUp, hp,
                    Line, $"{name} was defeated.", ToJson(new List<Snap> { before }));
                if (eventId != null) Offer(eventId.Value, wasUp && hp == 0 ? $"{name} is defeated" : Line(MergedAmount(conn, tx, eventId.Value)));
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't change the monster's HP";
            }
        }

        public string? SetMonsterCondition(SetMonsterConditionRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                var encounterId = ActiveEncounterId(conn, tx, req.SessionId);
                if (encounterId == null) return "There's no fight under way";
                string name, stored;
                using (var cmd = new SqlCommand("SELECT Name, Conditions FROM DndDb.dbo.Combatant WITH (UPDLOCK, HOLDLOCK) WHERE Id = @c AND EncounterId = @e AND Kind = 1", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CombatantId;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                    using var r = cmd.ExecuteReader();
                    if (!r.Read()) return "That monster isn't in this fight";
                    name = r.GetString(0); stored = r.GetString(1);
                }
                var before = SnapCombatant(conn, tx, req.CombatantId);
                var conditions = CharacterSheetSql.SplitConditions(stored);
                var condition = req.Condition.Trim();
                var has = conditions.Contains(condition, StringComparer.OrdinalIgnoreCase);
                if (has == req.On && !req.On) return null;
                if (has != req.On) conditions = req.On ? conditions.Append(condition).ToList() : conditions.Where(c => !c.Equals(condition, StringComparison.OrdinalIgnoreCase)).ToList();
                var joined = CharacterSheetSql.JoinConditions(conditions);
                if (joined.Length > 500) return "Too many conditions";
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.Combatant SET Conditions = @v WHERE Id = @c", conn, tx))
                {
                    cmd.Parameters.Add("@v", SqlDbType.NVarChar).Value = joined;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CombatantId;
                    cmd.ExecuteNonQuery();
                }
                if (req.On && req.Rounds > 0) SetTimer(conn, tx, req.CombatantId, condition, req.Rounds);
                else ClearTimer(conn, tx, req.CombatantId, condition);
                var now = NowMs();
                var text = req.On ? $"{name} is now {condition.ToLowerInvariant()}{RoundsText(req.Rounds)}." : $"{name} is no longer {condition.ToLowerInvariant()}.";
                var eventId = AddEvent(conn, tx, req.SessionId, SessionEventKind.Condition, null, req.UserId, null, text, false, now, req.CombatantId, ToJson(new List<Snap> { before }));
                Offer(eventId, text.TrimEnd('.'));
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't change the condition";
            }
        }

        public string? EndCombat(SimpleSessionRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                var now = NowMs();
                if (!FinishEncounter(conn, tx, req.SessionId, req.UserId, now)) return "There's no fight under way";
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't end combat";
            }
        }

        // ---------- helpers ----------

        /// <summary>Ends the active fight, if any, logging a summary for the recap. Returns false if there wasn't one.</summary>
        static bool FinishEncounter(SqlConnection conn, SqlTransaction tx, int sessionId, int userId, long now)
        {
            var encounterId = ActiveEncounterId(conn, tx, sessionId);
            if (encounterId == null) return false;
            int round, status; string? place;
            using (var cmd = new SqlCommand(@"SELECT E.Round, E.Status, P.Name FROM DndDb.dbo.Encounter AS E
LEFT JOIN DndDb.dbo.PreparedEncounter AS P ON E.PreparedEncounterId = P.Id WHERE E.Id = @e", conn, tx))
            {
                cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                using var r = cmd.ExecuteReader();
                r.Read(); round = r.GetInt32(0); status = r.GetByte(1); place = r.IsDBNull(2) ? null : r.GetString(2);
            }
            var defeated = new List<string>();
            using (var cmd = new SqlCommand("SELECT Name FROM DndDb.dbo.Combatant WHERE EncounterId = @e AND Kind = 1 AND Hp <= 0 AND Fate IS NULL AND Removed = 0 ORDER BY SortOrder", conn, tx))
            {
                cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                using var r = cmd.ExecuteReader();
                while (r.Read()) defeated.Add(r.GetString(0));
            }
            // NPCs keep the HP they end the fight on.
            using (var cmd = new SqlCommand(@"UPDATE N SET CurrentHp = CASE WHEN C.Hp < 0 THEN 0 WHEN C.Hp > N.MaxHp THEN N.MaxHp ELSE C.Hp END, UpdateTime = @t
FROM DndDb.dbo.Npc AS N JOIN DndDb.dbo.Combatant AS C ON C.NpcId = N.Id WHERE C.EncounterId = @e", conn, tx))
            {
                cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = now / 1000;
                cmd.ExecuteNonQuery();
            }
            using (var cmd = new SqlCommand("DELETE X FROM DndDb.dbo.CombatCondition AS X JOIN DndDb.dbo.Combatant AS C ON X.CombatantId = C.Id WHERE C.EncounterId = @e", conn, tx))
            {
                cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                cmd.ExecuteNonQuery();
            }
            var rounds = status == EncounterStatus.Fighting ? round : 0;
            // Log the summary while the fight is still active, so it carries the final round.
            AddEvent(conn, tx, sessionId, SessionEventKind.General, null, userId, null, $"Combat ended after {rounds} round{(rounds == 1 ? "" : "s")}.", false, now);
            using (var cmd = new SqlCommand("UPDATE DndDb.dbo.Encounter SET Status = 3, EndedTime = @now WHERE Id = @e", conn, tx))
            {
                cmd.Parameters.Add("@now", SqlDbType.BigInt).Value = now;
                cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId.Value;
                cmd.ExecuteNonQuery();
            }
            AddEvent(conn, tx, sessionId, SessionEventKind.General, null, userId, null,
                (place != null ? $"Fought the {place} encounter for " : "Fought for ") + $"{rounds} round{(rounds == 1 ? "" : "s")}" + (defeated.Count > 0 ? $"; defeated {string.Join(", ", defeated)}." : "."), true, now);
            return true;
        }

        static int CampaignOfSession(SqlConnection conn, SqlTransaction tx, int sessionId)
        {
            using var cmd = new SqlCommand("SELECT CampaignId FROM DndDb.dbo.CampaignSession WHERE Id = @s", conn, tx);
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            return Convert.ToInt32(cmd.ExecuteScalar());
        }

        static bool SessionLive(SqlConnection conn, SqlTransaction tx, int sessionId)
        {
            using var cmd = new SqlCommand("SELECT 1 FROM DndDb.dbo.CampaignSession WHERE Id = @s AND Status = 1", conn, tx);
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            return cmd.ExecuteScalar() != null;
        }

        static int? ActiveEncounterId(SqlConnection conn, SqlTransaction tx, int sessionId)
        {
            using var cmd = new SqlCommand(@"SELECT E.Id FROM DndDb.dbo.Encounter AS E WITH (UPDLOCK)
JOIN DndDb.dbo.CampaignSession AS S ON E.SessionId = S.Id WHERE E.SessionId = @s AND E.Status IN (1, 2) AND S.Status = 1", conn, tx);
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            var v = cmd.ExecuteScalar();
            return v == null ? null : Convert.ToInt32(v);
        }

        static int EncounterStatusOf(SqlConnection conn, SqlTransaction tx, int encounterId)
        {
            using var cmd = new SqlCommand("SELECT Status FROM DndDb.dbo.Encounter WHERE Id = @e", conn, tx);
            cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId;
            return Convert.ToInt32(cmd.ExecuteScalar());
        }

        /// <summary>
        /// Adds monsters, rolling d20 + bonus for each. Several of the same kind are numbered ("Skeleton 1", "Skeleton 2"),
        /// carrying on from any already in the fight.
        /// </summary>
        static void InsertMonsters(SqlConnection conn, SqlTransaction tx, int sessionId, int campaignId, int encounterId, int userId, List<NewMonster> monsters, long now)
        {
            foreach (var original in monsters)
            {
                var m = ResolveMonster(conn, tx, campaignId, encounterId, userId, original);
                if (m == null) continue;
                // Players see the cover name (in the turn order and the log); the GM also gets the real one.
                var cover = string.IsNullOrWhiteSpace(m.ShownName) ? null : m.ShownName.Trim();
                var realBase = m.Name.Trim();
                var baseName = cover ?? realBase;
                int existing;
                using (var cmd = new SqlCommand("SELECT COUNT(*) FROM DndDb.dbo.Combatant WHERE EncounterId = @e AND Kind = 1 AND (Name = @n OR Name LIKE @like)", conn, tx))
                {
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId;
                    cmd.Parameters.Add("@n", SqlDbType.NVarChar).Value = baseName;
                    cmd.Parameters.Add("@like", SqlDbType.NVarChar).Value = baseName.Replace("[", "[[]").Replace("%", "[%]").Replace("_", "[_]") + " [0-9]%";
                    existing = Convert.ToInt32(cmd.ExecuteScalar());
                }
                // While initiative is being rolled the GM rolls for the monsters with "Roll for monsters";
                // a monster joining a fight already under way rolls straight away.
                var fighting = EncounterStatusOf(conn, tx, encounterId) == EncounterStatus.Fighting;
                for (int k = 1; k <= m.Count; k++)
                {
                    var numbered = !(m.Count == 1 && existing == 0);
                    var name = numbered ? $"{baseName} {existing + k}" : baseName;
                    var realName = cover == null ? null : numbered ? $"{realBase} {existing + k}" : realBase;
                    int? roll = fighting ? D20() + m.InitiativeBonus : null;
                    using var cmd = new SqlCommand(@"INSERT INTO DndDb.dbo.Combatant (EncounterId, Kind, Name, Initiative, InitiativeBonus, Hp, MaxHp, ArmorClass, JoinedOrder, RealName, NpcId, MonsterId, HpDice)
VALUES (@e, 1, @n, @i, @b, @hp, @max, @ac, (SELECT ISNULL(MAX(JoinedOrder), 0) + 1 FROM DndDb.dbo.Combatant WHERE EncounterId = @e), @real, @npc, @monster, @dice)", conn, tx);
                    cmd.Parameters.Add("@dice", SqlDbType.NVarChar).Value = string.IsNullOrWhiteSpace(m.HpDice) ? DBNull.Value : m.HpDice.Trim();
                    cmd.Parameters.Add("@real", SqlDbType.NVarChar).Value = (object?)realName ?? DBNull.Value;
                    cmd.Parameters.Add("@npc", SqlDbType.Int).Value = (object?)m.NpcId ?? DBNull.Value;
                    cmd.Parameters.Add("@monster", SqlDbType.Int).Value = (object?)m.MonsterId ?? DBNull.Value;
                    cmd.Parameters.Add("@max", SqlDbType.Int).Value = m.NpcId != null ? m.MaxHp : m.Hp;
                    cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId;
                    cmd.Parameters.Add("@n", SqlDbType.NVarChar).Value = name;
                    cmd.Parameters.Add("@i", SqlDbType.Int).Value = (object?)roll ?? DBNull.Value;
                    cmd.Parameters.Add("@b", SqlDbType.Int).Value = m.InitiativeBonus;
                    cmd.Parameters.Add("@hp", SqlDbType.Int).Value = m.Hp;
                    cmd.Parameters.Add("@ac", SqlDbType.Int).Value = m.ArmorClass;
                    cmd.ExecuteNonQuery();
                    AddEvent(conn, tx, sessionId, SessionEventKind.General, null, userId, null, roll != null ? $"{name} joined the fight (initiative {roll})." : $"{name} joined the fight.", false, now);
                }
            }
        }

        /// <summary>A monster to add with its stats filled in. NPCs and library monsters use their current stats; null skips it.</summary>
        sealed class ResolvedMonster : NewMonster
        {
            public int MaxHp { get; set; }
            public string? HpDice { get; set; }
        }

        /// <summary>
        /// Fills in an NPC's or library monster's current stats. An NPC must be in the campaign and not already
        /// in this fight; a library monster must be the GM's. Anything else is skipped.
        /// </summary>
        static ResolvedMonster? ResolveMonster(SqlConnection conn, SqlTransaction tx, int campaignId, int encounterId, int userId, NewMonster m)
        {
            if (m.NpcId != null)
            {
                using var cmd = new SqlCommand(@"SELECT Name, CASE WHEN NameRevealed = 0 THEN ShownName END, CurrentHp, MaxHp, ArmorClass, InitiativeBonus
FROM DndDb.dbo.Npc WHERE Id = @n AND CampaignId = @c
AND NOT EXISTS (SELECT 1 FROM DndDb.dbo.Combatant WHERE EncounterId = @e AND NpcId = @n)", conn, tx);
                cmd.Parameters.Add("@n", SqlDbType.Int).Value = m.NpcId;
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId;
                using var r = cmd.ExecuteReader();
                if (!r.Read()) return null;
                return new ResolvedMonster
                {
                    Name = r.GetString(0), ShownName = r.IsDBNull(1) ? null : r.GetString(1), Hp = r.GetInt32(2), MaxHp = r.GetInt32(3),
                    ArmorClass = r.GetInt32(4), InitiativeBonus = r.GetInt32(5), Count = 1, NpcId = m.NpcId
                };
            }
            if (m.MonsterId != null)
            {
                using var cmd = new SqlCommand("SELECT Name, ShownName, Hp, ArmorClass, InitiativeBonus, HpDice FROM DndDb.dbo.Monster WHERE Id = @m AND UserId = @u", conn, tx);
                cmd.Parameters.Add("@m", SqlDbType.Int).Value = m.MonsterId;
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = userId;
                using var r = cmd.ExecuteReader();
                if (!r.Read()) return null;
                return new ResolvedMonster
                {
                    Name = r.GetString(0), ShownName = r.IsDBNull(1) ? null : r.GetString(1), Hp = r.GetInt32(2), MaxHp = r.GetInt32(2),
                    ArmorClass = r.GetInt32(3), InitiativeBonus = r.GetInt32(4), Count = m.Count, MonsterId = m.MonsterId,
                    HpDice = r.IsDBNull(5) ? null : r.GetString(5)
                };
            }
            return new ResolvedMonster
            {
                Name = m.Name, ShownName = m.ShownName, Hp = m.Hp, MaxHp = m.Hp, ArmorClass = m.ArmorClass, InitiativeBonus = m.InitiativeBonus, Count = m.Count
            };
        }

        /// <summary>Initiative order: highest first; ties go to characters, then whoever joined first.</summary>
        static void Resort(SqlConnection conn, SqlTransaction tx, int encounterId)
        {
            using var cmd = new SqlCommand(@"UPDATE C SET SortOrder = X.N FROM DndDb.dbo.Combatant AS C JOIN (
    SELECT Id, ROW_NUMBER() OVER (ORDER BY ISNULL(Initiative, -999) DESC, Kind, JoinedOrder, Id) AS N FROM DndDb.dbo.Combatant WHERE EncounterId = @e
) AS X ON C.Id = X.Id", conn, tx);
            cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId;
            cmd.ExecuteNonQuery();
        }

        /// <summary>The fight in turn order, without removed monsters.</summary>
        static List<(int id, string name, int kind, int? initiative, int hp, bool hasFate)> Order(SqlConnection conn, SqlTransaction tx, int encounterId)
        {
            var list = new List<(int, string, int, int?, int, bool)>();
            using var cmd = new SqlCommand(@"SELECT C.Id, C.Name, C.Kind, C.Initiative, CASE WHEN C.Kind = 0 THEN ISNULL(S.CurrentHp, 0) ELSE C.Hp END, CASE WHEN C.Fate IS NULL THEN 0 ELSE 1 END
FROM DndDb.dbo.Combatant AS C LEFT JOIN DndDb.dbo.CharacterSheet AS S ON C.CharacterId = S.CharacterId
WHERE C.EncounterId = @e AND C.Removed = 0 ORDER BY C.SortOrder, C.Id", conn, tx);
            cmd.Parameters.Add("@e", SqlDbType.Int).Value = encounterId;
            using var r = cmd.ExecuteReader();
            while (r.Read()) list.Add((r.GetInt32(0), r.GetString(1), r.GetByte(2), r.IsDBNull(3) ? null : r.GetInt32(3), r.GetInt32(4), r.GetInt32(5) == 1));
            return list;
        }

        /// <summary>Defeated monsters and NPCs whose fate is decided lose their turns.</summary>
        static bool IsOut((int id, string name, int kind, int? initiative, int hp, bool hasFate) c) =>
            c.kind == CombatantKind.Monster && (c.hp <= 0 || c.hasFate);
    }
}
