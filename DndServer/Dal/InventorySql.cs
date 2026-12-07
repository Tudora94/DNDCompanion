using DndServer.Inventory.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    public class InventorySql
    {
        ConnectionsSql connections = new ConnectionsSql();

        /// <summary>The detail columns, in the order the INSERT and SELECT lists below use.</summary>
        public const string DetailColumns = "ShownName, NameRevealed, Category, Rarity, Attunement, Quantity, MaxCharges, Charges, ChargeRecovery, Damage, Properties, ArmorClass, UseEffect, UseRoll, MagicBonus";

        /// <summary>
        /// Creates an item and its sections. With no campaign it's a library item. With a campaign and SaveToLibrary,
        /// a library copy is made too and the campaign item points at it. Returns the campaign item's id (or the
        /// library item's when there's no campaign), or 0 on failure.
        /// </summary>
        public int CreateInventoryItem(CreateInventoryItemRequest request)
        {
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlTransaction transaction = conn.BeginTransaction();

                var details = (request.Details ?? new ItemDetails()).Cleaned();
                int? libraryId = null;
                if (request.CampaignId == null || request.SaveToLibrary)
                {
                    libraryId = insertItem(conn, transaction, request, details, campaignId: null, isLibrary: true, libraryItemId: null);
                }
                int itemId = request.CampaignId == null
                    ? libraryId!.Value
                    : insertItem(conn, transaction, request, details, request.CampaignId, isLibrary: false, libraryItemId: libraryId);

                transaction.Commit();
                connections.SQLCloseConnection(conn);

                return itemId;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return 0;
            }

        }

        private static int insertItem(SqlConnection conn, SqlTransaction transaction, CreateInventoryItemRequest request, ItemDetails details,
            int? campaignId, bool isLibrary, int? libraryItemId)
        {
            SqlCommand cmd = new SqlCommand(@"INSERT INTO DndDb.dbo.Inventory
    (UserId, CampaignId, PlayerId, ItemName, Description, Detail, UpdateTime, ItemType, " + DetailColumns + @", IsLibrary, LibraryItemId)
    OUTPUT INSERTED.Id
    VALUES(@userId, @campaignId, null, @itemName, @itemDescription, @itemDetail, @updateTime, @itemType,
    @shownName, @nameRevealed, @category, @rarity, @attunement, @quantity, @maxCharges, @charges, @chargeRecovery, @damage, @properties, @armorClass, @useEffect, @useRoll, @magicBonus,
    @isLibrary, @libraryItemId)", conn, transaction);
            cmd.Parameters.Add("@itemType", SqlDbType.TinyInt).Value = request.ItemType;
            cmd.Parameters.Add("@userId", System.Data.SqlDbType.Int).Value = request.UserId;
            cmd.Parameters.Add("@itemName", System.Data.SqlDbType.VarChar).Value = request.ItemName;
            cmd.Parameters.Add("@itemDescription", System.Data.SqlDbType.VarChar).Value = request.ItemDescription;
            cmd.Parameters.Add("@itemDetail", System.Data.SqlDbType.VarChar).Value = request.ItemDetail;
            cmd.Parameters.Add("@updateTime", System.Data.SqlDbType.BigInt).Value = request.UpdateTime;
            cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = campaignId ?? (object)DBNull.Value;
            cmd.Parameters.Add("@isLibrary", SqlDbType.Bit).Value = isLibrary;
            cmd.Parameters.Add("@libraryItemId", SqlDbType.Int).Value = libraryItemId ?? (object)DBNull.Value;
            addDetailParameters(cmd, details);

            int itemId = Convert.ToInt32(cmd.ExecuteScalar());

            for (int i = 0; i < request.Sections.Count; i++)
            {
                var section = request.Sections[i];
                SqlCommand sectionCmd = new SqlCommand(@"INSERT INTO DndDb.dbo.InventoryItemSection (ItemId, SortOrder, Title, Body, IsRevealed)
VALUES (@itemId, @sortOrder, @title, @body, @isRevealed)", conn, transaction);
                sectionCmd.Parameters.Add("@itemId", SqlDbType.Int).Value = itemId;
                sectionCmd.Parameters.Add("@sortOrder", SqlDbType.Int).Value = i;
                sectionCmd.Parameters.Add("@title", SqlDbType.VarChar).Value = section.Title ?? "";
                sectionCmd.Parameters.Add("@body", SqlDbType.VarChar).Value = section.Body ?? "";
                // A library item's sections start hidden in every campaign it's added to.
                sectionCmd.Parameters.Add("@isRevealed", SqlDbType.Bit).Value = !isLibrary && section.IsRevealed;
                sectionCmd.ExecuteNonQuery();
            }
            return itemId;
        }

        private static void addDetailParameters(SqlCommand cmd, ItemDetails d)
        {
            cmd.Parameters.Add("@shownName", SqlDbType.NVarChar).Value = d.ShownName ?? (object)DBNull.Value;
            cmd.Parameters.Add("@nameRevealed", SqlDbType.Bit).Value = d.NameRevealed;
            cmd.Parameters.Add("@category", SqlDbType.TinyInt).Value = d.Category ?? (object)DBNull.Value;
            cmd.Parameters.Add("@rarity", SqlDbType.TinyInt).Value = d.Rarity ?? (object)DBNull.Value;
            cmd.Parameters.Add("@attunement", SqlDbType.Bit).Value = d.Attunement;
            cmd.Parameters.Add("@quantity", SqlDbType.Int).Value = d.Quantity;
            cmd.Parameters.Add("@maxCharges", SqlDbType.Int).Value = d.MaxCharges ?? (object)DBNull.Value;
            cmd.Parameters.Add("@charges", SqlDbType.Int).Value = d.Charges ?? (object)DBNull.Value;
            cmd.Parameters.Add("@chargeRecovery", SqlDbType.TinyInt).Value = d.ChargeRecovery;
            cmd.Parameters.Add("@damage", SqlDbType.NVarChar).Value = d.Damage ?? (object)DBNull.Value;
            cmd.Parameters.Add("@properties", SqlDbType.NVarChar).Value = d.Properties ?? (object)DBNull.Value;
            cmd.Parameters.Add("@armorClass", SqlDbType.Int).Value = d.ArmorClass ?? (object)DBNull.Value;
            cmd.Parameters.Add("@useEffect", SqlDbType.TinyInt).Value = d.UseEffect;
            cmd.Parameters.Add("@useRoll", SqlDbType.NVarChar).Value = d.UseRoll ?? (object)DBNull.Value;
            cmd.Parameters.Add("@magicBonus", SqlDbType.TinyInt).Value = d.MagicBonus;
        }

        public bool UpdateInventoryItem(UpdateInventoryItemRequest request)
        {
            try
            {
                SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);

                string UpdateInventoryItem = @"UPDATE DndDb.dbo.Inventory
SET ItemName = @itemName, Description = @itemDescription, Detail = @itemDetail, UpdateTime = @updateTime, ItemType = ISNULL(@itemType, ItemType)" +
    (request.Details == null ? "" : @",
    ShownName = @shownName, NameRevealed = @nameRevealed, Category = @category, Rarity = @rarity, Attunement = @attunement,
    Quantity = @quantity, MaxCharges = @maxCharges, Charges = @charges, ChargeRecovery = @chargeRecovery, Damage = @damage,
    Properties = @properties, ArmorClass = @armorClass, UseEffect = @useEffect, UseRoll = @useRoll, MagicBonus = @magicBonus") + @"
WHERE Id = @itemId AND UserId = @userId";

                SqlCommand cmd = new SqlCommand(UpdateInventoryItem, conn);

                cmd.Parameters.Add("@userId", System.Data.SqlDbType.Int).Value = request.UserId;
                cmd.Parameters.Add("@itemName", System.Data.SqlDbType.VarChar).Value = request.ItemName;
                cmd.Parameters.Add("@itemDescription", System.Data.SqlDbType.VarChar).Value = request.ItemDescription;
                cmd.Parameters.Add("@itemDetail", System.Data.SqlDbType.VarChar).Value = request.ItemDetail;
                cmd.Parameters.Add("@updateTime", System.Data.SqlDbType.BigInt).Value = request.UpdateTime;
                cmd.Parameters.Add("@itemId", System.Data.SqlDbType.Int).Value = request.ItemId;
                cmd.Parameters.Add("@itemType", SqlDbType.TinyInt).Value = request.ItemType ?? (object)DBNull.Value;
                if (request.Details != null) addDetailParameters(cmd, request.Details.Cleaned());

                int rowsAffected = cmd.ExecuteNonQuery();
                connections.SQLCloseConnection(conn);
                return rowsAffected > 0;

            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        /// <summary>Every column dataTableToItemList reads.</summary>
        public const string ItemColumns = "Id, CampaignId, PlayerId, ItemName, Description, Detail, UpdateTime, ItemType, " + DetailColumns + ", LibraryItemId";

        public DataTable? getInventoryItems(int userId, int campaignId)
        {
            try
            {
                SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);

                string GetInventoryItems = @"SELECT " + ItemColumns + @"
FROM DndDb.dbo.Inventory
WHERE UserId = @userId AND CampaignId = @campaignId AND IsLibrary = 0";

                SqlCommand cmd = new SqlCommand(GetInventoryItems, conn);

                cmd.Parameters.Add("@userId", System.Data.SqlDbType.Int).Value = userId;
                cmd.Parameters.Add("@campaignId", System.Data.SqlDbType.Int).Value = campaignId;

                DataTable dt = new DataTable();

                SqlDataAdapter da = new SqlDataAdapter(cmd);
                da.Fill(dt);
                connections.SQLCloseConnection(conn);

                return dt;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        public bool delteIventoryItem(int userId, int itemId)
        {
            try
            {
                SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);

                string delteInventroryItem = @"DELETE S FROM DndDb.dbo.InventoryItemSection AS S
JOIN DndDb.dbo.Inventory AS I ON S.ItemId = I.Id
WHERE I.UserId = @userId AND I.Id = @itemId;
UPDATE DndDb.dbo.Inventory SET LibraryItemId = NULL
WHERE LibraryItemId = @itemId AND UserId = @userId;
DELETE FROM DndDb.dbo.Inventory
WHERE UserId = @userId AND Id = @itemId";

                SqlCommand cmd = new SqlCommand(delteInventroryItem, conn);

                cmd.Parameters.Add("@userId", SqlDbType.Int).Value = userId;
                cmd.Parameters.Add("@itemId", SqlDbType.Int).Value = itemId;

                int rowsAffected = cmd.ExecuteNonQuery();
                connections.SQLCloseConnection(conn);
                return rowsAffected > 0;

            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }
        public bool addItemToPlayer(int userId, int itemId, int campaignId, int? playerId, long updateTime)
        {
            try
            {
                SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);

                string addItemToPlayer = @"UPDATE DndDb.dbo.Inventory
SET PlayerID = @playerId, UpdateTime = @updateTime
WHERE UserId = @userId AND CampaignId = @campaignId AND Id = @itemId";

                SqlCommand cmd = new SqlCommand(addItemToPlayer, conn);

                cmd.Parameters.Add("@userId", SqlDbType.Int).Value = userId;
                cmd.Parameters.Add("@itemId", SqlDbType.Int).Value = itemId;
                cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = campaignId;

                cmd.Parameters.Add("@playerId", SqlDbType.Int).Value = playerId ?? (object)DBNull.Value;
                cmd.Parameters.Add("@updateTime", SqlDbType.BigInt).Value = updateTime;

                int rowsAffected = cmd.ExecuteNonQuery();
                connections.SQLCloseConnection(conn);
                return rowsAffected > 0;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        public DataTable? getPlayerInventory(int playerId, int campaignId)
        {
            try
            {
                SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);

                string GetInventoryItems = @"SELECT " + ItemColumns + @"
FROM DndDb.dbo.Inventory
WHERE PlayerId = @playerId AND CampaignId = @campaignId";

                SqlCommand cmd = new SqlCommand(GetInventoryItems, conn);

                cmd.Parameters.Add("@playerId", SqlDbType.Int).Value = playerId;
                cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = campaignId;

                DataTable dt = new DataTable();

                SqlDataAdapter da = new SqlDataAdapter(cmd);
                da.Fill(dt);
                connections.SQLCloseConnection(conn);

                return dt;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }
    

        // ----- Names, charges, giving, library (#176) -----

        /// <summary>GM only: show players the real name, or go back to the shown name.</summary>
        public bool setNameRevealed(SetNameRevealedRequest request)
        {
            return execute(@"UPDATE DndDb.dbo.Inventory SET NameRevealed = @revealed, UpdateTime = @t
WHERE Id = @i AND UserId = @u AND IsLibrary = 0", cmd =>
            {
                cmd.Parameters.Add("@revealed", SqlDbType.Bit).Value = request.IsRevealed;
                cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = request.UpdateTime;
                cmd.Parameters.Add("@i", SqlDbType.Int).Value = request.ItemId;
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = request.UserId;
            }) > 0;
        }

        /// <summary>
        /// Uses one charge. Allowed for the GM who made the item and for the owner of the character holding it.
        /// Returns the charges left, or null if the item has none left or the caller may not use it.
        /// </summary>
        public int? useCharge(ItemChargeRequest request)
        {
            return chargeChange(@"UPDATE I SET Charges = I.Charges - 1, UpdateTime = @t
OUTPUT INSERTED.Charges
FROM DndDb.dbo.Inventory AS I
LEFT JOIN DndDb.dbo.PlayerCharacterName AS P ON I.PlayerId = P.Id
WHERE I.Id = @i AND I.IsLibrary = 0 AND I.Charges > 0 AND (I.UserId = @u OR P.UserId = @u)", request);
        }

        /// <summary>GM only: back to full charges. Returns the charges, or null if the item has none or isn't theirs.</summary>
        public int? refillCharges(ItemChargeRequest request)
        {
            return chargeChange(@"UPDATE DndDb.dbo.Inventory SET Charges = MaxCharges, UpdateTime = @t
OUTPUT INSERTED.Charges
WHERE Id = @i AND UserId = @u AND IsLibrary = 0 AND MaxCharges IS NOT NULL", request);
        }

        private int? chargeChange(string sql, ItemChargeRequest request)
        {
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = request.UpdateTime;
                cmd.Parameters.Add("@i", SqlDbType.Int).Value = request.ItemId;
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = request.UserId;
                var result = cmd.ExecuteScalar();
                return result == null || result == DBNull.Value ? null : Convert.ToInt32(result);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        /// <summary>
        /// A player gives an item their character holds to another character in the same campaign. The caller must own
        /// the character holding it. Returns false if anything doesn't match.
        /// </summary>
        public bool giveToCharacter(GiveItemToCharacterRequest request)
        {
            return execute(@"UPDATE I SET PlayerId = @to, UpdateTime = @t
FROM DndDb.dbo.Inventory AS I
JOIN DndDb.dbo.PlayerCharacterName AS P ON I.PlayerId = P.Id
JOIN DndDb.dbo.PlayerCharacterName AS T ON T.Id = @to AND T.CampaignId = I.CampaignId
WHERE I.Id = @i AND P.UserId = @u AND I.IsLibrary = 0 AND T.Id <> P.Id", cmd =>
            {
                cmd.Parameters.Add("@to", SqlDbType.Int).Value = request.ToCharacterId;
                cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = request.UpdateTime;
                cmd.Parameters.Add("@i", SqlDbType.Int).Value = request.ItemId;
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = request.UserId;
            }) > 0;
        }

        /// <summary>The GM's library items.</summary>
        public DataTable? getLibrary(int userId)
        {
            return query(@"SELECT " + ItemColumns + @" FROM DndDb.dbo.Inventory WHERE UserId = @a AND IsLibrary = 1 ORDER BY ItemName", userId);
        }

        public DataTable? getLibrarySections(int userId)
        {
            return query(@"SELECT S.Id, S.ItemId, S.SortOrder, S.Title, S.Body, S.IsRevealed
FROM DndDb.dbo.InventoryItemSection AS S
JOIN DndDb.dbo.Inventory AS I ON S.ItemId = I.Id
WHERE I.UserId = @a AND I.IsLibrary = 1
ORDER BY S.ItemId, S.SortOrder, S.Id", userId);
        }

        /// <summary>For each library item, the campaigns that have a copy (LibraryItemId, CampaignName).</summary>
        public DataTable? getLibraryUsage(int userId)
        {
            return query(@"SELECT DISTINCT I.LibraryItemId, C.CampaignName
FROM DndDb.dbo.Inventory AS I
JOIN DndDb.dbo.CampaignName AS C ON I.CampaignId = C.Id
WHERE I.UserId = @a AND I.IsLibrary = 0 AND I.LibraryItemId IS NOT NULL
ORDER BY C.CampaignName", userId);
        }

        /// <summary>
        /// Copies a library item, sections hidden, into the campaign's unassigned items. The caller must own both.
        /// Returns the new item's id, or 0.
        /// </summary>
        public int addLibraryItemToCampaign(AddLibraryItemToCampaignRequest request)
        {
            const string sql = @"SET XACT_ABORT ON;
BEGIN TRANSACTION;
DECLARE @new TABLE (Id int);
INSERT INTO DndDb.dbo.Inventory (UserId, CampaignId, PlayerId, ItemName, Description, Detail, UpdateTime, ItemType, " + DetailColumns + @", IsLibrary, LibraryItemId)
OUTPUT INSERTED.Id INTO @new
SELECT I.UserId, C.Id, NULL, I.ItemName, I.Description, I.Detail, @t, I.ItemType,
    I.ShownName, CASE WHEN ISNULL(I.ShownName, N'') = N'' THEN 1 ELSE 0 END, I.Category, I.Rarity, I.Attunement, I.Quantity,
    I.MaxCharges, I.MaxCharges, I.ChargeRecovery, I.Damage, I.Properties, I.ArmorClass, I.UseEffect, I.UseRoll, I.MagicBonus, 0, I.Id
FROM DndDb.dbo.Inventory AS I
JOIN DndDb.dbo.CampaignName AS C ON C.Id = @c AND C.UserId = @u
WHERE I.Id = @i AND I.UserId = @u AND I.IsLibrary = 1;
INSERT INTO DndDb.dbo.InventoryItemSection (ItemId, SortOrder, Title, Body, IsRevealed)
SELECT N.Id, S.SortOrder, S.Title, S.Body, 0 FROM DndDb.dbo.InventoryItemSection AS S CROSS JOIN @new AS N WHERE S.ItemId = @i;
COMMIT;
SELECT Id FROM @new;";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@i", SqlDbType.Int).Value = request.LibraryItemId;
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = request.CampaignId;
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = request.UserId;
                cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = request.UpdateTime;
                var result = cmd.ExecuteScalar();
                return result == null || result == DBNull.Value ? 0 : Convert.ToInt32(result);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return 0;
            }
        }

        private int execute(string sql, Action<SqlCommand> addParameters)
        {
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                addParameters(cmd);
                return cmd.ExecuteNonQuery();
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return 0;
            }
        }

        private DataTable? query(string sql, int a)
        {
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@a", SqlDbType.Int).Value = a;
                DataTable dt = new DataTable();
                new SqlDataAdapter(cmd).Fill(dt);
                return dt;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }

        // ----- Item sections -----
        // Every write is scoped to items the caller created (Inventory.UserId) and stamps the parent
        // item's UpdateTime, so polling clients see the item as changed and re-sync it.

        /// <summary>All sections for items in a campaign that the user created (the DM's view).</summary>
        public DataTable? getSectionsForCampaign(int userId, int campaignId)
        {
            return querySections(@"SELECT S.Id, S.ItemId, S.SortOrder, S.Title, S.Body, S.IsRevealed
FROM DndDb.dbo.InventoryItemSection AS S
JOIN DndDb.dbo.Inventory AS I ON S.ItemId = I.Id
WHERE I.UserId = @a AND I.CampaignId = @b
ORDER BY S.ItemId, S.SortOrder, S.Id", userId, campaignId);
        }

        /// <summary>All sections for items held by a character in a campaign. Callers must filter out hidden ones for players.</summary>
        public DataTable? getSectionsForPlayer(int playerId, int campaignId)
        {
            return querySections(@"SELECT S.Id, S.ItemId, S.SortOrder, S.Title, S.Body, S.IsRevealed
FROM DndDb.dbo.InventoryItemSection AS S
JOIN DndDb.dbo.Inventory AS I ON S.ItemId = I.Id
WHERE I.PlayerId = @a AND I.CampaignId = @b
ORDER BY S.ItemId, S.SortOrder, S.Id", playerId, campaignId);
        }

        /// <summary>Adds a section to the end of an item's list. Returns the new section id, or 0 if the user doesn't own the item.</summary>
        public int addItemSection(AddItemSectionRequest request)
        {
            const string sql = @"SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF EXISTS (SELECT 1 FROM DndDb.dbo.Inventory WHERE Id = @itemId AND UserId = @userId)
BEGIN
    INSERT INTO DndDb.dbo.InventoryItemSection (ItemId, SortOrder, Title, Body, IsRevealed)
    OUTPUT INSERTED.Id
    SELECT @itemId, ISNULL(MAX(SortOrder) + 1, 0), @title, @body, @isRevealed
    FROM DndDb.dbo.InventoryItemSection WHERE ItemId = @itemId;

    UPDATE DndDb.dbo.Inventory SET UpdateTime = @updateTime WHERE Id = @itemId;
END
COMMIT;";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@itemId", SqlDbType.Int).Value = request.ItemId;
                cmd.Parameters.Add("@userId", SqlDbType.Int).Value = request.UserId;
                cmd.Parameters.Add("@title", SqlDbType.VarChar).Value = request.Title ?? "";
                cmd.Parameters.Add("@body", SqlDbType.VarChar).Value = request.Body ?? "";
                cmd.Parameters.Add("@isRevealed", SqlDbType.Bit).Value = request.IsRevealed;
                cmd.Parameters.Add("@updateTime", SqlDbType.BigInt).Value = request.UpdateTime;
                var result = cmd.ExecuteScalar();
                return result == null || result == DBNull.Value ? 0 : Convert.ToInt32(result);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return 0;
            }
        }

        public bool updateItemSection(UpdateItemSectionRequest request)
        {
            return changeSection(@"UPDATE S SET Title = @title, Body = @body
FROM DndDb.dbo.InventoryItemSection AS S JOIN DndDb.dbo.Inventory AS I ON S.ItemId = I.Id
WHERE S.Id = @sectionId AND I.UserId = @userId;", request.UserId, request.SectionId, request.UpdateTime, cmd =>
            {
                cmd.Parameters.Add("@title", SqlDbType.VarChar).Value = request.Title ?? "";
                cmd.Parameters.Add("@body", SqlDbType.VarChar).Value = request.Body ?? "";
            });
        }

        public bool setSectionRevealed(SetSectionRevealedRequest request)
        {
            return changeSection(@"UPDATE S SET IsRevealed = @isRevealed
FROM DndDb.dbo.InventoryItemSection AS S JOIN DndDb.dbo.Inventory AS I ON S.ItemId = I.Id
WHERE S.Id = @sectionId AND I.UserId = @userId;", request.UserId, request.SectionId, request.UpdateTime, cmd =>
            {
                cmd.Parameters.Add("@isRevealed", SqlDbType.Bit).Value = request.IsRevealed;
            });
        }

        public bool deleteItemSection(int userId, int sectionId, long updateTime)
        {
            return changeSection(@"DELETE S
FROM DndDb.dbo.InventoryItemSection AS S JOIN DndDb.dbo.Inventory AS I ON S.ItemId = I.Id
WHERE S.Id = @sectionId AND I.UserId = @userId;", userId, sectionId, updateTime, _ => { });
        }

        /// <summary>
        /// Runs a single-section change, scoped to the owner, and stamps the parent item's UpdateTime.
        /// The parent item id is captured first so it is still known after a delete.
        /// </summary>
        private bool changeSection(string change, int userId, int sectionId, long updateTime, Action<SqlCommand> addParameters)
        {
            string sql = @"SET XACT_ABORT ON;
BEGIN TRANSACTION;
DECLARE @itemId INT = (SELECT S.ItemId FROM DndDb.dbo.InventoryItemSection AS S
    JOIN DndDb.dbo.Inventory AS I ON S.ItemId = I.Id
    WHERE S.Id = @sectionId AND I.UserId = @userId);
" + change + @"
DECLARE @changed INT = @@ROWCOUNT;
IF @changed > 0
    UPDATE DndDb.dbo.Inventory SET UpdateTime = @updateTime WHERE Id = @itemId;
COMMIT;
SELECT @changed;";
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@sectionId", SqlDbType.Int).Value = sectionId;
                cmd.Parameters.Add("@userId", SqlDbType.Int).Value = userId;
                cmd.Parameters.Add("@updateTime", SqlDbType.BigInt).Value = updateTime;
                addParameters(cmd);
                return Convert.ToInt32(cmd.ExecuteScalar()) > 0;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return false;
            }
        }

        private DataTable? querySections(string sql, int a, int b)
        {
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlCommand cmd = new SqlCommand(sql, conn);
                cmd.Parameters.Add("@a", SqlDbType.Int).Value = a;
                cmd.Parameters.Add("@b", SqlDbType.Int).Value = b;
                DataTable dt = new DataTable();
                new SqlDataAdapter(cmd).Fill(dt);
                return dt;
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                return null;
            }
        }
    }
}
