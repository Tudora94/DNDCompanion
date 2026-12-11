namespace DndServer.Gm.Models
{
    /// <summary>NPC status: 1 Alive, 2 Dead, 3 Missing, 4 Captured.</summary>
    public static class NpcStatus
    {
        public const int Alive = 1, Dead = 2, Missing = 3, Captured = 4;
    }

    public class NpcSection
    {
        /// <summary>0 for a new section when saving.</summary>
        public int Id { get; set; }
        public string Title { get; set; } = "";
        public string Body { get; set; } = "";
        public bool IsRevealed { get; set; }
    }

    /// <summary>A campaign that has a copy of something kept in GM tools (#238).</summary>
    public class CampaignCopy
    {
        public int CampaignId { get; set; }
        public string CampaignName { get; set; } = "";
    }

    /// <summary>An NPC as the GM sees it.</summary>
    public class Npc
    {
        public int Id { get; set; }
        /// <summary>Null for one kept in GM tools, not in a campaign yet (#222).</summary>
        public int? CampaignId { get; set; }
        public string CampaignName { get; set; } = "";
        public string Name { get; set; } = "";
        /// <summary>What the party calls them while their real name is secret.</summary>
        public string? ShownName { get; set; }
        public bool NameRevealed { get; set; } = true;
        public string Role { get; set; } = "";
        public string Location { get; set; } = "";
        public string Faction { get; set; } = "";
        public int Status { get; set; } = NpcStatus.Alive;
        /// <summary>0 not set, 1 Friendly, 2 Neutral, 3 Hostile.</summary>
        public int Attitude { get; set; }
        public int? StatMonsterId { get; set; }
        /// <summary>The name of the monster whose stats they use, if any.</summary>
        public string? StatMonsterName { get; set; }
        public int MaxHp { get; set; } = 4;
        public int CurrentHp { get; set; } = 4;
        public int ArmorClass { get; set; } = 10;
        public int InitiativeBonus { get; set; }
        public string Description { get; set; } = "";
        public string Notes { get; set; } = "";
        public bool Introduced { get; set; }
        public List<NpcSection> Sections { get; set; } = new List<NpcSection>();
        /// <summary>Prepared encounters they're in.</summary>
        public List<string> UsedIn { get; set; } = new List<string>();
        /// <summary>For one kept in GM tools: the campaigns that have a copy (#238). Empty for a campaign's NPC.</summary>
        public List<CampaignCopy> InCampaigns { get; set; } = new List<CampaignCopy>();
    }

    public class SaveNpcRequest
    {
        public int UserId { get; set; }
        /// <summary>0 to create.</summary>
        public int Id { get; set; }
        /// <summary>
        /// Only read when creating; null keeps them in GM tools until MoveNpcToCampaign. An NPC stays in its campaign
        /// (copy it to use it elsewhere).
        /// </summary>
        public int? CampaignId { get; set; }
        public string Name { get; set; } = "";
        public string? ShownName { get; set; }
        public string Role { get; set; } = "";
        public string Location { get; set; } = "";
        public string Faction { get; set; } = "";
        public int Status { get; set; } = NpcStatus.Alive;
        public int Attitude { get; set; }
        public int? StatMonsterId { get; set; }
        public int MaxHp { get; set; } = 4;
        /// <summary>Null keeps the current HP (a new NPC starts at full).</summary>
        public int? CurrentHp { get; set; }
        public int ArmorClass { get; set; } = 10;
        public int InitiativeBonus { get; set; }
        public string Description { get; set; } = "";
        public string Notes { get; set; } = "";
        /// <summary>
        /// The full list. Existing sections (by id) keep whether they're revealed; new ones (id 0) start hidden;
        /// sections left out are deleted.
        /// </summary>
        public List<NpcSection> Sections { get; set; } = new List<NpcSection>();

        public string? Validate()
        {
            if (string.IsNullOrWhiteSpace(Name) || Name.Trim().Length > 90) return "Give the NPC a name of up to 90 characters";
            if ((ShownName ?? "").Trim().Length > 90) return "The name players know them by can be up to 90 characters";
            if (Role.Length > 100 || Location.Length > 100 || Faction.Length > 100) return "Role, location and faction can be up to 100 characters each";
            if (Status < 1 || Status > 4) return "Unknown status";
            if (Attitude < 0 || Attitude > 3) return "Unknown attitude";
            if (MaxHp < 1 || MaxHp > 9999) return "HP must be between 1 and 9999";
            if (CurrentHp != null && (CurrentHp < 0 || CurrentHp > MaxHp)) return "Current HP must be between 0 and their max HP";
            if (ArmorClass < 0 || ArmorClass > 50) return "AC must be between 0 and 50";
            if (InitiativeBonus < -10 || InitiativeBonus > 20) return "Initiative bonus must be between -10 and +20";
            if (Sections.Count > 20) return "Up to 20 secret sections";
            if (Sections.Any(s => string.IsNullOrWhiteSpace(s.Title) || s.Title.Trim().Length > 255)) return "Each secret section needs a title of up to 255 characters";
            return null;
        }
    }

    public class NpcRequest
    {
        public int UserId { get; set; }
        public int NpcId { get; set; }
    }

    public class CopyNpcRequest
    {
        public int UserId { get; set; }
        public int NpcId { get; set; }
        public int ToCampaignId { get; set; }
    }

    /// <summary>Moves an NPC kept in GM tools into one of the GM's campaigns (#222). They're no longer in GM tools.</summary>
    public class MoveNpcToCampaignRequest
    {
        public int UserId { get; set; }
        public int NpcId { get; set; }
        public int CampaignId { get; set; }
    }

    public class SetNpcSectionRevealedRequest
    {
        public int UserId { get; set; }
        public int SectionId { get; set; }
        public bool IsRevealed { get; set; }
    }

    public class GetNpcsResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public List<Npc> Npcs { get; set; } = new List<Npc>();
    }

    /// <summary>An NPC as the party knows them: only what the GM has introduced and revealed.</summary>
    public class KnownNpc
    {
        public int Id { get; set; }
        public string Name { get; set; } = "";
        public string Description { get; set; } = "";
        public List<NpcSection> Sections { get; set; } = new List<NpcSection>();
    }

    public class GetKnownNpcsResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public List<KnownNpc> Npcs { get; set; } = new List<KnownNpc>();
    }

    public class MonsterAttack
    {
        public string Name { get; set; } = "";
        public int? ToHit { get; set; }
        public string Damage { get; set; } = "";
    }

    public class Monster
    {
        public int Id { get; set; }
        public string Name { get; set; } = "";
        public string? ShownName { get; set; }
        public int Hp { get; set; }
        public string? HpDice { get; set; }
        public int ArmorClass { get; set; } = 10;
        public int InitiativeBonus { get; set; }
        public string? Cr { get; set; }
        public string Abilities { get; set; } = "";
        public List<MonsterAttack> Attacks { get; set; } = new List<MonsterAttack>();
        /// <summary>The SRD monster (RulesEntry key, kind monster) it was copied from; null for the GM's own (#266).</summary>
        public string? SrdKey { get; set; }
        /// <summary>Prepared encounters it's in, as "Encounter (Campaign)".</summary>
        public List<string> UsedIn { get; set; } = new List<string>();
    }

    public class SaveMonsterRequest
    {
        public int UserId { get; set; }
        /// <summary>0 to create.</summary>
        public int Id { get; set; }
        public string Name { get; set; } = "";
        public string? ShownName { get; set; }
        public int Hp { get; set; }
        public string? HpDice { get; set; }
        public int ArmorClass { get; set; } = 10;
        public int InitiativeBonus { get; set; }
        public string? Cr { get; set; }
        public string Abilities { get; set; } = "";
        public List<MonsterAttack> Attacks { get; set; } = new List<MonsterAttack>();
        /// <summary>
        /// When creating: the SRD monster this is a copy of (#266). Ignored when updating, so a copy stays marked as
        /// one after the GM edits it.
        /// </summary>
        public string? SrdKey { get; set; }

        public string? Validate()
        {
            if (SrdKey != null && !System.Text.RegularExpressions.Regex.IsMatch(SrdKey, "^[a-z0-9-]{1,100}$")) return "Unknown SRD monster";
            if (string.IsNullOrWhiteSpace(Name) || Name.Trim().Length > 90) return "Give the monster a name of up to 90 characters";
            if ((ShownName ?? "").Trim().Length > 90) return "The name players see can be up to 90 characters";
            if (Hp < 1 || Hp > 9999) return "Monster HP must be between 1 and 9999";
            if ((HpDice ?? "").Trim().Length > 30) return "HP dice can be up to 30 characters";
            if (ArmorClass < 0 || ArmorClass > 50) return "Monster AC must be between 0 and 50";
            if (InitiativeBonus < -10 || InitiativeBonus > 20) return "Initiative bonus must be between -10 and +20";
            if ((Cr ?? "").Trim().Length > 10) return "CR can be up to 10 characters";
            if (Attacks.Count > 12) return "Up to 12 attacks";
            if (Attacks.Any(a => string.IsNullOrWhiteSpace(a.Name) || a.Name.Trim().Length > 90 || (a.Damage ?? "").Length > 50)) return "Each attack needs a name (up to 90 characters) and damage of up to 50";
            if (Attacks.Any(a => a.ToHit != null && (a.ToHit < -10 || a.ToHit > 30))) return "To-hit bonuses must be between -10 and +30";
            return null;
        }
    }

    public class GetMonstersResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public List<Monster> Monsters { get; set; } = new List<Monster>();
    }

    public class GmActionResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public int Id { get; set; }
    }
}
