namespace DndServer.Session.Models
{
    public static class EncounterStatus
    {
        public const int Rolling = 1;
        public const int Fighting = 2;
        public const int Ended = 3;
    }

    public static class CombatantKind
    {
        public const int Character = 0;
        public const int Monster = 1;
    }

    public class EncounterState
    {
        public int Id { get; set; }
        public int Status { get; set; }
        public int Round { get; set; }
        public int? CurrentCombatantId { get; set; }
        /// <summary>Initiative order once fighting; joining order while rolling.</summary>
        public List<CombatantState> Combatants { get; set; } = new List<CombatantState>();
    }

    public class CombatantState
    {
        public int Id { get; set; }
        public int Kind { get; set; }
        public int? CharacterId { get; set; }
        public string Name { get; set; } = "";
        public int? Initiative { get; set; }
        public int InitiativeBonus { get; set; }
        /// <summary>For players, monsters' HP, max HP, temp HP and AC are 0: they only get HpStatus.</summary>
        public int Hp { get; set; }
        public int MaxHp { get; set; }
        public int TempHp { get; set; }
        public int ArmorClass { get; set; }
        /// <summary>"Healthy", "Bloodied" (half HP or less) or "Down".</summary>
        public string HpStatus { get; set; } = "";
        public List<string> Conditions { get; set; } = new List<string>();
        /// <summary>GM only: the real name while players see Name as a cover name. Null otherwise.</summary>
        public string? RealName { get; set; }
        /// <summary>GM only: the NPC this combatant is, if any.</summary>
        public int? NpcId { get; set; }
        /// <summary>For a timed condition, the rounds it has left. Conditions not listed last until removed.</summary>
        public Dictionary<string, int> ConditionRounds { get; set; } = new Dictionary<string, int>();
        /// <summary>What happened to an NPC at 0 HP: 1 dead, 2 knocked out, 3 fled. Null otherwise.</summary>
        public int? Fate { get; set; }
        /// <summary>Characters at 0 HP: their death saves.</summary>
        public int DeathSuccesses { get; set; }
        public int DeathFailures { get; set; }
        /// <summary>GM only: the stat block's attacks (from the GM's monster, or the NPC's stat block).</summary>
        public List<CombatAttack> Attacks { get; set; } = new List<CombatAttack>();
        /// <summary>GM only: other abilities, as free text.</summary>
        public string? Abilities { get; set; }
    }

    public class CombatAttack
    {
        public string Name { get; set; } = "";
        public int? ToHit { get; set; }
        public string Damage { get; set; } = "";
    }

    public static class NpcFate
    {
        public const int Dead = 1, KnockedOut = 2, Fled = 3;
    }

    public class BeginCombatRequest : SessionRequest
    {
        /// <summary>Roll monsters' HP from their HP dice instead of using the average.</summary>
        public bool RollHp { get; set; }
    }

    public class CombatantRequest : SessionRequest
    {
        public int CombatantId { get; set; }
    }

    public class SetFateRequest : SessionRequest
    {
        public int CombatantId { get; set; }
        /// <summary>See NpcFate.</summary>
        public int Fate { get; set; }
    }

    public class NewMonster
    {
        public string Name { get; set; } = "";
        public int Hp { get; set; }
        public int ArmorClass { get; set; } = 10;
        public int InitiativeBonus { get; set; }
        public int Count { get; set; } = 1;
        /// <summary>Shown to players instead of Name until the GM reveals it. Null or empty = no cover name.</summary>
        public string? ShownName { get; set; }
        /// <summary>From the GM's monster library: its current stats are used.</summary>
        public int? MonsterId { get; set; }
        /// <summary>One of the campaign's NPCs: they come in once, on their current HP.</summary>
        public int? NpcId { get; set; }

        public string? Validate()
        {
            if (NpcId != null) return Count == 1 ? null : "An NPC can only be added once";
            if (MonsterId != null) return Count < 1 || Count > 20 ? "Add between 1 and 20 of a monster at a time" : null;
            if ((ShownName ?? "").Trim().Length > 90) return "The name players see can be up to 90 characters";
            if (string.IsNullOrWhiteSpace(Name) || Name.Trim().Length > 90) return "Monsters need a name of up to 90 characters";
            if (Hp < 1 || Hp > 9999) return "Monster HP must be between 1 and 9999";
            if (ArmorClass < 0 || ArmorClass > 50) return "Monster AC must be between 0 and 50";
            if (InitiativeBonus < -10 || InitiativeBonus > 20) return "Initiative bonus must be between -10 and +20";
            if (Count < 1 || Count > 20) return "Add between 1 and 20 of a monster at a time";
            return null;
        }
    }

    public class StartEncounterRequest : SessionRequest
    {
        /// <summary>Optional: start from a prepared encounter (its monsters are added before any in Monsters).</summary>
        public int? PreparedEncounterId { get; set; }
        public List<NewMonster> Monsters { get; set; } = new List<NewMonster>();
    }

    public class AddMonstersRequest : SessionRequest
    {
        public List<NewMonster> Monsters { get; set; } = new List<NewMonster>();
    }

    public class SetInitiativeRequest : SessionRequest
    {
        public int CombatantId { get; set; }
        public int Initiative { get; set; }
    }

    public class AdjustMonsterHpRequest : SessionRequest
    {
        public int CombatantId { get; set; }
        public int Delta { get; set; }
    }

    public class SetMonsterConditionRequest : SessionRequest
    {
        public int CombatantId { get; set; }
        public string Condition { get; set; } = "";
        public bool On { get; set; }
        /// <summary>How many rounds it lasts. 0 = until removed.</summary>
        public int Rounds { get; set; }
    }
}
