using DndServer.Dal;
using DndServer.Inventory.Models;
using System.Data;

namespace DndServer.Inventory.Services
{
    public class InventoryService
    {
        InventorySql sql = new InventorySql();

        public int CreateInventoryItemAndGetId(CreateInventoryItemRequest request)
        {
            return sql.CreateInventoryItem(request);
        }

        public bool UpdateInventoryItem(UpdateInventoryItemRequest request)
        {
            return sql.UpdateInventoryItem(request);
        }
        public List<InventoryItem>? GetInventoryItems(int userId, int campaignId)
        {
            DataTable? items = sql.getInventoryItems(userId, campaignId);

            if (items == null)
            {
                return null;
            }
            else
            {
                var itemList = dataTableToItemList(items);
                if (!attachSections(itemList, sql.getSectionsForCampaign(userId, campaignId), includeHidden: true))
                {
                    return null;
                }
                return itemList;
            }
        }

        public void DeleteInventoryItem(int userId, int itemId, InventoryBaseResponse response)
        {
            var success = sql.delteIventoryItem(userId, itemId);

            if (success)
            {
                response.Success = true;
                response.Message = "item deleted successfully";
            }
            else
            {
                response.Message = "item failed to delete";
            }
        }

        public void assignItemToPlayer(AddItemToPlayerRequest request, InventoryBaseResponse response)
        {
            var success = sql.addItemToPlayer(request.UserId, request.ItemId, request.CampaignId, request.PlayerId, request.UpdateTime);

            if (success)
            {
                response.Success = true;
                response.Message = "item assigned to player " + request.PlayerId;
            }
            else
            {
                response.Message = "item failed to assign to player";
            }
        }

        public void getPlayerInventoryItems(int playerId, int campaignId, bool includeHiddenSections, GetInventoryItemsForCampaignResponse response)
        {
            DataTable? items = sql.getPlayerInventory(playerId, campaignId);

            if (items == null)
            {
                response.Success = false;
                response.Message = "unable to retrieve items";
                return;
            }
            else
            {
                var itemList = dataTableToItemList(items);
                if (!attachSections(itemList, sql.getSectionsForPlayer(playerId, campaignId), includeHiddenSections))
                {
                    response.Success = false;
                    response.Message = "unable to retrieve items";
                    return;
                }
                if (!includeHiddenSections) itemList!.ForEach(HideForPlayer);
                response.Success = true;
                response.Message = "items successfully retrieved";
                response.InventoryItems = itemList;
            }
        }

        public int AddItemSection(AddItemSectionRequest request) => sql.addItemSection(request);

        public bool SetNameRevealed(SetNameRevealedRequest request) => sql.setNameRevealed(request);

        public int? UseCharge(ItemChargeRequest request) => sql.useCharge(request);

        public int? RefillCharges(ItemChargeRequest request) => sql.refillCharges(request);

        public bool GiveToCharacter(GiveItemToCharacterRequest request) => sql.giveToCharacter(request);

        public int AddLibraryItemToCampaign(AddLibraryItemToCampaignRequest request) => sql.addLibraryItemToCampaign(request);

        /// <summary>The GM's library, each item with its sections and the campaigns that use it. Null on failure.</summary>
        public List<LibraryItem>? GetLibrary(int userId)
        {
            var items = sql.getLibrary(userId);
            var sections = sql.getLibrarySections(userId);
            var usage = sql.getLibraryUsage(userId);
            if (items == null || sections == null || usage == null) return null;
            var list = dataTableToItemList(items)!.Select(i => new LibraryItem
            {
                Id = i.Id, CampaignId = null, PlayerId = null, ItemName = i.ItemName, ItemDescription = i.ItemDescription,
                ItemDetail = i.ItemDetail, UpdateTime = i.UpdateTime, ItemType = i.ItemType, Details = i.Details,
            }).ToList();
            if (!attachSections(list.Cast<InventoryItem>().ToList(), sections, includeHidden: true)) return null;
            var byId = list.ToDictionary(i => i.Id);
            foreach (DataRow row in usage.Rows)
            {
                if (byId.TryGetValue(Convert.ToInt32(row["LibraryItemId"]), out var item)) item.UsedIn.Add(Convert.ToString(row["CampaignName"]) ?? "");
            }
            return list;
        }

        public bool UpdateItemSection(UpdateItemSectionRequest request) => sql.updateItemSection(request);

        public bool SetSectionRevealed(SetSectionRevealedRequest request) => sql.setSectionRevealed(request);

        public bool DeleteItemSection(int userId, int sectionId, long updateTime) => sql.deleteItemSection(userId, sectionId, updateTime);

        /// <summary>
        /// Attaches sections to their items. When includeHidden is false (a player's view), hidden sections
        /// are dropped here so their text never leaves the server; only a count of them is sent.
        /// Returns false if the sections couldn't be loaded.
        /// </summary>
        private static bool attachSections(List<InventoryItem>? items, DataTable? sections, bool includeHidden)
        {
            if (items == null || sections == null)
            {
                return false;
            }
            var byId = items.ToDictionary(i => i.Id);
            foreach (DataRow row in sections.Rows)
            {
                if (!byId.TryGetValue(row.Field<int>("ItemId"), out var item))
                {
                    continue;
                }
                var isRevealed = row.Field<bool>("IsRevealed");
                if (!isRevealed && !includeHidden)
                {
                    // Players get no hint that hidden sections exist, not even a count (docs/decisions.md).
                    continue;
                }
                item.Sections.Add(new InventoryItemSection
                {
                    Id = row.Field<int>("Id"),
                    ItemId = item.Id,
                    SortOrder = row.Field<int>("SortOrder"),
                    Title = row.Field<string>("Title") ?? "",
                    Body = row.Field<string>("Body") ?? "",
                    IsRevealed = isRevealed
                });
            }
            return true;
        }

        private static ItemDetails readDetails(DataRow row)
        {
            int? Int(string c) => row.IsNull(c) ? null : Convert.ToInt32(row[c]);
            string? Text(string c) => row.IsNull(c) ? null : Convert.ToString(row[c]);
            return new ItemDetails
            {
                ShownName = Text("ShownName"),
                NameRevealed = Convert.ToBoolean(row["NameRevealed"]),
                Category = Int("Category"),
                Rarity = Int("Rarity"),
                Attunement = Convert.ToBoolean(row["Attunement"]),
                Quantity = Convert.ToInt32(row["Quantity"]),
                MaxCharges = Int("MaxCharges"),
                Charges = Int("Charges"),
                ChargeRecovery = Convert.ToInt32(row["ChargeRecovery"]),
                Damage = Text("Damage"),
                Properties = Text("Properties"),
                ArmorClass = Int("ArmorClass"),
                UseEffect = Convert.ToInt32(row["UseEffect"]),
                UseRoll = Text("UseRoll"),
                MagicBonus = Convert.ToInt32(row["MagicBonus"]),
            };
        }

        /// <summary>
        /// A player's view of an item: while it's unidentified they get the shown name as its name, and no rarity.
        /// The real name never leaves the server for them (CLAUDE.md: GM-only information).
        /// </summary>
        public static void HideForPlayer(InventoryItem item)
        {
            var d = item.Details;
            if (!d.NameRevealed && !string.IsNullOrWhiteSpace(d.ShownName))
            {
                item.ItemName = d.ShownName;
                d.Rarity = null;
                // A +1 gives the item away as magic; it counts once the GM reveals the real name.
                d.MagicBonus = 0;
            }
            d.ShownName = null;
            d.NameRevealed = true;
            item.LibraryItemId = null;
        }

        private List<InventoryItem>? dataTableToItemList(DataTable items)
        {
            List<InventoryItem>? inventoryItems = new List<InventoryItem>();
            foreach (DataRow row in items.Rows)
            {
                inventoryItems.Add(new InventoryItem()
                {
                    Id = row.Field<int>("Id"),
                    CampaignId = row.IsNull("CampaignId") ? null : row.Field<int?>("CampaignId"),
                    PlayerId = row.IsNull("PlayerId") ? null : row.Field<int?>("PlayerId"),
                    ItemName = row.Field<string>("ItemName"),
                    ItemDescription = row.Field<string>("Description"),
                    ItemDetail = row.Field<string>("Detail"),
                    UpdateTime = row.Field<long>("UpdateTime"),
                    ItemType = Convert.ToInt32(row["ItemType"]),
                    Details = readDetails(row),
                    LibraryItemId = row.Table.Columns.Contains("LibraryItemId") && !row.IsNull("LibraryItemId") ? Convert.ToInt32(row["LibraryItemId"]) : null
                });
            }
            return inventoryItems;
        }
    }
}
