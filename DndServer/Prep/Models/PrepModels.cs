using DndServer.Gm.Models;
using DndServer.Session.Models;

namespace DndServer.Prep.Models
{
    public class PreparedEncounter
    {
        public int Id { get; set; }
        /// <summary>Null for one kept in GM tools, not in a campaign yet (#222).</summary>
        public int? CampaignId { get; set; }
        public string Name { get; set; } = "";
        public string Notes { get; set; } = "";
        public int TimesRun { get; set; }
        /// <summary>Gold (gp) to hand out after the fight, from the Loot tab.</summary>
        public int LootGold { get; set; }
        public List<NewMonster> Monsters { get; set; } = new List<NewMonster>();
        /// <summary>Items set aside to hand out after this fight (only ones nobody holds yet).</summary>
        public List<PreparedLoot> Loot { get; set; } = new List<PreparedLoot>();
        /// <summary>For one kept in GM tools: the campaigns that have a copy (#238). Empty for a campaign's encounter.</summary>
        public List<CampaignCopy> InCampaigns { get; set; } = new List<CampaignCopy>();
    }

    public class PreparedLoot
    {
        public int ItemId { get; set; }
        public string Name { get; set; } = "";
        public int ItemType { get; set; }
    }

    public class SavePreparedEncounterRequest
    {
        public int UserId { get; set; }
        /// <summary>Null to keep it in GM tools; it can be copied into campaigns later.</summary>
        public int? CampaignId { get; set; }
        /// <summary>0 to create a new one.</summary>
        public int Id { get; set; }
        public string Name { get; set; } = "";
        public string Notes { get; set; } = "";
        public int LootGold { get; set; }
        public List<NewMonster> Monsters { get; set; } = new List<NewMonster>();
        public List<int> LootItemIds { get; set; } = new List<int>();

        public string? Validate()
        {
            if (string.IsNullOrWhiteSpace(Name) || Name.Trim().Length > 100) return "Give the encounter a name of up to 100 characters";
            if (Monsters.Count > 20) return "Up to 20 kinds of monster per encounter";
            if (LootGold < 0 || LootGold > 1_000_000) return "Gold can be up to 1,000,000 gp";
            if (CampaignId == null && Monsters.Any(m => m.NpcId != null)) return "Add NPCs once the encounter is in a campaign";
            if (CampaignId == null && LootItemIds.Count > 0) return "Add items as loot once the encounter is in a campaign";
            return Monsters.Select(m => m.Validate()).FirstOrDefault(v => v != null);
        }
    }

    public class GetPreparedEncountersResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public List<PreparedEncounter> Encounters { get; set; } = new List<PreparedEncounter>();
    }

    public class PrepActionResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public int Id { get; set; }
    }

    /// <summary>Copies an encounter from GM tools into a campaign; the original stays for reuse.</summary>
    public class CopyEncounterToCampaignRequest
    {
        public int UserId { get; set; }
        public int Id { get; set; }
        public int CampaignId { get; set; }
    }

    public class GiveItemToCampaignRequest
    {
        public int UserId { get; set; }
        public int CampaignId { get; set; }
        public int ItemId { get; set; }
    }
}
