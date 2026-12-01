namespace DndServer.Inventory.Models
{
    /// <summary>A part of an item's description that the DM can keep hidden until it's discovered.</summary>
    public class InventoryItemSection
    {
        public int Id { get; set; }
        public int ItemId { get; set; }
        public int SortOrder { get; set; }
        public string Title { get; set; } = "";
        public string Body { get; set; } = "";
        public bool IsRevealed { get; set; }
    }

    /// <summary>A section supplied when creating an item.</summary>
    public class NewInventoryItemSection
    {
        public string Title { get; set; } = "";
        public string Body { get; set; } = "";
        public bool IsRevealed { get; set; }
    }

    public enum InventoryItemType
    {
        Item = 0,
        QuestItem = 1,
        Handout = 2
    }
}
