using DndServer.Player.Models;

namespace DndServer.Player.Services
{
    /// <summary>
    /// The rules for taking a level the GM has awarded (SRD 5.2.1): hit points, then an Ability Score Improvement
    /// at the levels that give one. Feats other than the improvement, and new spells, aren't offered yet (#135, #136).
    /// The app mirrors this in LevelUpLogic.kt.
    /// </summary>
    public static class LevelUpRules
    {
        public static readonly string[] Abilities = { "str", "dex", "con", "int", "wis", "cha" };

        public static int Modifier(int score) => (int)Math.Floor((score - 10) / 2.0);

        /// <summary>The hit points a level gives with the average: half the die plus one.</summary>
        public static int AverageRoll(int hitDie) => hitDie / 2 + 1;

        /// <summary>True if reaching this level gives an Ability Score Improvement (a feat) to this class.</summary>
        public static bool GivesFeat(string className, int level)
        {
            if (level == 4 || level == 8 || level == 12 || level == 16 || level == 19) return true;
            var c = (className ?? "").Trim().ToLowerInvariant();
            if (c.Contains("fighter") && (level == 6 || level == 14)) return true;
            if (c.Contains("rogue") && level == 10) return true;
            return false;
        }

        /// <summary>
        /// Works out the sheet after the level. Returns an error message, or null with the new values in <paramref name="result"/>.
        /// </summary>
        public static string? Apply(CharacterSheetModel sheet, int hitDie, LevelUpRequest request, out LevelUpResult result)
        {
            result = new LevelUpResult();
            if (sheet.Level >= 20) return "This character is already level 20";
            var newLevel = sheet.Level + 1;

            int roll;
            if (request.HpMethod == "average") roll = AverageRoll(hitDie);
            else if (request.HpMethod == "roll")
            {
                if (request.HpRoll < 1 || request.HpRoll > hitDie) return $"The roll must be between 1 and {hitDie}";
                roll = request.HpRoll;
            }
            else return "Choose average or roll for hit points";

            var scores = new Dictionary<string, int>
            {
                ["str"] = sheet.Strength, ["dex"] = sheet.Dexterity, ["con"] = sheet.Constitution,
                ["int"] = sheet.Intelligence, ["wis"] = sheet.Wisdom, ["cha"] = sheet.Charisma,
            };
            var increases = request.Increases ?? new Dictionary<string, int>();
            if (increases.Keys.Any(k => !scores.ContainsKey(k))) return "Unknown ability";
            if (increases.Values.Any(v => v < 0 || v > 2)) return "An ability can go up by 1 or 2";
            var points = increases.Values.Sum();
            if (GivesFeat(sheet.ClassName, newLevel))
            {
                if (points != 2) return "Spend both Ability Score Improvement points";
            }
            else if (points != 0) return "This level doesn't give an Ability Score Improvement";

            var oldCon = Modifier(sheet.Constitution);
            foreach (var (k, v) in increases)
            {
                if (scores[k] + v > 20) return "20 is the most for any score";
                scores[k] += v;
            }
            var newCon = Modifier(scores["con"]);

            // The new level's hit points, and one more for every level if the Constitution modifier went up.
            var gain = Math.Max(1, roll + oldCon) + Math.Max(0, newCon - oldCon) * newLevel;

            result.Level = newLevel;
            result.HpGain = gain;
            result.MaxHp = sheet.MaxHp + gain;
            result.CurrentHp = sheet.CurrentHp + gain;
            result.Strength = scores["str"]; result.Dexterity = scores["dex"]; result.Constitution = scores["con"];
            result.Intelligence = scores["int"]; result.Wisdom = scores["wis"]; result.Charisma = scores["cha"];
            return null;
        }
    }
}
