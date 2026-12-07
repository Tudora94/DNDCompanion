namespace DndServer.Inventory.Models
{
    /// <summary>
    /// The item fields added for #176: unidentified name, category, rarity, charges, weapon and armour stats, and what a
    /// consumable does. Sent with an item and accepted on create and update. On update, leaving it out (null) keeps the
    /// item's current values, so older app builds don't wipe them.
    /// </summary>
    public class ItemDetails
    {
        /// <summary>What players see while the item is unidentified. GM only: players get it as ItemName instead.</summary>
        public string? ShownName { get; set; }
        public bool NameRevealed { get; set; } = true;
        public int? Category { get; set; }
        /// <summary>Null for players while the item is unidentified.</summary>
        public int? Rarity { get; set; }
        public bool Attunement { get; set; }
        public int Quantity { get; set; } = 1;
        public int? MaxCharges { get; set; }
        public int? Charges { get; set; }
        public int ChargeRecovery { get; set; }
        public string? Damage { get; set; }
        public string? Properties { get; set; }
        public int? ArmorClass { get; set; }
        /// <summary>A weapon's magic bonus, 0 to 3, added to attack and damage (#221). 0 for players while unidentified.</summary>
        public int MagicBonus { get; set; }
        public int UseEffect { get; set; }
        public string? UseRoll { get; set; }

        /// <summary>Clamps numbers to sensible ranges and trims text to the column sizes.</summary>
        public ItemDetails Cleaned()
        {
            static string? Trim(string? s, int max) => string.IsNullOrWhiteSpace(s) ? null : (s.Trim().Length > max ? s.Trim()[..max] : s.Trim());
            var max = MaxCharges is > 0 ? Math.Min(MaxCharges.Value, 999) : (int?)null;
            return new ItemDetails
            {
                ShownName = Trim(ShownName, 255),
                NameRevealed = NameRevealed || string.IsNullOrWhiteSpace(ShownName),
                Category = Category is >= 1 and <= 5 ? Category : null,
                Rarity = Rarity is >= 1 and <= 6 ? Rarity : null,
                Attunement = Attunement,
                Quantity = Math.Clamp(Quantity, 1, 9999),
                MaxCharges = max,
                Charges = max == null ? null : Math.Clamp(Charges ?? max.Value, 0, max.Value),
                ChargeRecovery = ChargeRecovery is >= 0 and <= 3 ? ChargeRecovery : 0,
                Damage = Trim(Damage, 50),
                Properties = Trim(Properties, 255),
                ArmorClass = ArmorClass is >= 0 and <= 40 ? ArmorClass : null,
                MagicBonus = Math.Clamp(MagicBonus, 0, 3),
                UseEffect = UseEffect is >= 0 and <= 3 ? UseEffect : 0,
                UseRoll = Trim(UseRoll, 50),
            };
        }
    }

    public class SetNameRevealedRequest : InventoryBaseRequest
    {
        public int ItemId { get; set; }
        public bool IsRevealed { get; set; }
    }

    /// <summary>Use a charge (the holder or the GM) or refill them (the GM).</summary>
    public class ItemChargeRequest : InventoryBaseRequest
    {
        public int ItemId { get; set; }
    }

    public class ItemChargeResponse : InventoryBaseResponse
    {
        public int Charges { get; set; }
    }

    /// <summary>A player hands an item their character holds to another character in the same campaign.</summary>
    public class GiveItemToCharacterRequest : InventoryBaseRequest
    {
        public int ItemId { get; set; }
        public int ToCharacterId { get; set; }
    }

    public class AddLibraryItemToCampaignRequest : InventoryBaseRequest
    {
        public int LibraryItemId { get; set; }
        public int CampaignId { get; set; }
    }

    public class LibraryItem : InventoryItem
    {
        /// <summary>Names of the campaigns that have a copy of this item.</summary>
        public List<string> UsedIn { get; set; } = new List<string>();
    }

    public class GetLibraryResponse : InventoryBaseResponse
    {
        public List<LibraryItem> Items { get; set; } = new List<LibraryItem>();
    }
}
