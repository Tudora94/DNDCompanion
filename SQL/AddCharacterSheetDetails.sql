USE DndDb

-- #185 Character sheet: Hit Dice, the other coins, and proficiencies.
-- Re-runnable: every column is added only if it's missing.

-- Hit Dice spent on short rests; a long rest gives them all back.
IF COL_LENGTH('DndDb.dbo.CharacterSheet', 'HitDiceSpent') IS NULL
	ALTER TABLE CharacterSheet ADD HitDiceSpent int NOT NULL DEFAULT 0;

-- Coins other than gold (Gold is already a column).
IF COL_LENGTH('DndDb.dbo.CharacterSheet', 'Copper') IS NULL
	ALTER TABLE CharacterSheet ADD Copper int NOT NULL DEFAULT 0;
IF COL_LENGTH('DndDb.dbo.CharacterSheet', 'Silver') IS NULL
	ALTER TABLE CharacterSheet ADD Silver int NOT NULL DEFAULT 0;
IF COL_LENGTH('DndDb.dbo.CharacterSheet', 'Electrum') IS NULL
	ALTER TABLE CharacterSheet ADD Electrum int NOT NULL DEFAULT 0;
IF COL_LENGTH('DndDb.dbo.CharacterSheet', 'Platinum') IS NULL
	ALTER TABLE CharacterSheet ADD Platinum int NOT NULL DEFAULT 0;

-- Proficiencies the player set by hand, comma-separated keys such as "save:wis", "skill:arcana", "expertise:stealth".
-- NULL means none set: the app uses the ones from the character's build, if it has one.
IF COL_LENGTH('DndDb.dbo.CharacterSheet', 'Proficiencies') IS NULL
	ALTER TABLE CharacterSheet ADD Proficiencies varchar(1000) NULL;
