namespace DndServer.Inventory.Models
{
    public class InventoryItem
    {
        private int _id;
        private int? _campaignId;
        private int? _playerId;
        private string _itemName = "";
        private string _itemDescription = "";
        private string _itemDetail = "";
        private long _updateTime;

        public int Id { get { return _id; } set { _id = value; } }
        public int? CampaignId { get { return _campaignId; } set { _campaignId = value; } }
        public int? PlayerId { get { return _playerId; } set { _playerId = value; } }
        public string  ItemName { get { return _itemName; } set { _itemName = value;} }
        public string ItemDescription { get { return _itemDescription; } set { _itemDescription = value; } }
        public string ItemDetail { get { return _itemDetail; } set { _itemDetail = value; } }
        public long UpdateTime { get { return _updateTime; } set { _updateTime = value; } }
        public int ItemType { get; set; }

        /// <summary>The sections this caller may see: all of them for the DM, only revealed ones for players.</summary>
        public List<InventoryItemSection> Sections { get; set; } = new List<InventoryItemSection>();

        /// <summary>Always 0. Kept so older app builds still parse responses; players must never learn hidden sections exist.</summary>
        public int HiddenSectionCount { get; set; }

        /// <summary>Category, rarity, charges and so on (#176). For players, unidentified items come with the shown name and no rarity.</summary>
        public ItemDetails Details { get; set; } = new ItemDetails();

        /// <summary>The library item this was copied from, if any. GM only.</summary>
        public int? LibraryItemId { get; set; }
    }
}
