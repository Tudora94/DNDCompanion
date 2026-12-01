using DndServer.Inventory.Models;
using System.Data;
using System.Data.SqlClient;

namespace DndServer.Dal
{
    public class InventorySql
    {
        ConnectionsSql connections = new ConnectionsSql();

        public int CreateInventoryItem(CreateInventoryItemRequest request)
        {
            try
            {
                using SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);
                using SqlTransaction transaction = conn.BeginTransaction();

                string setInventoryItemId = @"INSERT INTO DndDb.dbo.Inventory
    (UserId, CampaignId, PlayerId, ItemName, Description, Detail, UpdateTime, ItemType)
    OUTPUT INSERTED.Id
    VALUES(@userId, @campaignId, null, @itemName, @itemDescription, @itemDetail, @updateTime, @itemType)";

                SqlCommand cmd = new SqlCommand(setInventoryItemId, conn, transaction);
                cmd.Parameters.Add("@itemType", SqlDbType.TinyInt).Value = request.ItemType;

                cmd.Parameters.Add("@userId", System.Data.SqlDbType.Int).Value = request.UserId;
                cmd.Parameters.Add("@itemName", System.Data.SqlDbType.VarChar).Value = request.ItemName;
                cmd.Parameters.Add("@itemDescription", System.Data.SqlDbType.VarChar).Value = request.ItemDescription;
                cmd.Parameters.Add("@itemDetail", System.Data.SqlDbType.VarChar).Value = request.ItemDetail;
                cmd.Parameters.Add("@updateTime", System.Data.SqlDbType.BigInt).Value = request.UpdateTime;
                cmd.Parameters.Add("@campaignId", SqlDbType.Int).Value = request.CampaignId;

                int ItemId = Convert.ToInt32(cmd.ExecuteScalar());

                for (int i = 0; i < request.Sections.Count; i++)
                {
                    var section = request.Sections[i];
                    SqlCommand sectionCmd = new SqlCommand(@"INSERT INTO DndDb.dbo.InventoryItemSection (ItemId, SortOrder, Title, Body, IsRevealed)
VALUES (@itemId, @sortOrder, @title, @body, @isRevealed)", conn, transaction);
                    sectionCmd.Parameters.Add("@itemId", SqlDbType.Int).Value = ItemId;
                    sectionCmd.Parameters.Add("@sortOrder", SqlDbType.Int).Value = i;
                    sectionCmd.Parameters.Add("@title", SqlDbType.VarChar).Value = section.Title ?? "";
                    sectionCmd.Parameters.Add("@body", SqlDbType.VarChar).Value = section.Body ?? "";
                    sectionCmd.Parameters.Add("@isRevealed", SqlDbType.Bit).Value = section.IsRevealed;
                    sectionCmd.ExecuteNonQuery();
                }

                transaction.Commit();
                connections.SQLCloseConnection(conn);

                return ItemId;
            }
            catch (Exception ex)
            {
                return 0;
            }

        }

        public bool UpdateInventoryItem(UpdateInventoryItemRequest request)
        {
            try
            {
                SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);

                string UpdateInventoryItem = @"UPDATE DndDb.dbo.Inventory
SET ItemName = @itemName, Description = @itemDescription, Detail = @itemDetail, UpdateTime = @updateTime, ItemType = ISNULL(@itemType, ItemType)
WHERE Id = @itemId AND UserId = @userId";

                SqlCommand cmd = new SqlCommand(UpdateInventoryItem, conn);

                cmd.Parameters.Add("@userId", System.Data.SqlDbType.Int).Value = request.UserId;
                cmd.Parameters.Add("@itemName", System.Data.SqlDbType.VarChar).Value = request.ItemName;
                cmd.Parameters.Add("@itemDescription", System.Data.SqlDbType.VarChar).Value = request.ItemDescription;
                cmd.Parameters.Add("@itemDetail", System.Data.SqlDbType.VarChar).Value = request.ItemDetail;
                cmd.Parameters.Add("@updateTime", System.Data.SqlDbType.BigInt).Value = request.UpdateTime;
                cmd.Parameters.Add("@itemId", System.Data.SqlDbType.Int).Value = request.ItemId;
                cmd.Parameters.Add("@itemType", SqlDbType.TinyInt).Value = request.ItemType ?? (object)DBNull.Value;

                int rowsAffected = cmd.ExecuteNonQuery();
                connections.SQLCloseConnection(conn);
                return rowsAffected > 0;

            }
            catch (Exception ex)
            {
                return false;
            }
        }

        public DataTable? getInventoryItems(int userId, int campaignId)
        {
            try
            {
                SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);

                string GetInventoryItems = @"SELECT Id, CampaignId, PlayerId, ItemName, Description, Detail, UpdateTime, ItemType
FROM DndDb.dbo.Inventory
WHERE UserId = @userId AND CampaignId = @campaignId";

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
                return false;
            }
        }

        public DataTable? getPlayerInventory(int playerId, int campaignId)
        {
            try
            {
                SqlConnection conn = new SqlConnection();
                connections.SqlOpenConnection(conn);

                string GetInventoryItems = @"SELECT Id, CampaignId, PlayerId, ItemName, Description, Detail, UpdateTime, ItemType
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
                return null;
            }
        }
    

        // ----- Item sections -----
        // Every write is scoped to items the caller created (Inventory.UserId) and stamps the parent
        // item's UpdateTime, so polling clients see the item as changed and re-sync it.

        /// <summary>All sections for items in a campaign that the user created (the GM's view).</summary>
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
            catch
            {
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
            catch
            {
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
            catch
            {
                return null;
            }
        }
    }
}
