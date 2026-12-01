namespace DndServer.Inventory.Models
{
    public class AddItemSectionRequest : InventoryBaseRequest
    {
        public int ItemId { get; set; }
        public string Title { get; set; } = "";
        public string Body { get; set; } = "";
        public bool IsRevealed { get; set; }
    }

    public class UpdateItemSectionRequest : InventoryBaseRequest
    {
        public int SectionId { get; set; }
        public string Title { get; set; } = "";
        public string Body { get; set; } = "";
    }

    public class SetSectionRevealedRequest : InventoryBaseRequest
    {
        public int SectionId { get; set; }
        public bool IsRevealed { get; set; }
    }

    public class AddItemSectionResponse : InventoryBaseResponse
    {
        public int SectionId { get; set; }
    }
}
