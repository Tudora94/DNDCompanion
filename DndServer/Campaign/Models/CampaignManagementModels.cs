namespace DndServer.Campaign.Models
{
    public class ArchiveCampaignRequest
    {
        public int CampaignId { get; set; }
        /// <summary>True to archive, false to restore.</summary>
        public bool Archived { get; set; }
        public long UpdateTime { get; set; }
    }

    public class RenameCampaignRequest
    {
        public int CampaignId { get; set; }
        public string Name { get; set; } = "";
        public long UpdateTime { get; set; }
    }

    public class RemovePlayerRequest
    {
        public int CampaignId { get; set; }
        public int CharacterId { get; set; }
        public long UpdateTime { get; set; }
    }

    public class AwardLevelRequest
    {
        public int CampaignId { get; set; }
        public List<int> CharacterIds { get; set; } = new List<int>();
        public long UpdateTime { get; set; }
    }

    public class CampaignActionResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
    }
}
