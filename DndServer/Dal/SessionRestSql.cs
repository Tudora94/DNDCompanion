using DndServer.Player.Models;
using DndServer.Session.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    /// <summary>
    /// Short rests in a live session (#135). The GM calls one; while it runs, each player spends Hit Dice on their phone
    /// (rolling the real dice and sending the total), and Warlock Pact Magic slots are back. The GM ends it, or a long
    /// rest does. The long rest itself is in SessionSql.
    /// </summary>
    public partial class SessionSql
    {
        public string? ShortRest(SimpleSessionRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                using (var cmd = new SqlCommand("UPDATE DndDb.dbo.CampaignSession SET ShortRestTime = @now WHERE Id = @s AND Status = 1 AND ShortRestTime IS NULL", conn, tx))
                {
                    cmd.Parameters.Add("@now", SqlDbType.BigInt).Value = NowMs();
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    if (cmd.ExecuteNonQuery() == 0) return "The party is already taking a short rest";
                }
                var attendees = new List<(int Id, string ClassName, int Level)>();
                using (var cmd = new SqlCommand(@"SELECT A.CharacterId, ISNULL(CS.ClassName, ''), ISNULL(CS.Level, 1) FROM DndDb.dbo.SessionAttendee AS A
LEFT JOIN DndDb.dbo.CharacterSheet AS CS ON CS.CharacterId = A.CharacterId WHERE A.SessionId = @s", conn, tx))
                {
                    cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                    using var r = cmd.ExecuteReader();
                    while (r.Read()) attendees.Add((r.GetInt32(0), r.GetString(1), r.GetInt32(2)));
                }
                var now = NowMs();
                foreach (var (id, className, level) in attendees)
                {
                    var pact = CharacterSheetSql.SpellSlots(conn, tx, id, className, level).PactMagic;
                    if (pact)
                    {
                        using var cmd = new SqlCommand(@"UPDATE DndDb.dbo.CharacterSheet SET SpellSlotsUsed = NULL, UpdateTime = @t WHERE CharacterId = @c AND SpellSlotsUsed IS NOT NULL;
IF @@ROWCOUNT > 0 UPDATE DndDb.dbo.PlayerCharacterName SET UpdateTime = @t WHERE Id = @c;", conn, tx);
                        cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NextSheetTime(conn, tx, id);
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = id;
                        cmd.ExecuteNonQuery();
                    }
                    Notify(conn, tx, req.SessionId, id, "Short rest",
                        "Spend Hit Dice to heal: roll them and enter the total." + (pact ? " Your Pact Magic spell slots are back." : ""), now);
                }
                AddEvent(conn, tx, req.SessionId, SessionEventKind.Rest, null, req.UserId, null, "The party took a short rest.", true, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't start a short rest";
            }
        }

        public string? EndShortRest(SimpleSessionRequest req)
        {
            try
            {
                using var conn = Open();
                using var tx = conn.BeginTransaction();
                if (!EndShortRest(conn, tx, req.SessionId)) return "The party isn't taking a short rest";
                var now = NowMs();
                AddEvent(conn, tx, req.SessionId, SessionEventKind.Rest, null, req.UserId, null, "The short rest ended.", false, now);
                Touch(conn, tx, req.SessionId, now);
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't end the short rest";
            }
        }

        /// <summary>Ends the session's short rest, if one is running; true if it was.</summary>
        static bool EndShortRest(SqlConnection conn, SqlTransaction tx, int sessionId)
        {
            using var cmd = new SqlCommand("UPDATE DndDb.dbo.CampaignSession SET ShortRestTime = NULL WHERE Id = @s AND ShortRestTime IS NOT NULL", conn, tx);
            cmd.Parameters.Add("@s", SqlDbType.Int).Value = sessionId;
            return cmd.ExecuteNonQuery() > 0;
        }

        /// <summary>
        /// Spends Hit Dice during the short rest: HP goes up by the roll plus the Constitution modifier for each die (never
        /// less than 0 in all), up to the maximum.
        /// </summary>
        public string? SpendHitDice(SpendHitDiceRequest req)
        {
            for (var attempt = 1; ; attempt++)
            {
                try
                {
                    using var conn = Open();
                    using var tx = conn.BeginTransaction();
                    EnsureSheet(conn, tx, req.CharacterId);
                    if (!AttendingLive(conn, tx, req.SessionId, req.CharacterId)) return "That character isn't in this live session";
                    using (var cmd = new SqlCommand("SELECT ShortRestTime FROM DndDb.dbo.CampaignSession WHERE Id = @s", conn, tx))
                    {
                        cmd.Parameters.Add("@s", SqlDbType.Int).Value = req.SessionId;
                        if (cmd.ExecuteScalar() is not long) return "Hit Dice are spent during a short rest. Ask your GM to call one.";
                    }

                    string name, className; int hp, max, level, spent, con;
                    using (var cmd = new SqlCommand(@"SELECT P.CharacterName, S.ClassName, S.CurrentHp, S.MaxHp, S.Level, S.HitDiceSpent, S.Constitution
FROM DndDb.dbo.CharacterSheet AS S WITH (UPDLOCK, HOLDLOCK) JOIN DndDb.dbo.PlayerCharacterName AS P ON S.CharacterId = P.Id
WHERE S.CharacterId = @c", conn, tx))
                    {
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CharacterId;
                        using var r = cmd.ExecuteReader();
                        r.Read();
                        name = r.GetString(0); className = r.GetString(1); hp = r.GetInt32(2); max = r.GetInt32(3);
                        level = r.GetInt32(4); spent = r.GetInt32(5); con = r.GetInt32(6);
                    }
                    int hitDie;
                    using (var cmd = new SqlCommand("SELECT " + CharacterSheetSql.HitDieExpr, conn, tx))
                    {
                        cmd.Parameters.Add("@characterId", SqlDbType.Int).Value = req.CharacterId;
                        cmd.Parameters.Add("@className", SqlDbType.NVarChar, 100).Value = className;
                        hitDie = Convert.ToInt32(cmd.ExecuteScalar());
                    }
                    var left = Math.Max(0, level - spent);
                    if (req.Dice < 1 || req.Dice > left)
                        return left == 0 ? "No Hit Dice left. A long rest gives them back." : $"You have {left} Hit {(left == 1 ? "Die" : "Dice")} left";
                    if (req.Rolled < req.Dice || req.Rolled > req.Dice * hitDie)
                        return $"{req.Dice}d{hitDie} rolls between {req.Dice} and {req.Dice * hitDie}";

                    var gain = Math.Max(0, req.Rolled + req.Dice * (int)Math.Floor((con - 10) / 2.0));
                    var wasDown = hp <= 0;
                    hp = max > 0 ? Math.Min(max, hp + gain) : hp + gain;
                    using (var cmd = new SqlCommand(@"UPDATE DndDb.dbo.CharacterSheet SET CurrentHp = @hp, HitDiceSpent = HitDiceSpent + @dice, UpdateTime = @t WHERE CharacterId = @c;
UPDATE DndDb.dbo.PlayerCharacterName SET UpdateTime = @t WHERE Id = @c;", conn, tx))
                    {
                        cmd.Parameters.Add("@hp", SqlDbType.Int).Value = hp;
                        cmd.Parameters.Add("@dice", SqlDbType.Int).Value = req.Dice;
                        cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = NextSheetTime(conn, tx, req.CharacterId);
                        cmd.Parameters.Add("@c", SqlDbType.Int).Value = req.CharacterId;
                        cmd.ExecuteNonQuery();
                    }
                    if (wasDown && hp > 0) ResetDeathSaves(conn, tx, req.SessionId, req.CharacterId);

                    var now = NowMs();
                    var dice = req.Dice == 1 ? "a Hit Die" : $"{req.Dice} Hit Dice";
                    AddEvent(conn, tx, req.SessionId, SessionEventKind.Rest, req.CharacterId, req.UserId, gain,
                        $"{name} spent {dice} and healed {gain} → {hp}/{max}", false, now);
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
                    return "Couldn't spend the Hit Dice";
                }
            }
        }
    }
}
