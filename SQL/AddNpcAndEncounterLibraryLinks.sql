USE DndDb

-- #238 Which GM tools NPC or encounter a campaign's copy came from, so a campaign can list what it already has, as
-- Inventory.LibraryItemId does for items. Null for one made in the campaign, and for copies made before this script.
-- Re-runnable: each change is made only if it hasn't been.

IF COL_LENGTH('DndDb.dbo.Npc', 'LibraryNpcId') IS NULL
	ALTER TABLE Npc ADD LibraryNpcId int NULL;
IF COL_LENGTH('DndDb.dbo.PreparedEncounter', 'LibraryEncounterId') IS NULL
	ALTER TABLE PreparedEncounter ADD LibraryEncounterId int NULL;
