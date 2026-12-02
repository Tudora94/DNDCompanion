USE DndDb

-- Combat inside a live session. One active encounter (Status 1 or 2) per session at a time.
IF OBJECT_ID('DndDb.dbo.Encounter')
	IS NULL
	BEGIN
CREATE TABLE Encounter
(
Id int Identity(1,1) primary key,
SessionId int NOT NULL foreign key references CampaignSession(Id),
Status tinyint NOT NULL DEFAULT 1, -- 1 = rolling initiative, 2 = fighting, 3 = ended
Round int NOT NULL DEFAULT 1,
CurrentCombatantId int NULL,
StartedTime BIGINT NOT NULL DEFAULT 0,
EndedTime BIGINT NULL
)
END;

-- Everyone in a fight. Characters keep their HP and conditions on their sheet; monsters keep theirs here.
IF OBJECT_ID('DndDb.dbo.Combatant')
	IS NULL
	BEGIN
CREATE TABLE Combatant
(
Id int Identity(1,1) primary key,
EncounterId int NOT NULL foreign key references Encounter(Id),
Kind tinyint NOT NULL, -- 0 = character, 1 = monster
CharacterId int NULL foreign key references PlayerCharacterName(Id),
Name nvarchar(100) NOT NULL,
Initiative int NULL,
InitiativeBonus int NOT NULL DEFAULT 0,
Hp int NOT NULL DEFAULT 0,
MaxHp int NOT NULL DEFAULT 0,
TempHp int NOT NULL DEFAULT 0,
ArmorClass int NOT NULL DEFAULT 10,
Conditions nvarchar(500) NOT NULL DEFAULT '',
SortOrder int NOT NULL DEFAULT 0,
JoinedOrder int NOT NULL DEFAULT 0
)
END;

-- The session log can now point at a monster, and records the combat round (0 = rolling initiative).
IF COL_LENGTH('DndDb.dbo.SessionEvent', 'TargetCombatantId') IS NULL
	BEGIN
ALTER TABLE SessionEvent ADD TargetCombatantId int NULL
END;
IF COL_LENGTH('DndDb.dbo.SessionEvent', 'Round') IS NULL
	BEGIN
ALTER TABLE SessionEvent ADD Round int NULL
END;
