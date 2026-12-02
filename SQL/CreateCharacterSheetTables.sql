USE DndDb

-- One sheet per character. The owning player edits it; the DM of the character's campaign can read it.
-- Conditions is a comma-separated list of condition names (e.g. 'Poisoned,Prone').
IF OBJECT_ID('DndDb.dbo.CharacterSheet')
	IS NULL
	BEGIN
CREATE TABLE CharacterSheet
(
CharacterId int NOT NULL primary key foreign key references PlayerCharacterName(Id),
ClassName varchar(100) NOT NULL DEFAULT '',
Race varchar(100) NOT NULL DEFAULT '',
Level int NOT NULL DEFAULT 1,
MaxHp int NOT NULL DEFAULT 0,
CurrentHp int NOT NULL DEFAULT 0,
TempHp int NOT NULL DEFAULT 0,
ArmorClass int NOT NULL DEFAULT 10,
Speed int NOT NULL DEFAULT 30,
Strength int NOT NULL DEFAULT 10,
Dexterity int NOT NULL DEFAULT 10,
Constitution int NOT NULL DEFAULT 10,
Intelligence int NOT NULL DEFAULT 10,
Wisdom int NOT NULL DEFAULT 10,
Charisma int NOT NULL DEFAULT 10,
Gold int NOT NULL DEFAULT 0,
Conditions varchar(500) NOT NULL DEFAULT '',
Notes varchar(max) NOT NULL DEFAULT '',
UpdateTime BIGINT NOT NULL DEFAULT 0
)
END;
