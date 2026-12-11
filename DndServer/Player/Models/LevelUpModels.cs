namespace DndServer.Player.Models
{
    public class LevelUpRequest
    {
        public int UserId { get; set; }
        public int CharacterId { get; set; }
        public long UpdateTime { get; set; }
        /// <summary>"average" or "roll".</summary>
        public string HpMethod { get; set; } = "";
        /// <summary>What the player rolled on the Hit Die, when HpMethod is "roll".</summary>
        public int HpRoll { get; set; }
        /// <summary>Ability Score Improvement points by ability ("str", "dex", ...). Empty at levels without one.</summary>
        public Dictionary<string, int>? Increases { get; set; }
        /// <summary>Spells the new level adds (#277): new cantrips and spells, added to the character's spells with the level.</summary>
        public List<CharacterSpellChoice>? NewSpells { get; set; }
    }

    public class LevelUpResult
    {
        public int Level { get; set; }
        public int HpGain { get; set; }
        public int MaxHp { get; set; }
        public int CurrentHp { get; set; }
        public int Strength { get; set; }
        public int Dexterity { get; set; }
        public int Constitution { get; set; }
        public int Intelligence { get; set; }
        public int Wisdom { get; set; }
        public int Charisma { get; set; }
    }

    public class LevelUpResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public LevelUpResult? Result { get; set; }
    }
}
