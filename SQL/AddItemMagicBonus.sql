USE DndDb

-- #221 A weapon's magic bonus (+1, +2 or +3), added to its attack and damage rolls on the character sheet.
-- Re-runnable: the column is added only if it's missing.
IF COL_LENGTH('DndDb.dbo.Inventory', 'MagicBonus') IS NULL
	ALTER TABLE Inventory ADD MagicBonus tinyint NOT NULL DEFAULT 0;
