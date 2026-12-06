namespace DndServer.Player.Models
{
    /// <summary>The fields of a character sheet that the player can edit.</summary>
    public class CharacterSheetFields
    {
        public int CharacterId { get; set; }
        public string ClassName { get; set; } = "";
        public string Race { get; set; } = "";
        public int Level { get; set; } = 1;
        public int MaxHp { get; set; }
        public int CurrentHp { get; set; }
        public int TempHp { get; set; }
        public int ArmorClass { get; set; } = 10;
        public int Speed { get; set; } = 30;
        public int Strength { get; set; } = 10;
        public int Dexterity { get; set; } = 10;
        public int Constitution { get; set; } = 10;
        public int Intelligence { get; set; } = 10;
        public int Wisdom { get; set; } = 10;
        public int Charisma { get; set; } = 10;
        public int Gold { get; set; }
        /// <summary>Condition names, e.g. "Poisoned", "Prone".</summary>
        public List<string> Conditions { get; set; } = new List<string>();
        public string Notes { get; set; } = "";
        // The fields below were added in #185. When saving, null means "not sent" (an older app) and keeps what's stored.
        /// <summary>Hit Dice spent on short rests (0 to Level).</summary>
        public int? HitDiceSpent { get; set; }
        public int? Copper { get; set; }
        public int? Silver { get; set; }
        public int? Electrum { get; set; }
        public int? Platinum { get; set; }
        /// <summary>
        /// Proficiencies set by hand: keys such as "save:wis", "skill:arcana", "expertise:stealth". On a sheet, null means
        /// none have been set by hand, so the app uses the character's build.
        /// </summary>
        public List<string>? Proficiencies { get; set; }

        /// <summary>Returns a description of the first invalid value, or null if everything is in range.</summary>
        public string? Validate()
        {
            if (Level < 1 || Level > 20) return "Level must be between 1 and 20";
            foreach (var (name, score) in new[] { ("Strength", Strength), ("Dexterity", Dexterity), ("Constitution", Constitution),
                                                   ("Intelligence", Intelligence), ("Wisdom", Wisdom), ("Charisma", Charisma) })
            {
                if (score < 1 || score > 30) return $"{name} must be between 1 and 30";
            }
            if (MaxHp < 0 || MaxHp > 9999) return "Max HP must be between 0 and 9999";
            if (CurrentHp < 0 || CurrentHp > 9999) return "Current HP must be between 0 and 9999";
            if (TempHp < 0 || TempHp > 9999) return "Temporary HP must be between 0 and 9999";
            if (ArmorClass < 0 || ArmorClass > 50) return "AC must be between 0 and 50";
            if (Speed < 0 || Speed > 500) return "Speed must be between 0 and 500";
            if (Gold < 0 || (Copper ?? 0) < 0 || (Silver ?? 0) < 0 || (Electrum ?? 0) < 0 || (Platinum ?? 0) < 0) return "Coins can't be negative";
            if (HitDiceSpent < 0 || HitDiceSpent > Level) return "Hit Dice spent must be between 0 and the character's level";
            if (Proficiencies != null)
            {
                if (Proficiencies.Any(p => !System.Text.RegularExpressions.Regex.IsMatch(p ?? "", "^(save|skill|expertise):[a-z-]{2,30}$")))
                    return "Unknown proficiency";
                if (string.Join(",", Proficiencies).Length > 1000) return "Too many proficiencies";
            }
            if ((ClassName ?? "").Length > 100 || (Race ?? "").Length > 100) return "Class and race must be 100 characters or fewer";
            if (string.Join(",", Conditions ?? new List<string>()).Length > 500) return "Too many conditions";
            if ((Conditions ?? new List<string>()).Any(c => c.Contains(','))) return "Condition names can't contain commas";
            return null;
        }
    }

    public class CharacterSheetModel : CharacterSheetFields
    {
        public long UpdateTime { get; set; }
        /// <summary>False if the character has no saved sheet yet (the values are defaults).</summary>
        public bool Exists { get; set; }
        /// <summary>The GM has awarded a level that hasn't been taken yet.</summary>
        public bool LevelUpPending { get; set; }
        /// <summary>The class's Hit Die (from the character's build, else its class name; 8 if unknown).</summary>
        public int HitDie { get; set; } = 8;
    }

    public class UpdateCharacterSheetRequest : CharacterSheetFields
    {
        public int UserId { get; set; }
        public long UpdateTime { get; set; }
    }

    public class GetCharacterSheetResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public CharacterSheetModel? Sheet { get; set; }
    }
}
