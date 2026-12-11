using DndServer.Player.Models;
using System.Data;
using System.Data.SqlClient;
using System.Text.Json;

namespace DndServer.Dal
{
    /// <summary>Characters made in the creation wizard: the character, its sheet and its build, saved together.</summary>
    public class CharacterBuildSql
    {
        ConnectionsSql connections = new ConnectionsSql();

        /// <summary>
        /// Creates the character, its sheet (at full HP, with its spells) and its build in one transaction. Returns the new character's id, or 0 if
        /// nothing was saved. Validate the request (and that the build's keys exist) first.
        /// </summary>
        public int CreateCharacter(CreateCharacterFromBuildRequest r)
        {
            const string sql = @"SET XACT_ABORT ON;
BEGIN TRANSACTION;
INSERT INTO DndDb.dbo.PlayerCharacterName (UserId, CampaignId, CharacterName, UpdateTime)
VALUES (@userId, NULL, @name, @updateTime);
DECLARE @id int = CAST(SCOPE_IDENTITY() AS int);

INSERT INTO DndDb.dbo.CharacterSheet (CharacterId, ClassName, Race, Level, MaxHp, CurrentHp, TempHp, ArmorClass, Speed,
    Strength, Dexterity, Constitution, Intelligence, Wisdom, Charisma, Gold, Conditions, Notes, Spells, UpdateTime)
VALUES (@id, @className, @race, @level, @maxHp, @maxHp, 0, @armorClass, @speed,
    @str, @dex, @con, @int, @wis, @cha, @gold, '', @notes, @spells, @updateTime);

INSERT INTO DndDb.dbo.CharacterBuild (CharacterId, RulesVersion, ClassKey, BackgroundKey, SpeciesKey, BuildJson, UpdateTime)
VALUES (@id, @rulesVersion, @classKey, @backgroundKey, @speciesKey, @buildJson, @updateTime);
COMMIT;
SELECT @id;";
            try
            {
                var s = r.Sheet;
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                var p = cmd.Parameters;
                p.Add("@userId", SqlDbType.Int).Value = r.UserId;
                p.Add("@name", SqlDbType.VarChar, 255).Value = r.Name.Trim();
                p.Add("@updateTime", SqlDbType.BigInt).Value = r.UpdateTime;
                p.Add("@className", SqlDbType.VarChar, 100).Value = s.ClassName ?? "";
                p.Add("@race", SqlDbType.VarChar, 100).Value = s.Race ?? "";
                p.Add("@level", SqlDbType.Int).Value = s.Level;
                p.Add("@maxHp", SqlDbType.Int).Value = s.MaxHp;
                p.Add("@armorClass", SqlDbType.Int).Value = s.ArmorClass;
                p.Add("@speed", SqlDbType.Int).Value = s.Speed;
                p.Add("@str", SqlDbType.Int).Value = s.Strength;
                p.Add("@dex", SqlDbType.Int).Value = s.Dexterity;
                p.Add("@con", SqlDbType.Int).Value = s.Constitution;
                p.Add("@int", SqlDbType.Int).Value = s.Intelligence;
                p.Add("@wis", SqlDbType.Int).Value = s.Wisdom;
                p.Add("@cha", SqlDbType.Int).Value = s.Charisma;
                p.Add("@gold", SqlDbType.Int).Value = s.Gold;
                p.Add("@notes", SqlDbType.VarChar).Value = s.Notes ?? "";
                var spells = r.Spells ?? new();
                p.Add("@spells", SqlDbType.NVarChar, -1).Value = spells.Count == 0 ? DBNull.Value
                    : JsonSerializer.Serialize(spells.Select(sp => new { key = sp.Key, prepared = sp.Prepared }));
                p.Add("@rulesVersion", SqlDbType.VarChar, 20).Value = r.BuildString("rulesVersion");
                p.Add("@classKey", SqlDbType.VarChar, 100).Value = r.BuildString("classKey");
                p.Add("@backgroundKey", SqlDbType.VarChar, 100).Value = r.BuildString("backgroundKey");
                p.Add("@speciesKey", SqlDbType.VarChar, 100).Value = r.BuildString("speciesKey");
                p.Add("@buildJson", SqlDbType.NVarChar, -1).Value = r.Build!.Value.GetRawText();
                var result = cmd.ExecuteScalar();
                return result == null || result == DBNull.Value ? 0 : Convert.ToInt32(result);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return 0;
            }
        }

        /// <summary>The character's build, null if it has none (made without the wizard), or throws on error.</summary>
        public CharacterBuildModel? GetBuild(int characterId)
        {
            const string sql = @"SELECT RulesVersion, ClassKey, BackgroundKey, SpeciesKey, BuildJson, UpdateTime
FROM DndDb.dbo.CharacterBuild WHERE CharacterId = @characterId";
            using SqlConnection conn = new SqlConnection();
            connections.SqlOpenConnection(conn);
            using SqlCommand cmd = new SqlCommand(sql, conn);
            cmd.Parameters.Add("@characterId", SqlDbType.Int).Value = characterId;
            using SqlDataReader reader = cmd.ExecuteReader();
            if (!reader.Read()) return null;
            using var build = JsonDocument.Parse(reader.GetString(4));
            return new CharacterBuildModel
            {
                CharacterId = characterId,
                RulesVersion = reader.GetString(0),
                ClassKey = reader.GetString(1),
                BackgroundKey = reader.GetString(2),
                SpeciesKey = reader.GetString(3),
                Build = build.RootElement.Clone(),
                UpdateTime = reader.GetInt64(5)
            };
        }
    }
}
