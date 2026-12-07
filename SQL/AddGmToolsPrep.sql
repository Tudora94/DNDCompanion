USE DndDb

-- #222 Encounters and NPCs prepared in GM tools before they're in a campaign, and gold as encounter loot.
-- Re-runnable: each change is made only if it hasn't been.

-- Who owns an NPC or a prepared encounter. Set from the campaign for existing rows; it's the only owner of one that
-- isn't in a campaign yet (CampaignId NULL).
IF COL_LENGTH('DndDb.dbo.Npc', 'UserId') IS NULL
	ALTER TABLE Npc ADD UserId int NULL;
IF COL_LENGTH('DndDb.dbo.PreparedEncounter', 'UserId') IS NULL
	ALTER TABLE PreparedEncounter ADD UserId int NULL;
GO

UPDATE N SET UserId = C.UserId FROM DndDb.dbo.Npc AS N JOIN DndDb.dbo.CampaignName AS C ON N.CampaignId = C.Id WHERE N.UserId IS NULL;
UPDATE P SET UserId = C.UserId FROM DndDb.dbo.PreparedEncounter AS P JOIN DndDb.dbo.CampaignName AS C ON P.CampaignId = C.Id WHERE P.UserId IS NULL;

IF EXISTS (SELECT 1 FROM sys.columns WHERE object_id = OBJECT_ID('DndDb.dbo.Npc') AND name = 'CampaignId' AND is_nullable = 0)
	ALTER TABLE Npc ALTER COLUMN CampaignId int NULL;
IF EXISTS (SELECT 1 FROM sys.columns WHERE object_id = OBJECT_ID('DndDb.dbo.PreparedEncounter') AND name = 'CampaignId' AND is_nullable = 0)
	ALTER TABLE PreparedEncounter ALTER COLUMN CampaignId int NULL;

-- Gold (gp) to hand out after the fight.
IF COL_LENGTH('DndDb.dbo.PreparedEncounter', 'LootGold') IS NULL
	ALTER TABLE PreparedEncounter ADD LootGold int NOT NULL DEFAULT 0;

-- A fight's gold, copied from its prepared encounter when it starts. Once the fight ends it waits in the GM's Loot tab
-- until they give it out or skip it, which clears it.
IF COL_LENGTH('DndDb.dbo.Encounter', 'LootGold') IS NULL
	ALTER TABLE Encounter ADD LootGold int NULL;
