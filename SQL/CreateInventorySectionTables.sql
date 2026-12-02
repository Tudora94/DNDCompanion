USE DndDb

-- Item type: 0 = Item, 1 = Quest item, 2 = Handout
IF COL_LENGTH('DndDb.dbo.Inventory', 'ItemType') IS NULL
	BEGIN
ALTER TABLE Inventory ADD ItemType tinyint NOT NULL DEFAULT 0
END;

-- Extra sections of an item's description that the DM can reveal to players one at a time.
-- Players only ever receive sections where IsRevealed = 1.
IF OBJECT_ID('DndDb.dbo.InventoryItemSection')
	IS NULL
	BEGIN
CREATE TABLE InventoryItemSection
(
Id int Identity(1,1) primary key,
ItemId int NOT NULL foreign key references Inventory(Id),
SortOrder int NOT NULL DEFAULT 0,
Title varchar(255) NOT NULL DEFAULT '',
Body varchar(max) NOT NULL DEFAULT '',
IsRevealed bit NOT NULL DEFAULT 0
)
END;
