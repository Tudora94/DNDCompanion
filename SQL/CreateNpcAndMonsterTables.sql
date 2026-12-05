USE DndDb

-- #176 sections 3 and 4: the GM's NPCs and monster library, and using them in prepared encounters and fights.
-- Re-runnable: tables and columns are added only if they're missing.

-- NPCs belong to a campaign. Players only learn about them once the GM introduces them.
IF OBJECT_ID('DndDb.dbo.Npc') IS NULL
CREATE TABLE Npc
(
Id int Identity(1,1) primary key,
CampaignId int NOT NULL foreign key references CampaignName(Id),
Name nvarchar(90) NOT NULL,
-- What the party calls them until the GM reveals the real name. NULL or '' = no separate name.
ShownName nvarchar(90) NULL,
NameRevealed bit NOT NULL DEFAULT 1,
Role nvarchar(100) NOT NULL DEFAULT '',
Location nvarchar(100) NOT NULL DEFAULT '',
Faction nvarchar(100) NOT NULL DEFAULT '',
-- 1 Alive, 2 Dead, 3 Missing, 4 Captured.
Status tinyint NOT NULL DEFAULT 1,
-- 0 not set, 1 Friendly, 2 Neutral, 3 Hostile. GM only.
Attitude tinyint NOT NULL DEFAULT 0,
-- The monster whose stats they were given, if any (for the label; the stats are copied below).
StatMonsterId int NULL,
MaxHp int NOT NULL DEFAULT 4,
-- Carries over from one fight to the next.
CurrentHp int NOT NULL DEFAULT 4,
ArmorClass int NOT NULL DEFAULT 10,
InitiativeBonus int NOT NULL DEFAULT 0,
-- Players see the description once introduced; GM notes never.
Description nvarchar(max) NOT NULL DEFAULT '',
Notes nvarchar(max) NOT NULL DEFAULT '',
Introduced bit NOT NULL DEFAULT 0,
UpdateTime bigint NOT NULL DEFAULT 0
);

IF OBJECT_ID('DndDb.dbo.NpcSection') IS NULL
CREATE TABLE NpcSection
(
Id int Identity(1,1) primary key,
NpcId int NOT NULL foreign key references Npc(Id),
Title nvarchar(255) NOT NULL DEFAULT '',
Body nvarchar(max) NOT NULL DEFAULT '',
IsRevealed bit NOT NULL DEFAULT 0,
SortOrder int NOT NULL DEFAULT 0
);

-- The GM's own monsters, reusable across campaigns.
IF OBJECT_ID('DndDb.dbo.Monster') IS NULL
CREATE TABLE Monster
(
Id int Identity(1,1) primary key,
UserId int NOT NULL,
Name nvarchar(90) NOT NULL,
-- Shown in the players' turn order instead of the real name. NULL or '' = no separate name.
ShownName nvarchar(90) NULL,
Hp int NOT NULL,
HpDice nvarchar(30) NULL,
ArmorClass int NOT NULL DEFAULT 10,
InitiativeBonus int NOT NULL DEFAULT 0,
Cr nvarchar(10) NULL,
Abilities nvarchar(max) NOT NULL DEFAULT '',
UpdateTime bigint NOT NULL DEFAULT 0
);

IF OBJECT_ID('DndDb.dbo.MonsterAttack') IS NULL
CREATE TABLE MonsterAttack
(
Id int Identity(1,1) primary key,
MonsterId int NOT NULL foreign key references Monster(Id),
Name nvarchar(90) NOT NULL,
ToHit int NULL,
Damage nvarchar(50) NOT NULL DEFAULT '',
SortOrder int NOT NULL DEFAULT 0
);

-- A prepared encounter's monster can come from the library or be an NPC (current stats are read when the fight starts).
IF COL_LENGTH('DndDb.dbo.PreparedMonster', 'MonsterId') IS NULL
	ALTER TABLE PreparedMonster ADD MonsterId int NULL;
IF COL_LENGTH('DndDb.dbo.PreparedMonster', 'NpcId') IS NULL
	ALTER TABLE PreparedMonster ADD NpcId int NULL;
IF COL_LENGTH('DndDb.dbo.PreparedMonster', 'ShownName') IS NULL
	ALTER TABLE PreparedMonster ADD ShownName nvarchar(90) NULL;

-- In a fight, Name is what everyone sees. RealName is set (GM only) while players see a cover name instead.
IF COL_LENGTH('DndDb.dbo.Combatant', 'RealName') IS NULL
	ALTER TABLE Combatant ADD RealName nvarchar(100) NULL;
IF COL_LENGTH('DndDb.dbo.Combatant', 'NpcId') IS NULL
	ALTER TABLE Combatant ADD NpcId int NULL;
IF COL_LENGTH('DndDb.dbo.Combatant', 'MonsterId') IS NULL
	ALTER TABLE Combatant ADD MonsterId int NULL;
