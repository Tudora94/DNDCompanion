using DndServer.Player.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    public class CharacterSheetSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        const string Columns = @"ClassName, Race, Level, MaxHp, CurrentHp, TempHp, ArmorClass, Speed,
Strength, Dexterity, Constitution, Intelligence, Wisdom, Charisma, Gold, Conditions, Notes, UpdateTime";

        /// <summary>Returns the character's sheet, a default sheet (Exists = false) if none is saved, or null on error.</summary>
        public CharacterSheetModel? GetSheet(int characterId)
        {
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand($"SELECT {Columns} FROM DndDb.dbo.CharacterSheet WHERE CharacterId = @characterId", conn);
                cmd.Parameters.Add("@characterId", SqlDbType.Int).Value = characterId;
                using SqlDataReader reader = cmd.ExecuteReader();
                if (!reader.Read())
                {
                    return new CharacterSheetModel { CharacterId = characterId, Exists = false };
                }
                return new CharacterSheetModel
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
                    UpdateTime = reader.GetInt64(17)
                };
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
        UpdateTime = @updateTime
    WHERE CharacterId = @characterId;

    IF @@ROWCOUNT = 0
        INSERT INTO DndDb.dbo.CharacterSheet (CharacterId, ClassName, Race, Level, MaxHp, CurrentHp, TempHp, ArmorClass, Speed,
            Strength, Dexterity, Constitution, Intelligence, Wisdom, Charisma, Gold, Conditions, Notes, UpdateTime)
        VALUES (@characterId, @className, @race, @level, @maxHp, @currentHp, @tempHp, @armorClass, @speed,
            @str, @dex, @con, @int, @wis, @cha, @gold, @conditions, @notes, @updateTime);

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
                var result = cmd.ExecuteScalar();
                return result != null && result != DBNull.Value;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        public static List<string> SplitConditions(string? stored) =>
            (stored ?? "").Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries).ToList();

        public static string JoinConditions(IEnumerable<string>? conditions) =>
            string.Join(",", (conditions ?? Enumerable.Empty<string>()).Select(c => c.Trim()).Where(c => c.Length > 0).Distinct());
    }
}
