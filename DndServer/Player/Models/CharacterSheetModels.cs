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
        /// <summary>
        /// Spell slots spent at each spell level, 1 to 9 (#135). When saving, null keeps what's stored: the app sends it only
        /// for a long rest (all zeros). Spending one slot uses SetSpellSlotsUsed, so a sheet save can't undo a tap.
        /// </summary>
        public List<int>? SpellSlotsUsed { get; set; }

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
            if (SpellSlotsUsed != null && (SpellSlotsUsed.Count != 9 || SpellSlotsUsed.Any(n => n < 0 || n > 9)))
                return "Spell slots spent must be nine numbers from 0 to 9";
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
        /// <summary>
        /// How many spell slots the class has at each spell level, 1 to 9, at the character's level (#135): from the
        /// class's level table. All zeros for a class without spellcasting, or one the server doesn't know.
        /// </summary>
        public List<int> SpellSlots { get; set; } = SpellSlotInfo.None();
        /// <summary>Warlock Pact Magic: the slots come back on a short rest as well as a long one.</summary>
        public bool PactMagic { get; set; }
        /// <summary>
        /// The key of the class whose level table gave the slots (e.g. "wizard"), for the spell list and spellcasting
        /// ability (#136). Null when the server doesn't know the class.
        /// </summary>
        public string? SpellcastingClass { get; set; }
        /// <summary>How many cantrips the class knows at this level (0 without spellcasting).</summary>
        public int CantripsKnown { get; set; }
        /// <summary>How many level 1+ spells the class can have prepared at this level.</summary>
        public int PreparedSpells { get; set; }
        /// <summary>The spells the character has chosen (#136), cantrips first, then by level and name.</summary>
        public List<CharacterSpell> Spells { get; set; } = new();
    }

    /// <summary>One of a character's spells: an SRD spell (RulesEntry kind 'spell') and whether it's prepared.</summary>
    public class CharacterSpell
    {
        public string Key { get; set; } = "";
        /// <summary>From the rules; filled in by the server.</summary>
        public string Name { get; set; } = "";
        /// <summary>0 for a cantrip; filled in by the server.</summary>
        public int Level { get; set; }
        /// <summary>Prepared (or, for a cantrip, known). A Wizard's other spells are in their spellbook.</summary>
        public bool Prepared { get; set; }
    }

    /// <summary>Replaces a character's spells (#136). The character's owner or GM can.</summary>
    public class SetCharacterSpellsRequest
    {
        public int UserId { get; set; }
        public int CharacterId { get; set; }
        /// <summary>Each spell's key and whether it's prepared; at most 100, no repeats.</summary>
        public List<CharacterSpellChoice> Spells { get; set; } = new();
    }

    public class CharacterSpellChoice
    {
        public string Key { get; set; } = "";
        public bool Prepared { get; set; }
    }

    /// <summary>A class's spell slots at one level, from its RulesEntry class-level table.</summary>
    public class SpellSlotInfo
    {
        public List<int> Slots { get; set; } = None();
        public bool PactMagic { get; set; }
        /// <summary>The class-level entry's class key, cantrips known and prepared spells (#136).</summary>
        public string? ClassKey { get; set; }
        public int Cantrips { get; set; }
        public int Prepared { get; set; }

        public static List<int> None() => new List<int>(new int[9]);

        /// <summary>Reads "1,0,2,..." (spent per level) into nine numbers; null or nonsense reads as none spent.</summary>
        public static List<int> ParseUsed(string? stored)
        {
            var used = None();
            if (string.IsNullOrEmpty(stored)) return used;
            var parts = stored.Split(',');
            for (var i = 0; i < 9 && i < parts.Length; i++)
                if (int.TryParse(parts[i], out var n)) used[i] = Math.Clamp(n, 0, 9);
            return used;
        }

        /// <summary>Spent slots never above the class's slots; null when none are spent, which is how the column stores it.</summary>
        public string? FormatUsed(IList<int> used)
        {
            var clamped = Enumerable.Range(0, 9).Select(i => Math.Clamp(i < used.Count ? used[i] : 0, 0, Slots[i])).ToList();
            return clamped.All(n => n == 0) ? null : string.Join(",", clamped);
        }
    }

    /// <summary>Spends or gets back spell slots at one level (#135). The character's owner or GM can.</summary>
    public class SetSpellSlotsUsedRequest
    {
        public int UserId { get; set; }
        public int CharacterId { get; set; }
        /// <summary>The spell level, 1 to 9.</summary>
        public int Level { get; set; }
        /// <summary>How many of that level's slots are now spent.</summary>
        public int Used { get; set; }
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
