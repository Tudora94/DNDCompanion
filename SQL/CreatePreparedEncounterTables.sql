USE DndDb

-- Fights the DM prepares ahead of a session: monsters, notes, and loot to hand out afterwards.
IF OBJECT_ID('DndDb.dbo.PreparedEncounter')
	IS NULL
	BEGIN
CREATE TABLE PreparedEncounter
(
Id int Identity(1,1) primary key,
CampaignId int NOT NULL foreign key references CampaignName(Id),
Name nvarchar(100) NOT NULL,
Notes nvarchar(max) NOT NULL DEFAULT '',
TimesRun int NOT NULL DEFAULT 0,
UpdateTime BIGINT NOT NULL DEFAULT 0
)
END;

IF OBJECT_ID('DndDb.dbo.PreparedMonster')
	IS NULL
	BEGIN
CREATE TABLE PreparedMonster
(
Id int Identity(1,1) primary key,
PreparedEncounterId int NOT NULL foreign key references PreparedEncounter(Id),
Name nvarchar(90) NOT NULL,
Hp int NOT NULL,
ArmorClass int NOT NULL,
InitiativeBonus int NOT NULL DEFAULT 0,
Count int NOT NULL DEFAULT 1,
SortOrder int NOT NULL DEFAULT 0
)
END;

-- Loot set aside for a prepared encounter (cleared when the item is handed out or the encounter deleted).
IF COL_LENGTH('DndDb.dbo.Inventory', 'PreparedEncounterId') IS NULL
	BEGIN
ALTER TABLE Inventory ADD PreparedEncounterId int NULL foreign key references PreparedEncounter(Id)
END;

-- Which prepared encounter a fight was started from, if any.
IF COL_LENGTH('DndDb.dbo.Encounter', 'PreparedEncounterId') IS NULL
	BEGIN
ALTER TABLE Encounter ADD PreparedEncounterId int NULL foreign key references PreparedEncounter(Id)
END;
