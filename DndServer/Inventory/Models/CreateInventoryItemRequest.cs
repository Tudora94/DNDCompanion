namespace DndServer.Inventory.Models
{
    public class CreateInventoryItemRequest : InventoryBaseRequest
    {
        private int? _campaignId;
        private string _itemName = "";
        private string _itemDescription = "";
        private string _itemDetail = "";

        public int? CampaignId { get { return _campaignId;  } set { _campaignId = value; } }
        public string ItemName { get { return _itemName; } set { _itemName = value; } }
        public string ItemDescription { get { return _itemDescription; } set { _itemDescription = value; } }
        public string ItemDetail { get { return _itemDetail; } set { _itemDetail = value; } }
        public int ItemType { get; set; }
        public List<NewInventoryItemSection> Sections { get; set; } = new List<NewInventoryItemSection>();
        /// <summary>Null keeps the defaults (an old app build).</summary>
        public ItemDetails? Details { get; set; }
        /// <summary>With a campaign: also keep a copy in the GM's library. Without a campaign the item goes only to the library.</summary>
        public bool SaveToLibrary { get; set; }
    }
}
