USE DndDb

-- #135 Spell slots and short rests.
-- CharacterSheet.SpellSlotsUsed: how many slots of each spell level (1-9) are spent, as "1,0,0,0,0,0,0,0,0". NULL means
-- none are spent. Each level's maximum comes from the class's level table in RulesEntry; a long rest clears this.
-- CampaignSession.ShortRestTime: when the GM called a short rest that hasn't ended yet (NULL when there's none). While
-- it's set, players spend Hit Dice on their phones.
-- Re-runnable: each change is made only if it hasn't been.

IF COL_LENGTH('DndDb.dbo.CharacterSheet', 'SpellSlotsUsed') IS NULL
	ALTER TABLE CharacterSheet ADD SpellSlotsUsed varchar(40) NULL;
IF COL_LENGTH('DndDb.dbo.CampaignSession', 'ShortRestTime') IS NULL
	ALTER TABLE CampaignSession ADD ShortRestTime bigint NULL;
