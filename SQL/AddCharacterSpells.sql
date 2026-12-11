USE DndDb

-- #136 Spellbook: the spells a character has chosen.
-- CharacterSheet.Spells: JSON, [{"key":"fire-bolt","prepared":true}, ...]: SRD spell keys (RulesEntry kind 'spell')
-- and whether each is prepared. Cantrips are always known. NULL means none. Set with api/Player/SetCharacterSpells.
-- Re-runnable: the column is added only if it hasn't been.

IF COL_LENGTH('DndDb.dbo.CharacterSheet', 'Spells') IS NULL
	ALTER TABLE CharacterSheet ADD Spells nvarchar(max) NULL;
