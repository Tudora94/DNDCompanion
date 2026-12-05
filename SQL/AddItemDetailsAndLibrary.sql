USE DndDb

-- #176 section 2: item details, unidentified names, charges, and the GM's item library.
-- Re-runnable: each column is added only if it's missing.

-- What players see while the item is unidentified. NULL or '' = no separate name.
IF COL_LENGTH('DndDb.dbo.Inventory', 'ShownName') IS NULL
	ALTER TABLE Inventory ADD ShownName nvarchar(255) NULL;
-- 0 while players see ShownName instead of the real name.
IF COL_LENGTH('DndDb.dbo.Inventory', 'NameRevealed') IS NULL
	ALTER TABLE Inventory ADD NameRevealed bit NOT NULL DEFAULT 1;
-- 1 Weapon, 2 Armour, 3 Wondrous, 4 Consumable, 5 Gear. NULL = not set.
IF COL_LENGTH('DndDb.dbo.Inventory', 'Category') IS NULL
	ALTER TABLE Inventory ADD Category tinyint NULL;
-- 1 Common, 2 Uncommon, 3 Rare, 4 Very rare, 5 Legendary, 6 Artifact. NULL = not set.
IF COL_LENGTH('DndDb.dbo.Inventory', 'Rarity') IS NULL
	ALTER TABLE Inventory ADD Rarity tinyint NULL;
IF COL_LENGTH('DndDb.dbo.Inventory', 'Attunement') IS NULL
	ALTER TABLE Inventory ADD Attunement bit NOT NULL DEFAULT 0;
IF COL_LENGTH('DndDb.dbo.Inventory', 'Quantity') IS NULL
	ALTER TABLE Inventory ADD Quantity int NOT NULL DEFAULT 1;
-- Charges: NULL MaxCharges = the item has none.
IF COL_LENGTH('DndDb.dbo.Inventory', 'MaxCharges') IS NULL
	ALTER TABLE Inventory ADD MaxCharges int NULL;
IF COL_LENGTH('DndDb.dbo.Inventory', 'Charges') IS NULL
	ALTER TABLE Inventory ADD Charges int NULL;
-- When charges come back: 0 never, 1 at dawn, 2 after a long rest, 3 after a short rest.
IF COL_LENGTH('DndDb.dbo.Inventory', 'ChargeRecovery') IS NULL
	ALTER TABLE Inventory ADD ChargeRecovery tinyint NOT NULL DEFAULT 0;
-- Weapons and armour.
IF COL_LENGTH('DndDb.dbo.Inventory', 'Damage') IS NULL
	ALTER TABLE Inventory ADD Damage nvarchar(50) NULL;
IF COL_LENGTH('DndDb.dbo.Inventory', 'Properties') IS NULL
	ALTER TABLE Inventory ADD Properties nvarchar(255) NULL;
IF COL_LENGTH('DndDb.dbo.Inventory', 'ArmorClass') IS NULL
	ALTER TABLE Inventory ADD ArmorClass int NULL;
-- Consumables: 0 none, 1 heals, 2 deals damage, 3 other; and the roll, e.g. 2d4+2.
IF COL_LENGTH('DndDb.dbo.Inventory', 'UseEffect') IS NULL
	ALTER TABLE Inventory ADD UseEffect tinyint NOT NULL DEFAULT 0;
IF COL_LENGTH('DndDb.dbo.Inventory', 'UseRoll') IS NULL
	ALTER TABLE Inventory ADD UseRoll nvarchar(50) NULL;
-- The GM's library: their reusable items, kept apart from any campaign (CampaignId is NULL).
IF COL_LENGTH('DndDb.dbo.Inventory', 'IsLibrary') IS NULL
	ALTER TABLE Inventory ADD IsLibrary bit NOT NULL DEFAULT 0;
-- On a campaign item: the library item it was copied from, for the library's "Used in" line.
IF COL_LENGTH('DndDb.dbo.Inventory', 'LibraryItemId') IS NULL
	ALTER TABLE Inventory ADD LibraryItemId int NULL;
