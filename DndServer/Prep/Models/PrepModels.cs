using DndServer.Session.Models;

namespace DndServer.Prep.Models
{
    public class PreparedEncounter
    {
        public int Id { get; set; }
        public int CampaignId { get; set; }
        public string Name { get; set; } = "";
        public string Notes { get; set; } = "";
        public int TimesRun { get; set; }
        public List<NewMonster> Monsters { get; set; } = new List<NewMonster>();
        /// <summary>Items set aside to hand out after this fight (only ones nobody holds yet).</summary>
        public List<PreparedLoot> Loot { get; set; } = new List<PreparedLoot>();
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
        public int CampaignId { get; set; }
        /// <summary>0 to create a new one.</summary>
        public int Id { get; set; }
        public string Name { get; set; } = "";
        public string Notes { get; set; } = "";
        public List<NewMonster> Monsters { get; set; } = new List<NewMonster>();
        public List<int> LootItemIds { get; set; } = new List<int>();

        public string? Validate()
        {
            if (string.IsNullOrWhiteSpace(Name) || Name.Trim().Length > 100) return "Give the encounter a name of up to 100 characters";
            if (Monsters.Count > 20) return "Up to 20 kinds of monster per encounter";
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

    public class GiveItemToCampaignRequest
    {
        public int UserId { get; set; }
        public int CampaignId { get; set; }
        public int ItemId { get; set; }
    }
}
