USE DndDb

-- #228 Starting equipment from the character creator: 0 until the character first joins a campaign, when the server
-- makes the items of its chosen equipment packages (in the same transaction as the join) and sets it to 1, so a
-- character gets them only once. Re-runnable: the column is added only if it's missing.
--
-- Characters made before this script that are already in a campaign keep 0: they get their items the next time
-- they join a campaign. Their GM can add the items by hand instead.
IF COL_LENGTH('DndDb.dbo.CharacterBuild', 'StartingEquipmentGiven') IS NULL
	ALTER TABLE CharacterBuild ADD StartingEquipmentGiven bit NOT NULL DEFAULT 0;
