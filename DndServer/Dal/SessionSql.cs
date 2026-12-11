using DndServer.Session.Models;
using DndServer.Player.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    /// <summary>
    /// Live sessions. Callers check who may do what (DM, player, attendee) before calling in;
    /// every write also re-checks in SQL that the session is live and the character is attending.
    /// </summary>
    public partial class SessionSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        /// <summary>Quick HP taps on the same character by the same person within this window are one log entry.</summary>
        public const long MergeWindowMs = 3000;

        static long NowMs() => DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        static long NowSeconds() => DateTimeOffset.UtcNow.ToUnixTimeSeconds();

        static readonly string[] ItemTypeNames = { "Item", "Quest item", "Handout" };
        static string ItemTypeName(int t) => t >= 0 && t < ItemTypeNames.Length ? ItemTypeNames[t] : "Item";

        // ---------- reading ----------

        /// <summary>The campaign's live session, or null if none (or on error).</summary>
        public SessionInfo? GetLiveSession(int campaignId)
        {
            const string sql = @"SELECT S.Id, S.CampaignId, C.CampaignName, S.SessionNumber, S.Status, S.StartedTime, S.UpdateTime, S.ShortRestTime
FROM DndDb.dbo.CampaignSession AS S JOIN DndDb.dbo.CampaignName AS C ON S.CampaignId = C.Id
WHERE S.CampaignId = @campaignId AND S.Status = 1";
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = campaignId;
                using var r = cmd.ExecuteReader();
                return r.Read() ? ReadSession(r) : null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        public SessionInfo? GetSession(int sessionId)
        {
            const string sql = @"SELECT S.Id, S.CampaignId, C.CampaignName, S.SessionNumber, S.Status, S.StartedTime, S.UpdateTime, S.ShortRestTime
FROM DndDb.dbo.CampaignSession AS S JOIN DndDb.dbo.CampaignName AS C ON S.CampaignId = C.Id
WHERE S.Id = @sessionId";
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@sessionId", SqlDbType.Int).Value = sessionId;
                using var r = cmd.ExecuteReader();
                return r.Read() ? ReadSession(r) : null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        static SessionInfo ReadSession(SqlDataReader r) => new SessionInfo
        {
            Id = r.GetInt32(0), CampaignId = r.GetInt32(1), CampaignName = r.GetString(2), SessionNumber = r.GetInt32(3),
            Status = r.GetByte(4), StartedTime = r.GetInt64(5), UpdateTime = r.GetInt64(6), ShortRest = !r.IsDBNull(7)
        };

        /// <summary>
        /// Fills in attendees, and for the DM the log and the loot, and the caller's unseen notices.
        /// Items are listed for the caller's own characters only. Returns false on error.
        /// </summary>
        public bool FillLiveState(LiveSessionResponse response, int userId)
        {
            var session = response.Session!;
            try
            {
                using var conn = Open();
                var seenSince = NowMs() - OnlineWindowMs;
                // The Hit Die and the class's level table come from the same queries as the sheet's (#135), inlined.
                var hitDie = CharacterSheetSql.HitDieExpr.Replace("@characterId", "P.Id").Replace("@className", "ISNULL(CS.ClassName, '')");
                var levelTable = CharacterSheetSql.ClassLevelQuery.Replace("@characterId", "P.Id").Replace("@className", "ISNULL(CS.ClassName, '')")
                    .Replace("@level", "ISNULL(CS.Level, 1)");
                using (var cmd = new SqlCommand($@"SELECT P.Id, P.UserId, P.CharacterName,
    ISNULL(CS.ClassName, ''), ISNULL(CS.Level, 1), ISNULL(CS.CurrentHp, 0), ISNULL(CS.MaxHp, 0), ISNULL(CS.TempHp, 0),
    ISNULL(CS.ArmorClass, 10), ISNULL(CS.Conditions, ''), CASE WHEN A.LastSeenTime >= @since THEN 1 ELSE 0 END, A.DeathSuccesses, A.DeathFailures,
    ISNULL(CS.HitDiceSpent, 0), ISNULL(CS.Constitution, 10), CS.SpellSlotsUsed, {hitDie}, ({levelTable})
FROM DndDb.dbo.SessionAttendee AS A
JOIN DndDb.dbo.PlayerCharacterName AS P ON A.CharacterId = P.Id
LEFT JOIN DndDb.dbo.CharacterSheet AS CS ON CS.CharacterId = P.Id
WHERE A.SessionId = @sessionId
ORDER BY P.CharacterName", conn))
                {
                    cmd.Parameters.Add("@sessionId", SqlDbType.Int).Value = session.Id;
                    cmd.Parameters.Add("@since", SqlDbType.BigInt).Value = seenSince;
                    using var r = cmd.ExecuteReader();
                    while (r.Read())
                    {
                        var a = new Attendee
                        {
                            CharacterId = r.GetInt32(0), OwnerUserId = r.GetInt32(1), Name = r.GetString(2), ClassName = r.GetString(3),
                            Level = r.GetInt32(4), CurrentHp = r.GetInt32(5), MaxHp = r.GetInt32(6), TempHp = r.GetInt32(7),
                            ArmorClass = r.GetInt32(8), Conditions = CharacterSheetSql.SplitConditions(r.GetString(9)),
                            Online = r.GetInt32(10) == 1, DeathSuccesses = r.GetByte(11), DeathFailures = r.GetByte(12)
                        };
                        var slots = CharacterSheetSql.ParseSpellSlots(r.IsDBNull(17) ? null : r.GetString(17));
                        a.HitDiceSpent = Math.Clamp(r.GetInt32(13), 0, a.Level);
                        a.Constitution = r.GetInt32(14);
                        a.HitDie = r.IsDBNull(16) ? 8 : r.GetInt32(16);
                        a.SpellSlots = slots.Slots;
                        a.PactMagic = slots.PactMagic;
                        a.SpellSlotsUsed = SpellSlotInfo.ParseUsed(slots.FormatUsed(SpellSlotInfo.ParseUsed(r.IsDBNull(15) ? null : r.GetString(15))));
                        response.Attendees.Add(a);
                    }
                }

                // Items held: the DM sees every attendee's, with how many secret sections are still hidden (so they can
                // reveal them mid-session); a player sees only their own characters', with no hint that secrets exist.
                var holders = (response.IsDm ? response.Attendees : response.Attendees.Where(a => a.OwnerUserId == userId))
                    .ToDictionary(a => a.CharacterId);
                if (holders.Count > 0)
                {
                    // Players see an unidentified item by its shown name (#176); the GM sees the real one.
                    using var cmd = new SqlCommand($@"SELECT I.Id, I.PlayerId, {(response.IsDm ? "I.ItemName" : PlayerItemName)}, I.ItemType,
    (SELECT COUNT(*) FROM DndDb.dbo.InventoryItemSection AS X WHERE X.ItemId = I.Id AND X.IsRevealed = 0),
    I.Category, I.Quantity, I.Charges, I.MaxCharges, I.UseEffect, I.UseRoll
FROM DndDb.dbo.Inventory AS I
WHERE I.CampaignId = @campaignId AND I.PlayerId IN ({string.Join(",", holders.Keys)}) ORDER BY I.ItemName", conn);
                    cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = session.CampaignId;
                    using var r = cmd.ExecuteReader();
                    while (r.Read())
                    {
                        holders[r.GetInt32(1)].Items.Add(new SessionItem
                        {
                            Id = r.GetInt32(0), Name = r.GetString(2), ItemType = r.GetByte(3),
                            SectionCount = response.IsDm ? r.GetInt32(4) : 0,
                            Category = r.IsDBNull(5) ? null : r.GetByte(5), Quantity = r.GetInt32(6),
                            Charges = r.IsDBNull(7) ? null : r.GetInt32(7), MaxCharges = r.IsDBNull(8) ? null : r.GetInt32(8),
                            UseEffect = r.GetByte(9), UseRoll = r.IsDBNull(10) ? null : r.GetString(10)
                        });
                    }
                }

                if (response.IsDm)
                {
                    using (var cmd = new SqlCommand(@"SELECT TOP (200) Id, Kind, Text, CreatedTime, Round,
    CASE WHEN Id = (SELECT MAX(Id) FROM DndDb.dbo.SessionEvent WHERE SessionId = @sessionId AND UndoJson IS NOT NULL) THEN 1 ELSE 0 END
FROM DndDb.dbo.SessionEvent WHERE SessionId = @sessionId ORDER BY Id DESC", conn))
                    {
                        cmd.Parameters.Add("@sessionId", SqlDbType.Int).Value = session.Id;
                        using var r = cmd.ExecuteReader();
                        while (r.Read())
                        {
                            response.Events.Add(new SessionEvent { Id = r.GetInt32(0), Kind = r.GetByte(1), Text = r.GetString(2), CreatedTime = r.GetInt64(3), Round = r.IsDBNull(4) ? null : r.GetInt32(4), CanUndo = r.GetInt32(5) == 1 });
                        }
                    }
                    using (var cmd = new SqlCommand(@"SELECT I.Id, I.ItemName, I.ItemType,
    (SELECT COUNT(*) FROM DndDb.dbo.InventoryItemSection AS X WHERE X.ItemId = I.Id AND X.IsRevealed = 0), P.Name
FROM DndDb.dbo.Inventory AS I
JOIN DndDb.dbo.CampaignName AS C ON I.CampaignId = C.Id AND I.UserId = C.UserId
LEFT JOIN DndDb.dbo.PreparedEncounter AS P ON I.PreparedEncounterId = P.Id
WHERE I.CampaignId = @campaignId AND I.PlayerId IS NULL
ORDER BY CASE WHEN P.Name IS NULL THEN 1 ELSE 0 END, P.Name, I.ItemName", conn))
                    {
                        cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = session.CampaignId;
                        using var r = cmd.ExecuteReader();
                        while (r.Read())
                        {
                            response.Loot.Add(new SessionItem { Id = r.GetInt32(0), Name = r.GetString(1), ItemType = r.GetByte(2), SectionCount = r.GetInt32(3), PreparedFor = r.IsDBNull(4) ? null : r.GetString(4) });
                        }
                    }
                    using (var cmd = new SqlCommand(@"SELECT E.Id, ISNULL(P.Name, N''), E.LootGold FROM DndDb.dbo.Encounter AS E
LEFT JOIN DndDb.dbo.PreparedEncounter AS P ON E.PreparedEncounterId = P.Id
WHERE E.SessionId = @sessionId AND E.Status = 3 AND E.LootGold > 0 ORDER BY E.Id", conn))
                    {
                        cmd.Parameters.Add("@sessionId", SqlDbType.Int).Value = session.Id;
                        using var r = cmd.ExecuteReader();
                        while (r.Read()) response.EncounterGold.Add(new EncounterGold { EncounterId = r.GetInt32(0), Name = r.GetString(1), Gold = r.GetInt32(2) });
                    }
                }

                response.Encounter = ReadEncounter(conn, session.Id, response.IsDm);

                using (var cmd = new SqlCommand(@"SELECT N.Id, N.CharacterId, N.Title, N.Body, N.Kind FROM DndDb.dbo.SessionNotice AS N
JOIN DndDb.dbo.PlayerCharacterName AS P ON N.CharacterId = P.Id
WHERE N.SessionId = @sessionId AND N.Seen = 0 AND P.UserId = @userId ORDER BY N.Id", conn))
                {
                    cmd.Parameters.Add("@sessionId", SqlDbType.Int).Value = session.Id;
                    cmd.Parameters.Add("@userId", SqlDbType.Int).Value = userId;
                    using var r = cmd.ExecuteReader();
                    while (r.Read())
                    {
                        response.Notices.Add(new SessionNotice { Id = r.GetInt32(0), CharacterId = r.GetInt32(1), Title = r.GetString(2), Body = r.GetString(3), Kind = r.GetByte(4) });
                    }
                }
                response.RollRequest = ReadRollRequest(conn, session.Id, response.IsDm, userId);
                using (var cmd = new SqlCommand("SELECT ISNULL((SELECT Gold FROM DndDb.dbo.PartyFund WHERE CampaignId = @c), 0)", conn))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = session.CampaignId;
                    response.PartyGold = Convert.ToInt32(cmd.ExecuteScalar() ?? 0);
                }
                return true;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        // ---------- writing ----------

        /// <summary>Starts a session with the given characters (all must be in the campaign). Returns the new session id, 0 if a session is already live, -1 on error.</summary>
        public int StartSession(int campaignId, int dmUserId, List<int> characterIds)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction(IsolationLevel.Serializable);
                using (var check = new SqlCommand("SELECT COUNT(*) FROM DndDb.dbo.CampaignSession WITH (UPDLOCK) WHERE CampaignId = @c AND Status = 1", conn, tx))
                {
                    check.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                    if (Convert.ToInt32(check.ExecuteScalar()) > 0) return 0;
                }
                var now = NowMs();
                int sessionId;
                using (var cmd = new SqlCommand(@"INSERT INTO DndDb.dbo.CampaignSession (CampaignId, SessionNumber, Status, StartedTime, UpdateTime)
OUTPUT INSERTED.Id
VALUES (@c, (SELECT COUNT(*) + 1 FROM DndDb.dbo.CampaignSession WHERE CampaignId = @c), 1, @now, @now)", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                    cmd.Parameters.Add("@now", SqlDbType.BigInt).Value = now;
                    sessionId = Convert.ToInt32(cmd.ExecuteScalar());
                }
                var names = new List<string>();
                foreach (var id in characterIds.Distinct())
                {
                    // Only characters that have joined this campaign can attend.
                    using var cmd = new SqlCommand(@"DECLARE @name varchar(255) = (SELECT CharacterName FROM DndDb.dbo.PlayerCharacterName WHERE Id = @id AND CampaignId = @c);
IF @name IS NOT NULL INSERT INTO DndDb.dbo.SessionAttendee (SessionId, CharacterId) VALUES (@s, @id);
SELECT @name;", conn, tx);
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                    cmd.Parameters.Add("@id", SqlDbType.Int).Value = id;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                    var name = cmd.ExecuteScalar();
                    if (name != null && name != DBNull.Value) names.Add((string)name);
                }
                if (names.Count == 0) { tx.Rollback(); return -1; }
                AddEvent(conn, tx, sessionId, SessionEventKind.General, null, dmUserId, null, "Session started with " + string.Join(", ", names) + ".", true, now);
                tx.Commit();
                return sessionId;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return -1;
            }
        }

        /// <summary>True if the session is live and the character is attending it.</summary>
        public bool IsAttending(int sessionId, int characterId)
        {
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand(@"SELECT 1 FROM DndDb.dbo.SessionAttendee AS A JOIN DndDb.dbo.CampaignSession AS S ON A.SessionId = S.Id
WHERE A.SessionId = @s AND A.CharacterId = @c AND S.Status = 1", conn);
                cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
                return cmd.ExecuteScalar() != null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        /// <summary>
        /// Applies an HP change to an attending character: damage comes off temporary HP first, HP stays between 0 and max
        /// (no ceiling if max is 0). Logs it, folding quick taps by the same person into the previous entry.
        /// Returns null on success, otherwise why it failed.
        /// </summary>
        public string? AdjustHp(AdjustHpRequest req, bool byDm)
        {
            if (req.Delta == 0) return null;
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
                    var before = SnapSheet(conn, tx, req.SessionId, req.CharacterId);

                    string name; int hp, max, temp;
                    using (var cmd = new SqlCommand(@"SELECT P.CharacterName, S.CurrentHp, S.MaxHp, S.TempHp
FROM DndDb.dbo.CharacterSheet AS S WITH (UPDLOCK, HOLDLOCK) JOIN DndDb.dbo.PlayerCharacterName AS P ON S.CharacterId = P.Id
WHERE S.CharacterId = @c", conn, tx))
                    {
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CharacterId;
                        using var r = cmd.ExecuteReader();
                        r.Read();
                        name = r.GetString(0); hp = r.GetInt32(1); max = r.GetInt32(2); temp = r.GetInt32(3);
                    }
                    var wasUp = hp > 0;
                    var left = req.Delta;
                    if (left < 0 && temp > 0) { var absorbed = Math.Min(temp, -left); temp -= absorbed; left += absorbed; }
                    hp = Math.Max(0, max > 0 ? Math.Min(max, hp + left) : hp + left);
                    SaveHp(conn, tx, req.CharacterId, hp, temp);
                    // Death saves start again whenever they drop to 0, and stop when they're back up.
                    if (hp > 0 || wasUp) ResetDeathSaves(conn, tx, req.SessionId, req.CharacterId);

                    var now = NowMs();
                    string Line(int net) => $"{name} {(net < 0 ? $"took {-net} damage" : $"healed {net}")}{(byDm ? "" : " (on their phone)")} → {hp}/{max}";
                    var eventId = LogHpChange(conn, tx, req.SessionId, req.CharacterId, null, req.UserId, req.Delta, now, wasUp, hp,
                        Line, $"{name} dropped to 0 HP.", ToJson(new List<Snap> { before }));
                    if (eventId != null) Offer(eventId.Value, wasUp && hp == 0 ? $"{name} is down" : Line(MergedAmount(conn, tx, eventId.Value)));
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
                    return "Couldn't change HP";
                }
            }
        }

        public string? SetCondition(SetConditionRequest req)
        {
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
                    var before = SnapSheet(conn, tx, req.SessionId, req.CharacterId);
                    string name, stored;
                    using (var cmd = new SqlCommand(@"SELECT P.CharacterName, S.Conditions FROM DndDb.dbo.CharacterSheet AS S WITH (UPDLOCK, HOLDLOCK)
JOIN DndDb.dbo.PlayerCharacterName AS P ON S.CharacterId = P.Id WHERE S.CharacterId = @c", conn, tx))
                    {
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CharacterId;
                        using var r = cmd.ExecuteReader();
                        r.Read(); name = r.GetString(0); stored = r.GetString(1);
                    }
                    var conditions = CharacterSheetSql.SplitConditions(stored);
                    var condition = req.Condition.Trim();
                    var has = conditions.Contains(condition, StringComparer.OrdinalIgnoreCase);
                    var combatantId = before.Combatant;
                    if (has == req.On)
                    {
                        // Already on: only the number of rounds can change.
                        if (!req.On || combatantId == null) return null;
                    }
                    if (has != req.On) conditions = req.On ? conditions.Append(condition).ToList() : conditions.Where(c => !c.Equals(condition, StringComparison.OrdinalIgnoreCase)).ToList();
                    var joined = CharacterSheetSql.JoinConditions(conditions);
                    if (joined.Length > 500) return "Too many conditions";
                    using (var cmd = new SqlCommand(@"UPDATE DndDb.dbo.CharacterSheet SET Conditions = @v, UpdateTime = @t WHERE CharacterId = @c;
UPDATE DndDb.dbo.PlayerCharacterName SET UpdateTime = @t WHERE Id = @c;", conn, tx))
                    {
                        cmd.Parameters.Add("@v", SqlDbType.VarChar).Value = joined;
                        cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NextSheetTime(conn, tx, req.CharacterId);
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CharacterId;
                        cmd.ExecuteNonQuery();
                    }
                    if (combatantId != null)
                    {
                        if (req.On && req.Rounds > 0) SetTimer(conn, tx, combatantId.Value, condition, req.Rounds);
                        else ClearTimer(conn, tx, combatantId.Value, condition);
                    }
                    var now = NowMs();
                    var text = req.On ? $"{name} is now {condition.ToLowerInvariant()}{RoundsText(combatantId != null ? req.Rounds : 0)}." : $"{name} is no longer {condition.ToLowerInvariant()}.";
                    var eventId = AddEvent(conn, tx, req.SessionId, SessionEventKind.Condition, req.CharacterId, req.UserId, null, text, req.On, now, null, ToJson(new List<Snap> { before }));
                    Offer(eventId, text.TrimEnd('.'));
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
                    return "Couldn't change the condition";
                }
            }
        }

        /// <summary>Gives an unassigned campaign item (created by the DM) to an attending character.</summary>
        public string? GiveItem(GiveItemRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                if (!AttendingLive(conn, tx, req.SessionId, req.CharacterId)) return "That character isn't in this live session";
                var item = LockLootItem(conn, tx, req.SessionId, req.UserId, req.ItemId);
                if (item == null) return "That item isn't available to give";
                var now = NowMs();
                Assign(conn, tx, req.ItemId, req.CharacterId);
                var name = CharacterName(conn, tx, req.CharacterId);
                Notify(conn, tx, req.SessionId, req.CharacterId, "You received: " + item.Value.name, item.Value.type, now, NoticeKind.ItemReceived);
                AddEvent(conn, tx, req.SessionId, SessionEventKind.Item, req.CharacterId, req.UserId, null, $"{name} received the {item.Value.name}.", true, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't give the item";
            }
        }

        /// <summary>Gives every attending character their own copy of an unassigned item, secret sections included.</summary>
        public string? GiveItemToAll(GiveItemToAllRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                var item = LockLootItem(conn, tx, req.SessionId, req.UserId, req.ItemId);
                if (item == null) return "That item isn't available to give";
                var attendees = new List<(int id, string name)>();
                using (var cmd = new SqlCommand(@"SELECT P.Id, P.CharacterName FROM DndDb.dbo.SessionAttendee AS A
JOIN DndDb.dbo.PlayerCharacterName AS P ON A.CharacterId = P.Id WHERE A.SessionId = @s ORDER BY P.CharacterName", conn, tx))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    using var r = cmd.ExecuteReader();
                    while (r.Read()) attendees.Add((r.GetInt32(0), r.GetString(1)));
                }
                if (attendees.Count == 0) return "Nobody is attending";
                var now = NowMs();
                for (int i = 0; i < attendees.Count; i++)
                {
                    var itemId = i == 0 ? req.ItemId : CopyItem(conn, tx, req.ItemId);
                    Assign(conn, tx, itemId, attendees[i].id);
                    Notify(conn, tx, req.SessionId, attendees[i].id, "You received: " + item.Value.name, item.Value.type, now, NoticeKind.ItemReceived);
                }
                AddEvent(conn, tx, req.SessionId, SessionEventKind.Item, null, req.UserId, null,
                    $"Everyone received a {item.Value.name} ({string.Join(", ", attendees.Select(a => a.name))}).", true, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't give the item";
            }
        }

        /// <summary>
        /// Restores every attending character to full HP, clears temporary HP, and gives back every spent Hit Die and
        /// spell slot. Ends a short rest if one is running.
        /// </summary>
        public string? LongRest(SimpleSessionRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                var ids = new List<int>();
                using (var cmd = new SqlCommand(@"SELECT A.CharacterId FROM DndDb.dbo.SessionAttendee AS A JOIN DndDb.dbo.CampaignSession AS S ON A.SessionId = S.Id
WHERE A.SessionId = @s AND S.Status = 1", conn, tx))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    using var r = cmd.ExecuteReader();
                    while (r.Read()) ids.Add(r.GetInt32(0));
                }
                if (ids.Count == 0) return "This session isn't live";
                var now = NowMs();
                foreach (var id in ids)
                {
                    EnsureSheet(conn, tx, id);
                    ResetDeathSaves(conn, tx, req.SessionId, id);
                    // Full HP, temporary HP gone, every spent Hit Die back (SRD 5.2.1) and every spell slot back (#135).
                    // RULES VERSION: the 2014 rules give back only half the Hit Dice (at least one). If a 2014 option is
                    // added, decide this per character from its rules version (docs/decisions.md), as SheetLogic.longRest must.
                    using var cmd = new SqlCommand(@"UPDATE DndDb.dbo.CharacterSheet SET CurrentHp = CASE WHEN MaxHp > 0 THEN MaxHp ELSE CurrentHp END,
    TempHp = CASE WHEN MaxHp > 0 THEN 0 ELSE TempHp END, HitDiceSpent = 0, SpellSlotsUsed = NULL, UpdateTime = @t WHERE CharacterId = @c;
UPDATE DndDb.dbo.PlayerCharacterName SET UpdateTime = @t WHERE Id = @c;", conn, tx);
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NextSheetTime(conn, tx, id);
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = id;
                    cmd.ExecuteNonQuery();
                    Notify(conn, tx, req.SessionId, id, "Long rest", "Your HP, Hit Dice and spell slots have been restored.", now);
                }
                EndShortRest(conn, tx, req.SessionId);
                AddEvent(conn, tx, req.SessionId, SessionEventKind.Rest, null, req.UserId, null, "The party took a long rest.", true, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't take a long rest";
            }
        }

        /// <summary>Ends a live session and returns the lines offered for the recap, oldest first.</summary>
        public List<string>? EndSession(int sessionId, int userId)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                var now = NowMs();
                FinishEncounter(conn, tx, sessionId, userId, now);
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.CampaignSession SET Status = 2, EndedTime = @now, UpdateTime = @now WHERE Id = @s AND Status = 1", conn, tx))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                    cmd.Parameters.Add("@now", SqlDbType.BigInt).Value = now;
                    if (cmd.ExecuteNonQuery() == 0) return null;
                }
                AddEvent(conn, tx, sessionId, SessionEventKind.General, null, userId, null, "Session ended.", false, now);
                var lines = new List<string>();
                using (var cmd = new SqlCommand("SELECT Text FROM DndDb.dbo.SessionEvent WHERE SessionId = @s AND InRecap = 1 ORDER BY Id", conn, tx))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                    using var r = cmd.ExecuteReader();
                    while (r.Read()) lines.Add(r.GetString(0));
                }
                tx.Commit();
                return lines;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>
        /// After the DM reveals a secret section: if the item's holder is at a live session in its campaign, pop up
        /// "Something new about {item}" on their phone and log it. Best effort; the reveal itself already happened.
        /// </summary>
        public void NotifyReveal(int sectionId)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                int sessionId, characterId, dmUserId; string itemName, sectionTitle, characterName;
                using (var cmd = new SqlCommand(@"SELECT S.Id, I.PlayerId, I.UserId, " + PlayerItemName + @", X.Title, P.CharacterName
FROM DndDb.dbo.InventoryItemSection AS X
JOIN DndDb.dbo.Inventory AS I ON X.ItemId = I.Id
JOIN DndDb.dbo.PlayerCharacterName AS P ON I.PlayerId = P.Id
JOIN DndDb.dbo.CampaignSession AS S ON S.CampaignId = I.CampaignId AND S.Status = 1
JOIN DndDb.dbo.SessionAttendee AS A ON A.SessionId = S.Id AND A.CharacterId = I.PlayerId
WHERE X.Id = @x AND X.IsRevealed = 1", conn, tx))
                {
                    cmd.Parameters.Add("@x", SqlDbType.Int).Value = sectionId;
                    using var r = cmd.ExecuteReader();
                    if (!r.Read()) return;
                    sessionId = r.GetInt32(0); characterId = r.GetInt32(1); dmUserId = r.GetInt32(2);
                    itemName = r.GetString(3); sectionTitle = r.GetString(4); characterName = r.GetString(5);
                }
                var now = NowMs();
                Notify(conn, tx, sessionId, characterId, $"Something new about {itemName}", sectionTitle, now, NoticeKind.SecretRevealed);
                AddEvent(conn, tx, sessionId, SessionEventKind.Item, characterId, dmUserId, null,
                    $"Revealed to {characterName}: {itemName}" + (sectionTitle.Length > 0 ? $" ({sectionTitle})." : "."), true, now);
                Touch(conn, tx, sessionId, now);
                tx.Commit();
            }
            catch (Exception ex)
            {
                DbSettings.LogSkipped(ex);
                // The reveal is saved either way; a missed pop-up isn't worth failing it for.
            }
        }

        /// <summary>
        /// Gives every character in the campaign their own copy of an item the DM created that nobody holds, secret
        /// sections included. If a session is live, attendees get a pop-up and it's logged.
        /// </summary>
        public string? GiveItemToCampaign(int campaignId, int dmUserId, int itemId)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                string name; int type;
                using (var cmd = new SqlCommand(@"SELECT " + PlayerItemName + @", I.ItemType FROM DndDb.dbo.Inventory AS I WITH (UPDLOCK, HOLDLOCK)
WHERE I.Id = @i AND I.UserId = @u AND I.CampaignId = @c AND I.PlayerId IS NULL AND I.IsLibrary = 0", conn, tx))
                {
                    cmd.Parameters.Add("@i", SqlDbType.Int).Value = itemId;
                    cmd.Parameters.Add("@u", SqlDbType.Int).Value = dmUserId;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                    using var r = cmd.ExecuteReader();
                    if (!r.Read()) return "That item isn't available to give";
                    name = r.GetString(0); type = r.GetByte(1);
                }
                var characters = new List<(int id, string name)>();
                using (var cmd = new SqlCommand("SELECT Id, CharacterName FROM DndDb.dbo.PlayerCharacterName WHERE CampaignId = @c ORDER BY CharacterName", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                    using var r = cmd.ExecuteReader();
                    while (r.Read()) characters.Add((r.GetInt32(0), r.GetString(1)));
                }
                if (characters.Count == 0) return "No characters have joined this campaign yet";
                int? liveSessionId = null;
                var attending = new HashSet<int>();
                using (var cmd = new SqlCommand(@"SELECT S.Id, A.CharacterId FROM DndDb.dbo.CampaignSession AS S
LEFT JOIN DndDb.dbo.SessionAttendee AS A ON A.SessionId = S.Id WHERE S.CampaignId = @c AND S.Status = 1", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
                    using var r = cmd.ExecuteReader();
                    while (r.Read()) { liveSessionId = r.GetInt32(0); if (!r.IsDBNull(1)) attending.Add(r.GetInt32(1)); }
                }
                var now = NowMs();
                for (int i = 0; i < characters.Count; i++)
                {
                    var copyId = i == 0 ? itemId : CopyItem(conn, tx, itemId);
                    Assign(conn, tx, copyId, characters[i].id);
                    if (liveSessionId != null && attending.Contains(characters[i].id))
                        Notify(conn, tx, liveSessionId.Value, characters[i].id, "You received: " + name, ItemTypeName(type), now, NoticeKind.ItemReceived);
                }
                if (liveSessionId != null)
                {
                    AddEvent(conn, tx, liveSessionId.Value, SessionEventKind.Item, null, dmUserId, null,
                        $"Everyone in the campaign received a {name} ({string.Join(", ", characters.Select(c => c.name))}).", true, now);
                    Touch(conn, tx, liveSessionId.Value, now);
                }
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't give the item";
            }
        }

        public bool IsSectionRevealed(int sectionId)
        {
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand("SELECT IsRevealed FROM DndDb.dbo.InventoryItemSection WHERE Id = @x", conn);
                cmd.Parameters.Add("@x", SqlDbType.Int).Value = sectionId;
                return cmd.ExecuteScalar() is bool b && b;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        public bool MarkNoticesSeen(int sessionId, int userId, List<int> noticeIds)
        {
            if (noticeIds.Count == 0) return true;
            try
            {
                using var conn = Open();
                using var cmd = new SqlCommand($@"UPDATE N SET Seen = 1 FROM DndDb.dbo.SessionNotice AS N
JOIN DndDb.dbo.PlayerCharacterName AS P ON N.CharacterId = P.Id
WHERE N.SessionId = @s AND P.UserId = @u AND N.Id IN ({string.Join(",", noticeIds.Select(i => i.ToString()))})", conn);
                cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = userId;
                cmd.ExecuteNonQuery();
                return true;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        // ---------- helpers ----------

        SqlConnection Open()
        {
            var conn = new SqlConnection();
            connections.SqlOpenConnection(conn);
            return conn;
        }

        static bool AttendingLive(SqlConnection conn, SqlTransaction tx, int sessionId, int characterId)
        {
            using var cmd = new SqlCommand(@"SELECT 1 FROM DndDb.dbo.SessionAttendee AS A JOIN DndDb.dbo.CampaignSession AS S ON A.SessionId = S.Id
WHERE A.SessionId = @s AND A.CharacterId = @c AND S.Status = 1", conn, tx);
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
            return cmd.ExecuteScalar() != null;
        }

        /// <summary>Characters without a saved sheet get a default one so HP and conditions have somewhere to live.</summary>
        static void EnsureSheet(SqlConnection conn, SqlTransaction tx, int characterId)
        {
            using var cmd = new SqlCommand(@"IF NOT EXISTS (SELECT 1 FROM DndDb.dbo.CharacterSheet WITH (UPDLOCK, HOLDLOCK) WHERE CharacterId = @c)
INSERT INTO DndDb.dbo.CharacterSheet (CharacterId) VALUES (@c)", conn, tx);
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
            cmd.ExecuteNonQuery();
        }

        /// <summary>The next sheet UpdateTime (seconds, like the app uses), kept strictly increasing so apps always re-sync.</summary>
        static long NextSheetTime(SqlConnection conn, SqlTransaction tx, int characterId)
        {
            using var cmd = new SqlCommand("SELECT UpdateTime FROM DndDb.dbo.CharacterSheet WHERE CharacterId = @c", conn, tx);
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
            var current = Convert.ToInt64(cmd.ExecuteScalar() ?? 0L);
            return Math.Max(NowSeconds(), current + 1);
        }

        static void SaveHp(SqlConnection conn, SqlTransaction tx, int characterId, int hp, int temp)
        {
            using var cmd = new SqlCommand(@"UPDATE DndDb.dbo.CharacterSheet SET CurrentHp = @hp, TempHp = @temp, UpdateTime = @t WHERE CharacterId = @c;
UPDATE DndDb.dbo.PlayerCharacterName SET UpdateTime = @t WHERE Id = @c;", conn, tx);
            cmd.Parameters.Add("@hp", SqlDbType.Int).Value = hp;
            cmd.Parameters.Add("@temp", SqlDbType.Int).Value = temp;
            cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NextSheetTime(conn, tx, characterId);
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
            cmd.ExecuteNonQuery();
        }

        static string CharacterName(SqlConnection conn, SqlTransaction tx, int characterId)
        {
            using var cmd = new SqlCommand("SELECT CharacterName FROM DndDb.dbo.PlayerCharacterName WHERE Id = @c", conn, tx);
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
            return (string)cmd.ExecuteScalar();
        }

        /// <summary>Locks an item the DM created in the session's campaign that nobody holds yet. Null if there's no such item or the session isn't live.</summary>
        static (string name, string type)? LockLootItem(SqlConnection conn, SqlTransaction tx, int sessionId, int dmUserId, int itemId)
        {
            // The name players will see in their pop-up and in the recap: the shown name while it's unidentified.
            using var cmd = new SqlCommand(@"SELECT " + PlayerItemName + @", I.ItemType FROM DndDb.dbo.Inventory AS I WITH (UPDLOCK, HOLDLOCK)
JOIN DndDb.dbo.CampaignSession AS S ON I.CampaignId = S.CampaignId
WHERE I.Id = @i AND I.UserId = @u AND I.PlayerId IS NULL AND S.Id = @s AND S.Status = 1", conn, tx);
            cmd.Parameters.Add("@i", SqlDbType.Int).Value = itemId;
            cmd.Parameters.Add("@u", SqlDbType.Int).Value = dmUserId;
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            using var r = cmd.ExecuteReader();
            return r.Read() ? (r.GetString(0), ItemTypeName(r.GetByte(1))) : null;
        }

        static void Assign(SqlConnection conn, SqlTransaction tx, int itemId, int characterId)
        {
            // Handed out, so it's no longer set aside for a prepared encounter.
            using var cmd = new SqlCommand("UPDATE DndDb.dbo.Inventory SET PlayerId = @c, PreparedEncounterId = NULL, UpdateTime = @t WHERE Id = @i", conn, tx);
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
            cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NowSeconds();
            cmd.Parameters.Add("@i", SqlDbType.Int).Value = itemId;
            cmd.ExecuteNonQuery();
        }

        /// <summary>An item's name as players see it: its shown name while unidentified (#176). Needs the table aliased I.</summary>
        const string PlayerItemName = "CASE WHEN I.NameRevealed = 0 AND ISNULL(I.ShownName, N'') <> N'' THEN I.ShownName ELSE I.ItemName END";

        /// <summary>Copies an item and its sections; returns the copy's id.</summary>
        static int CopyItem(SqlConnection conn, SqlTransaction tx, int itemId)
        {
            using var cmd = new SqlCommand(@"DECLARE @new TABLE (Id int);
INSERT INTO DndDb.dbo.Inventory (UserId, CampaignId, PlayerId, ItemName, Description, Detail, UpdateTime, ItemType, " + InventorySql.DetailColumns + @", LibraryItemId)
OUTPUT INSERTED.Id INTO @new
SELECT UserId, CampaignId, NULL, ItemName, Description, Detail, UpdateTime, ItemType, " + InventorySql.DetailColumns + @", LibraryItemId FROM DndDb.dbo.Inventory WHERE Id = @i;
INSERT INTO DndDb.dbo.InventoryItemSection (ItemId, SortOrder, Title, Body, IsRevealed)
SELECT (SELECT Id FROM @new), SortOrder, Title, Body, IsRevealed FROM DndDb.dbo.InventoryItemSection WHERE ItemId = @i;
SELECT Id FROM @new;", conn, tx);
            cmd.Parameters.Add("@i", SqlDbType.Int).Value = itemId;
            return Convert.ToInt32(cmd.ExecuteScalar());
        }

        /// <summary>A player pop-up. For items it says only the item and its type, never that it has secret sections.</summary>
        static int Notify(SqlConnection conn, SqlTransaction tx, int sessionId, int characterId, string title, string body, long now, int kind = NoticeKind.General)
        {
            using var cmd = new SqlCommand(@"INSERT INTO DndDb.dbo.SessionNotice (SessionId, CharacterId, Title, Body, CreatedTime, Kind) OUTPUT INSERTED.Id VALUES (@s, @c, @title, @body, @now, @kind)", conn, tx);
            cmd.Parameters.Add("@kind", SqlDbType.TinyInt).Value = kind;
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
            cmd.Parameters.Add("@title", SqlDbType.NVarChar).Value = title.Length > 255 ? title[..255] : title;
            cmd.Parameters.Add("@body", SqlDbType.NVarChar).Value = body.Length > 500 ? body[..500] : body;
            cmd.Parameters.Add("@now", SqlDbType.BigInt).Value = now;
            return Convert.ToInt32(cmd.ExecuteScalar());
        }

        /// <summary>
        /// Logs an HP change on a character (characterId) or a monster (combatantId). Folds it into the same person's previous
        /// tap on the same target if that was within the merge window and in the same round. The only entry allowed after that
        /// tap is the knockout line it produced, so a quick correction after a knockout still joins the hit (and removes the
        /// knockout line if the target is back above 0).
        /// </summary>
        static int? LogHpChange(SqlConnection conn, SqlTransaction tx, int sessionId, int? characterId, int? combatantId, int actorUserId,
            int delta, long now, bool wasUp, int hpAfter, Func<int, string> line, string downText, string? undo = null)
        {
            int? eventId;
            int? mergeId = null, mergeAmount = null;
            var downIds = new List<int>();
            using (var cmd = new SqlCommand(@"SELECT Id, Kind, TargetId, TargetCombatantId, ActorUserId, Amount, LastTapTime, Round
FROM DndDb.dbo.SessionEvent WITH (UPDLOCK) WHERE SessionId = @s AND Id >= ISNULL(
    (SELECT MAX(Id) FROM DndDb.dbo.SessionEvent WHERE SessionId = @s AND Kind = 1), 2147483647)
ORDER BY Id", conn, tx))
            {
                cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
                var round = CurrentRound(conn, tx, sessionId);
                bool SameTarget(SqlDataReader r) =>
                    (r.IsDBNull(2) ? (int?)null : r.GetInt32(2)) == characterId && (r.IsDBNull(3) ? (int?)null : r.GetInt32(3)) == combatantId;
                using var r = cmd.ExecuteReader();
                bool ok = true;
                while (r.Read())
                {
                    var kind = r.GetByte(1);
                    if (kind == SessionEventKind.Hp)
                    {
                        ok = SameTarget(r) && r.GetInt32(4) == actorUserId && now - r.GetInt64(6) < MergeWindowMs
                             && (r.IsDBNull(7) ? (int?)null : r.GetInt32(7)) == round;
                        if (ok) { mergeId = r.GetInt32(0); mergeAmount = r.GetInt32(5); }
                    }
                    else if (kind == SessionEventKind.Down && SameTarget(r)) downIds.Add(r.GetInt32(0));
                    else ok = false;
                }
                if (!ok) { mergeId = null; downIds.Clear(); }
            }
            if (mergeId != null)
            {
                var net = mergeAmount!.Value + delta;
                using var upd = net == 0
                    ? new SqlCommand("DELETE FROM DndDb.dbo.SessionEvent WHERE Id = @id", conn, tx)
                    : new SqlCommand("UPDATE DndDb.dbo.SessionEvent SET Amount = @a, Text = @t, LastTapTime = @now WHERE Id = @id", conn, tx);
                upd.Parameters.Add("@id", SqlDbType.Int).Value = mergeId;
                upd.Parameters.Add("@a", SqlDbType.Int).Value = net;
                upd.Parameters.Add("@t", SqlDbType.NVarChar).Value = net == 0 ? "" : line(net);
                upd.Parameters.Add("@now", SqlDbType.BigInt).Value = now;
                upd.ExecuteNonQuery();
                eventId = net == 0 ? null : mergeId;
                if (hpAfter > 0 && downIds.Count > 0)
                {
                    using var del = new SqlCommand($"DELETE FROM DndDb.dbo.SessionEvent WHERE Id IN ({string.Join(",", downIds)})", conn, tx);
                    del.ExecuteNonQuery();
                }
            }
            else
            {
                eventId = AddEvent(conn, tx, sessionId, SessionEventKind.Hp, characterId, actorUserId, delta, line(delta), false, now, combatantId, undo);
            }
            if (wasUp && hpAfter == 0 && (mergeId == null || downIds.Count == 0))
                AddEvent(conn, tx, sessionId, SessionEventKind.Down, characterId, actorUserId, null, downText, true, now, combatantId);
            return eventId;
        }

        /// <summary>The net HP change an entry records (taps merged).</summary>
        static int MergedAmount(SqlConnection conn, SqlTransaction tx, int eventId)
        {
            using var cmd = new SqlCommand("SELECT ISNULL(Amount, 0) FROM DndDb.dbo.SessionEvent WHERE Id = @id", conn, tx);
            cmd.Parameters.Add("@id", SqlDbType.Int).Value = eventId;
            return Convert.ToInt32(cmd.ExecuteScalar() ?? 0);
        }

        /// <summary>The active fight's round (0 while rolling initiative), or null outside combat.</summary>
        static int? CurrentRound(SqlConnection conn, SqlTransaction tx, int sessionId)
        {
            using var cmd = new SqlCommand(@"SELECT CASE Status WHEN 2 THEN Round ELSE 0 END FROM DndDb.dbo.Encounter WHERE SessionId = @s AND Status IN (1, 2)", conn, tx);
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            var v = cmd.ExecuteScalar();
            return v == null || v == DBNull.Value ? null : Convert.ToInt32(v);
        }

        static int AddEvent(SqlConnection conn, SqlTransaction tx, int sessionId, int kind, int? targetId, int actorUserId, int? amount, string text, bool inRecap, long now, int? combatantId = null, string? undo = null)
        {
            // Every entry records the combat round it happened in (null outside combat), for the combat log.
            using var cmd = new SqlCommand(@"INSERT INTO DndDb.dbo.SessionEvent (SessionId, Kind, TargetId, ActorUserId, Amount, Text, InRecap, CreatedTime, LastTapTime, TargetCombatantId, Round, UndoJson)
OUTPUT INSERTED.Id
VALUES (@s, @k, @target, @actor, @amount, @text, @recap, @now, @now, @combatant,
    (SELECT CASE Status WHEN 2 THEN Round ELSE 0 END FROM DndDb.dbo.Encounter WHERE SessionId = @s AND Status IN (1, 2)), @undo)", conn, tx);
            cmd.Parameters.Add("@undo", SqlDbType.NVarChar).Value = (object?)undo ?? DBNull.Value;
            cmd.Parameters.Add("@combatant", SqlDbType.Int).Value = (object?)combatantId ?? DBNull.Value;
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            cmd.Parameters.Add("@k", SqlDbType.TinyInt).Value = kind;
            cmd.Parameters.Add("@target", SqlDbType.Int).Value = (object?)targetId ?? DBNull.Value;
            cmd.Parameters.Add("@actor", SqlDbType.Int).Value = actorUserId;
            cmd.Parameters.Add("@amount", SqlDbType.Int).Value = (object?)amount ?? DBNull.Value;
            cmd.Parameters.Add("@text", SqlDbType.NVarChar).Value = text.Length > 500 ? text[..500] : text;
            cmd.Parameters.Add("@recap", SqlDbType.Bit).Value = inRecap;
            cmd.Parameters.Add("@now", SqlDbType.BigInt).Value = now;
            return Convert.ToInt32(cmd.ExecuteScalar());
        }

        static void Touch(SqlConnection conn, SqlTransaction tx, int sessionId, long now)
        {
            using var cmd = new SqlCommand("UPDATE DndDb.dbo.CampaignSession SET UpdateTime = @now WHERE Id = @s", conn, tx);
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            cmd.Parameters.Add("@now", SqlDbType.BigInt).Value = now;
            cmd.ExecuteNonQuery();
        }
    }
}
