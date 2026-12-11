using DndServer.Player.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    public class CharacterSheetSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        const string Columns = @"ClassName, Race, Level, MaxHp, CurrentHp, TempHp, ArmorClass, Speed,
Strength, Dexterity, Constitution, Intelligence, Wisdom, Charisma, Gold, Conditions, Notes, UpdateTime,
HitDiceSpent, Copper, Silver, Electrum, Platinum, Proficiencies, SpellSlotsUsed, Spells";

        // The class's level table for the character's level (#135): the build's class, else a class whose name matches
        // the sheet's, as for the Hit Die.
        const string ClassLevelSql = ClassLevelQuery;

        /// <summary>The class-level entry's JSON as a query of @characterId, @className and @level; the live session inlines it.</summary>
        public const string ClassLevelQuery = @"SELECT TOP 1 L.DataJson FROM DndDb.dbo.RulesEntry AS L
JOIN (
    SELECT 1 AS Pick, B.RulesVersion, B.ClassKey FROM DndDb.dbo.CharacterBuild AS B WHERE B.CharacterId = @characterId
    UNION ALL
    SELECT 2, E.RulesVersion, E.EntryKey FROM DndDb.dbo.RulesEntry AS E WHERE E.Kind = 'class' AND E.Name = @className
) AS K ON L.RulesVersion = K.RulesVersion AND L.Kind = 'class-level' AND L.EntryKey = K.ClassKey + '-' + CAST(@level AS varchar(3))
ORDER BY K.Pick, L.RulesVersion DESC";

        // The class's Hit Die: from the character's build, else a class whose name matches the sheet's, else 8.
        const string HitDieSql = "SELECT " + HitDieExpr;

        /// <summary>The Hit Die as a SQL expression of @characterId and @className; the live session inlines it.</summary>
        public const string HitDieExpr = @"COALESCE(
    (SELECT TRY_CAST(JSON_VALUE(E.DataJson, '$.hitDie') AS int) FROM DndDb.dbo.CharacterBuild AS B
        JOIN DndDb.dbo.RulesEntry AS E ON E.RulesVersion = B.RulesVersion AND E.Kind = 'class' AND E.EntryKey = B.ClassKey
        WHERE B.CharacterId = @characterId),
    (SELECT TOP 1 TRY_CAST(JSON_VALUE(E.DataJson, '$.hitDie') AS int) FROM DndDb.dbo.RulesEntry AS E
        WHERE E.Kind = 'class' AND E.Name = @className ORDER BY E.RulesVersion DESC),
    8)";

        /// <summary>Returns the character's sheet, a default sheet (Exists = false) if none is saved, or null on error.</summary>
        public CharacterSheetModel? GetSheet(int characterId)
        {
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                CharacterSheetModel sheet;
                string? spellsJson = null;
                using (SqlCommand cmd = new SqlCommand($"SELECT {Columns} FROM DndDb.dbo.CharacterSheet WHERE CharacterId = @characterId", conn))
                {
                    cmd.Parameters.Add("@characterId", SqlDbType.Int).Value = characterId;
                    using SqlDataReader reader = cmd.ExecuteReader();
                    sheet = !reader.Read()
                        ? new CharacterSheetModel { CharacterId = characterId, Exists = false }
                        : new CharacterSheetModel
                        {
                            CharacterId = characterId,
                            Exists = true,
                            ClassName = reader.GetString(0),
                            Race = reader.GetString(1),
                            Level = reader.GetInt32(2),
                            MaxHp = reader.GetInt32(3),
                            CurrentHp = reader.GetInt32(4),
                            TempHp = reader.GetInt32(5),
                            ArmorClass = reader.GetInt32(6),
                            Speed = reader.GetInt32(7),
                            Strength = reader.GetInt32(8),
                            Dexterity = reader.GetInt32(9),
                            Constitution = reader.GetInt32(10),
                            Intelligence = reader.GetInt32(11),
                            Wisdom = reader.GetInt32(12),
                            Charisma = reader.GetInt32(13),
                            Gold = reader.GetInt32(14),
                            Conditions = SplitConditions(reader.GetString(15)),
                            Notes = reader.GetString(16),
                            UpdateTime = reader.GetInt64(17),
                            HitDiceSpent = reader.GetInt32(18),
                            Copper = reader.GetInt32(19),
                            Silver = reader.GetInt32(20),
                            Electrum = reader.GetInt32(21),
                            Platinum = reader.GetInt32(22),
                            Proficiencies = reader.IsDBNull(23) ? null : SplitConditions(reader.GetString(23)),
                            SpellSlotsUsed = SpellSlotInfo.ParseUsed(reader.IsDBNull(24) ? null : reader.GetString(24)),
                        };
                    if (sheet.Exists && !reader.IsDBNull(25)) spellsJson = reader.GetString(25);
                }
                using (SqlCommand cmd = new SqlCommand(HitDieSql, conn))
                {
                    cmd.Parameters.Add("@characterId", SqlDbType.Int).Value = characterId;
                    cmd.Parameters.Add("@className", SqlDbType.NVarChar).Value = sheet.ClassName ?? "";
                    sheet.HitDie = Convert.ToInt32(cmd.ExecuteScalar());
                }
                var slots = SpellSlots(conn, null, characterId, sheet.ClassName, sheet.Level);
                sheet.SpellSlots = slots.Slots;
                sheet.PactMagic = slots.PactMagic;
                sheet.SpellcastingClass = slots.ClassKey;
                sheet.CantripsKnown = slots.Cantrips;
                sheet.PreparedSpells = slots.Prepared;
                sheet.Spells = SpellsWithNames(conn, null, ParseSpells(spellsJson));
                // Spent never shows above what the class has (after a level down, say).
                sheet.SpellSlotsUsed = SpellSlotInfo.ParseUsed(slots.FormatUsed(sheet.SpellSlotsUsed ?? SpellSlotInfo.None()));
                return sheet;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>
        /// Creates or replaces the sheet of a character the user owns, and stamps the character's UpdateTime
        /// so the DM's party list re-syncs. Returns false if the user doesn't own the character.
        /// </summary>
        public bool SaveSheet(UpdateCharacterSheetRequest r)
        {
            const string sql = @"SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF EXISTS (SELECT 1 FROM DndDb.dbo.PlayerCharacterName WHERE Id = @characterId AND UserId = @userId)
BEGIN
    UPDATE DndDb.dbo.CharacterSheet SET
        ClassName = @className, Race = @race, Level = @level, MaxHp = @maxHp, CurrentHp = @currentHp, TempHp = @tempHp,
        ArmorClass = @armorClass, Speed = @speed, Strength = @str, Dexterity = @dex, Constitution = @con,
        Intelligence = @int, Wisdom = @wis, Charisma = @cha, Gold = @gold, Conditions = @conditions, Notes = @notes,
        UpdateTime = @updateTime, HitDiceSpent = ISNULL(@hitDiceSpent, HitDiceSpent), Copper = ISNULL(@cp, Copper),
        Silver = ISNULL(@sp, Silver), Electrum = ISNULL(@ep, Electrum), Platinum = ISNULL(@pp, Platinum),
        Proficiencies = CASE WHEN @profSent = 1 THEN @proficiencies ELSE Proficiencies END,
        SpellSlotsUsed = CASE WHEN @slotsSent = 1 THEN @slotsUsed ELSE SpellSlotsUsed END
    WHERE CharacterId = @characterId;

    IF @@ROWCOUNT = 0
        INSERT INTO DndDb.dbo.CharacterSheet (CharacterId, ClassName, Race, Level, MaxHp, CurrentHp, TempHp, ArmorClass, Speed,
            Strength, Dexterity, Constitution, Intelligence, Wisdom, Charisma, Gold, Conditions, Notes, UpdateTime,
            HitDiceSpent, Copper, Silver, Electrum, Platinum, Proficiencies, SpellSlotsUsed)
        VALUES (@characterId, @className, @race, @level, @maxHp, @currentHp, @tempHp, @armorClass, @speed,
            @str, @dex, @con, @int, @wis, @cha, @gold, @conditions, @notes, @updateTime,
            ISNULL(@hitDiceSpent, 0), ISNULL(@cp, 0), ISNULL(@sp, 0), ISNULL(@ep, 0), ISNULL(@pp, 0), @proficiencies, @slotsUsed);

    UPDATE DndDb.dbo.PlayerCharacterName SET UpdateTime = @updateTime WHERE Id = @characterId;
    SELECT 1;
END
COMMIT;";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                var p = cmd.Parameters;
                p.Add("@characterId", SqlDbType.Int).Value = r.CharacterId;
                p.Add("@userId", SqlDbType.Int).Value = r.UserId;
                p.Add("@className", SqlDbType.VarChar).Value = r.ClassName ?? "";
                p.Add("@race", SqlDbType.VarChar).Value = r.Race ?? "";
                p.Add("@level", SqlDbType.Int).Value = r.Level;
                p.Add("@maxHp", SqlDbType.Int).Value = r.MaxHp;
                p.Add("@currentHp", SqlDbType.Int).Value = r.CurrentHp;
                p.Add("@tempHp", SqlDbType.Int).Value = r.TempHp;
                p.Add("@armorClass", SqlDbType.Int).Value = r.ArmorClass;
                p.Add("@speed", SqlDbType.Int).Value = r.Speed;
                p.Add("@str", SqlDbType.Int).Value = r.Strength;
                p.Add("@dex", SqlDbType.Int).Value = r.Dexterity;
                p.Add("@con", SqlDbType.Int).Value = r.Constitution;
                p.Add("@int", SqlDbType.Int).Value = r.Intelligence;
                p.Add("@wis", SqlDbType.Int).Value = r.Wisdom;
                p.Add("@cha", SqlDbType.Int).Value = r.Charisma;
                p.Add("@gold", SqlDbType.Int).Value = r.Gold;
                p.Add("@conditions", SqlDbType.VarChar).Value = JoinConditions(r.Conditions);
                p.Add("@notes", SqlDbType.VarChar).Value = r.Notes ?? "";
                p.Add("@updateTime", SqlDbType.BigInt).Value = r.UpdateTime;
                p.Add("@hitDiceSpent", SqlDbType.Int).Value = (object?)r.HitDiceSpent ?? DBNull.Value;
                p.Add("@cp", SqlDbType.Int).Value = (object?)r.Copper ?? DBNull.Value;
                p.Add("@sp", SqlDbType.Int).Value = (object?)r.Silver ?? DBNull.Value;
                p.Add("@ep", SqlDbType.Int).Value = (object?)r.Electrum ?? DBNull.Value;
                p.Add("@pp", SqlDbType.Int).Value = (object?)r.Platinum ?? DBNull.Value;
                p.Add("@proficiencies", SqlDbType.VarChar).Value = r.Proficiencies == null ? DBNull.Value : JoinConditions(r.Proficiencies);
                p.Add("@profSent", SqlDbType.Bit).Value = r.Proficiencies != null;
                // Stored as sent (validated 0-9); reading it back clamps to the class's slots.
                var slotsUsed = r.SpellSlotsUsed == null || r.SpellSlotsUsed.All(n => n == 0) ? null : string.Join(",", r.SpellSlotsUsed);
                p.Add("@slotsUsed", SqlDbType.VarChar, 40).Value = (object?)slotsUsed ?? DBNull.Value;
                p.Add("@slotsSent", SqlDbType.Bit).Value = r.SpellSlotsUsed != null;
                var result = cmd.ExecuteScalar();
                return result != null && result != DBNull.Value;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        /// <summary>The class's spell slots at [level] (#135); none if the class has no spellcasting or isn't known.</summary>
        public static SpellSlotInfo SpellSlots(SqlConnection conn, SqlTransaction? tx, int characterId, string? className, int level)
        {
            using var cmd = new SqlCommand(ClassLevelSql, conn, tx);
            cmd.Parameters.Add("@characterId", SqlDbType.Int).Value = characterId;
            cmd.Parameters.Add("@className", SqlDbType.NVarChar, 100).Value = className ?? "";
            cmd.Parameters.Add("@level", SqlDbType.Int).Value = Math.Clamp(level, 1, 20);
            return ParseSpellSlots(cmd.ExecuteScalar() as string);
        }

        /// <summary>Reads spellcasting.slots and spellcasting.pactMagic from a class-level entry's JSON.</summary>
        public static SpellSlotInfo ParseSpellSlots(string? json)
        {
            var info = new SpellSlotInfo();
            if (string.IsNullOrEmpty(json)) return info;
            try
            {
                using var doc = System.Text.Json.JsonDocument.Parse(json);
                if (doc.RootElement.TryGetProperty("class", out var cls) && cls.ValueKind == System.Text.Json.JsonValueKind.String)
                    info.ClassKey = cls.GetString();
                if (!doc.RootElement.TryGetProperty("spellcasting", out var sc) || sc.ValueKind != System.Text.Json.JsonValueKind.Object) return info;
                if (sc.TryGetProperty("slots", out var slots) && slots.ValueKind == System.Text.Json.JsonValueKind.Array)
                {
                    var i = 0;
                    foreach (var n in slots.EnumerateArray())
                    {
                        if (i >= 9) break;
                        info.Slots[i++] = n.TryGetInt32(out var v) ? Math.Clamp(v, 0, 9) : 0;
                    }
                }
                info.PactMagic = sc.TryGetProperty("pactMagic", out var pact) && pact.ValueKind == System.Text.Json.JsonValueKind.True;
                info.Cantrips = sc.TryGetProperty("cantrips", out var c) && c.TryGetInt32(out var cv) ? Math.Max(0, cv) : 0;
                info.Prepared = sc.TryGetProperty("prepared", out var p) && p.TryGetInt32(out var pv) ? Math.Max(0, pv) : 0;
            }
            catch (System.Text.Json.JsonException) { }
            return info;
        }

        /// <summary>
        /// Sets how many slots of one spell level are spent, never more than the class has. Stamps the sheet and the
        /// character so other apps re-sync. Returns null on success, or what went wrong.
        /// </summary>
        public string? SetSpellSlotsUsed(SetSpellSlotsUsedRequest r)
        {
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using var tx = conn.BeginTransaction();
                string className; int level; string? stored; long updateTime;
                using (var cmd = new SqlCommand("SELECT ClassName, Level, SpellSlotsUsed, UpdateTime FROM DndDb.dbo.CharacterSheet WITH (UPDLOCK) WHERE CharacterId = @c", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = r.CharacterId;
                    using var reader = cmd.ExecuteReader();
                    if (!reader.Read()) return "Fill in the character sheet first";
                    className = reader.GetString(0); level = reader.GetInt32(1);
                    stored = reader.IsDBNull(2) ? null : reader.GetString(2); updateTime = reader.GetInt64(3);
                }
                var slots = SpellSlots(conn, tx, r.CharacterId, className, level);
                if (slots.Slots[r.Level - 1] == 0) return $"This character has no level {r.Level} spell slots";
                var used = SpellSlotInfo.ParseUsed(stored);
                used[r.Level - 1] = r.Used;
                var now = Math.Max(DateTimeOffset.UtcNow.ToUnixTimeSeconds(), updateTime + 1);
                using (var cmd = new SqlCommand(@"UPDATE DndDb.dbo.CharacterSheet SET SpellSlotsUsed = @used, UpdateTime = @t WHERE CharacterId = @c;
UPDATE DndDb.dbo.PlayerCharacterName SET UpdateTime = @t WHERE Id = @c;", conn, tx))
                {
                    cmd.Parameters.Add("@used", SqlDbType.VarChar, 40).Value = (object?)slots.FormatUsed(used) ?? DBNull.Value;
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = now;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = r.CharacterId;
                    cmd.ExecuteNonQuery();
                }
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't save the spell slots";
            }
        }

        /// <summary>Reads CharacterSheet.Spells ([{"key","prepared"}]); null or nonsense reads as none.</summary>
        public static List<CharacterSpellChoice> ParseSpells(string? json)
        {
            if (string.IsNullOrEmpty(json)) return new();
            try
            {
                return System.Text.Json.JsonSerializer.Deserialize<List<CharacterSpellChoice>>(json,
                    new System.Text.Json.JsonSerializerOptions { PropertyNameCaseInsensitive = true }) ?? new();
            }
            catch (System.Text.Json.JsonException) { return new(); }
        }

        /// <summary>
        /// The SRD spells (RulesEntry kind 'spell', the newest rules version with each key) with these keys: key to
        /// name and level. Keys that aren't spells are left out.
        /// </summary>
        static Dictionary<string, (string name, int level)> SpellEntries(SqlConnection conn, SqlTransaction? tx, IEnumerable<string> keys)
        {
            var found = new Dictionary<string, (string, int)>();
            var list = keys.Distinct().ToList();
            if (list.Count == 0) return found;
            using var cmd = new SqlCommand(@"SELECT EntryKey, Name, TRY_CAST(JSON_VALUE(DataJson, '$.level') AS int)
FROM DndDb.dbo.RulesEntry WHERE Kind = 'spell' AND EntryKey IN (SELECT value FROM OPENJSON(@keys))
ORDER BY RulesVersion DESC", conn, tx);
            cmd.Parameters.Add("@keys", SqlDbType.NVarChar, -1).Value = System.Text.Json.JsonSerializer.Serialize(list);
            using var reader = cmd.ExecuteReader();
            while (reader.Read())
            {
                var key = reader.GetString(0);
                if (!found.ContainsKey(key)) found[key] = (reader.GetString(1), reader.IsDBNull(2) ? 0 : reader.GetInt32(2));
            }
            return found;
        }

        /// <summary>The chosen spells with their names and levels, cantrips first, then by level and name.</summary>
        static List<CharacterSpell> SpellsWithNames(SqlConnection conn, SqlTransaction? tx, List<CharacterSpellChoice> chosen)
        {
            var entries = SpellEntries(conn, tx, chosen.Select(c => c.Key));
            return chosen.Where(c => entries.ContainsKey(c.Key))
                .GroupBy(c => c.Key).Select(g => g.First())
                .Select(c => new CharacterSpell { Key = c.Key, Name = entries[c.Key].name, Level = entries[c.Key].level, Prepared = c.Prepared || entries[c.Key].level == 0 })
                .OrderBy(s => s.Level).ThenBy(s => s.Name).ToList();
        }

        /// <summary>The first of these keys that isn't an SRD spell, or null if they all are. Throws on a database error.</summary>
        public string? FirstUnknownSpell(List<string> keys)
        {
            using SqlConnection conn = new SqlConnection();
            connections.SqlOpenConnection(conn);
            var entries = SpellEntries(conn, null, keys);
            return keys.FirstOrDefault(k => !entries.ContainsKey(k));
        }

        /// <summary>
        /// Replaces the character's spells (#136). Every key must be an SRD spell. Stamps the sheet and the character so
        /// other apps re-sync. Returns null on success, or what went wrong.
        /// </summary>
        public string? SetCharacterSpells(SetCharacterSpellsRequest r)
        {
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using var tx = conn.BeginTransaction();
                long updateTime;
                using (var cmd = new SqlCommand("SELECT UpdateTime FROM DndDb.dbo.CharacterSheet WITH (UPDLOCK) WHERE CharacterId = @c", conn, tx))
                {
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = r.CharacterId;
                    var t = cmd.ExecuteScalar();
                    if (t == null) return "Fill in the character sheet first";
                    updateTime = Convert.ToInt64(t);
                }
                var entries = SpellEntries(conn, tx, r.Spells.Select(s => s.Key));
                var unknown = r.Spells.FirstOrDefault(s => !entries.ContainsKey(s.Key));
                if (unknown != null) return $"\"{unknown.Key}\" isn't a spell in the rules";
                var stored = r.Spells.Count == 0 ? null : System.Text.Json.JsonSerializer.Serialize(
                    r.Spells.Select(s => new { key = s.Key, prepared = s.Prepared || entries[s.Key].level == 0 }));
                var now = Math.Max(DateTimeOffset.UtcNow.ToUnixTimeSeconds(), updateTime + 1);
                using (var cmd = new SqlCommand(@"UPDATE DndDb.dbo.CharacterSheet SET Spells = @s, UpdateTime = @t WHERE CharacterId = @c;
UPDATE DndDb.dbo.PlayerCharacterName SET UpdateTime = @t WHERE Id = @c;", conn, tx))
                {
                    cmd.Parameters.Add("@s", SqlDbType.NVarChar, -1).Value = (object?)stored ?? DBNull.Value;
                    cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = now;
                    cmd.Parameters.Add("@c", SqlDbType.Int).Value = r.CharacterId;
                    cmd.ExecuteNonQuery();
                }
                tx.Commit();
                return null;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return "Couldn't save the spells";
            }
        }

        /// <summary>Fills in whether the GM has awarded a level that hasn't been taken yet. (GetSheet fills in the Hit Die.)</summary>
        public void AddLevelInfo(CharacterSheetModel sheet)
        {
            const string sql = "SELECT LevelUpPending FROM DndDb.dbo.PlayerCharacterName WHERE Id = @characterId";
            using SqlConnection conn = new SqlConnection();
            connections.SqlOpenConnection(conn);
            using SqlCommand cmd = new SqlCommand(sql, conn);
            cmd.Parameters.Add("@characterId", SqlDbType.Int).Value = sheet.CharacterId;
            sheet.LevelUpPending = cmd.ExecuteScalar() is bool pending && pending;
        }

        /// <summary>
        /// Saves a level up, only if the level is still waiting and the sheet hasn't changed level meanwhile. Clears the
        /// waiting level and stamps the character so the GM's party list re-syncs.
        /// </summary>
        public bool SaveLevelUp(int characterId, int fromLevel, LevelUpResult r, long updateTime, string? spellsJson = null)
        {
            const string sql = @"SET XACT_ABORT ON;
BEGIN TRANSACTION;
UPDATE S SET Level = @level, MaxHp = @maxHp, CurrentHp = @currentHp, Strength = @str, Dexterity = @dex, Constitution = @con,
    Intelligence = @int, Wisdom = @wis, Charisma = @cha, Spells = COALESCE(@spells, S.Spells), UpdateTime = @updateTime
FROM DndDb.dbo.CharacterSheet AS S JOIN DndDb.dbo.PlayerCharacterName AS P ON P.Id = S.CharacterId
WHERE S.CharacterId = @characterId AND S.Level = @fromLevel AND P.LevelUpPending = 1;
IF @@ROWCOUNT = 1
BEGIN
    UPDATE DndDb.dbo.PlayerCharacterName SET LevelUpPending = 0, UpdateTime = @updateTime WHERE Id = @characterId;
    SELECT 1;
END
COMMIT;";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                var p = cmd.Parameters;
                p.Add("@characterId", SqlDbType.Int).Value = characterId;
                p.Add("@fromLevel", SqlDbType.Int).Value = fromLevel;
                p.Add("@level", SqlDbType.Int).Value = r.Level;
                p.Add("@maxHp", SqlDbType.Int).Value = r.MaxHp;
                p.Add("@currentHp", SqlDbType.Int).Value = r.CurrentHp;
                p.Add("@str", SqlDbType.Int).Value = r.Strength;
                p.Add("@dex", SqlDbType.Int).Value = r.Dexterity;
                p.Add("@con", SqlDbType.Int).Value = r.Constitution;
                p.Add("@int", SqlDbType.Int).Value = r.Intelligence;
                p.Add("@wis", SqlDbType.Int).Value = r.Wisdom;
                p.Add("@cha", SqlDbType.Int).Value = r.Charisma;
                p.Add("@updateTime", SqlDbType.BigInt).Value = updateTime;
                p.Add("@spells", SqlDbType.NVarChar, -1).Value = (object?)spellsJson ?? DBNull.Value;
                var result = cmd.ExecuteScalar();
                return result != null && result != DBNull.Value;
            }
            catch
            {
                return false;
            }
        }

        public static List<string> SplitConditions(string? stored) =>
            (stored ?? "").Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries).ToList();

        public static string JoinConditions(IEnumerable<string>? conditions) =>
            string.Join(",", (conditions ?? Enumerable.Empty<string>()).Select(c => c.Trim()).Where(c => c.Length > 0).Distinct());
    }
}
