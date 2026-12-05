USE DndDb

-- #176 sections 8 and 9: archiving a campaign, and levels the GM awards for players to take.
-- Re-runnable: every column is added only if it's missing.

-- An archived campaign can't start new sessions; everyone can still read its journal and recaps. The GM can restore it.
IF COL_LENGTH('DndDb.dbo.CampaignName', 'Archived') IS NULL
	ALTER TABLE CampaignName ADD Archived bit NOT NULL DEFAULT 0;

-- The GM has awarded this character a level that its player hasn't taken yet.
IF COL_LENGTH('DndDb.dbo.PlayerCharacterName', 'LevelUpPending') IS NULL
	ALTER TABLE PlayerCharacterName ADD LevelUpPending bit NOT NULL DEFAULT 0;
