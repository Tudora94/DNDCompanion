USE DndDb

-- #176 sections 5, 6 and 7: the live table, combat and the player's session.
-- Re-runnable: every table and column is added only if it's missing.

-- Who's connected: the last time each player's app asked for the session (ms). Death saves while they're down.
IF COL_LENGTH('DndDb.dbo.SessionAttendee', 'LastSeenTime') IS NULL
	ALTER TABLE SessionAttendee ADD LastSeenTime bigint NULL;
IF COL_LENGTH('DndDb.dbo.SessionAttendee', 'DeathSuccesses') IS NULL
	ALTER TABLE SessionAttendee ADD DeathSuccesses tinyint NOT NULL DEFAULT 0;
IF COL_LENGTH('DndDb.dbo.SessionAttendee', 'DeathFailures') IS NULL
	ALTER TABLE SessionAttendee ADD DeathFailures tinyint NOT NULL DEFAULT 0;

-- What a pop-up is about: 0 general, 1 item received, 2 secret revealed, 3 someone new, 4 coins.
IF COL_LENGTH('DndDb.dbo.SessionNotice', 'Kind') IS NULL
	ALTER TABLE SessionNotice ADD Kind tinyint NOT NULL DEFAULT 0;

-- Undo: what to put back if the GM undoes this entry (JSON). NULL = can't be undone.
IF COL_LENGTH('DndDb.dbo.SessionEvent', 'UndoJson') IS NULL
	ALTER TABLE SessionEvent ADD UndoJson nvarchar(max) NULL;

-- Combat: HP dice for rolled HP, what happened to an NPC at 0 HP (1 dead, 2 knocked out, 3 fled),
-- and monsters taken out of the fight (kept so the GM can undo it).
IF COL_LENGTH('DndDb.dbo.Combatant', 'HpDice') IS NULL
	ALTER TABLE Combatant ADD HpDice nvarchar(30) NULL;
IF COL_LENGTH('DndDb.dbo.Combatant', 'Fate') IS NULL
	ALTER TABLE Combatant ADD Fate tinyint NULL;
IF COL_LENGTH('DndDb.dbo.Combatant', 'Removed') IS NULL
	ALTER TABLE Combatant ADD Removed bit NOT NULL DEFAULT 0;

-- Conditions that last a number of rounds. They count down at the end of the combatant's turn.
IF OBJECT_ID('DndDb.dbo.CombatCondition')
	IS NULL
	BEGIN
CREATE TABLE CombatCondition
(
CombatantId int NOT NULL foreign key references Combatant(Id),
Condition nvarchar(50) NOT NULL,
RoundsLeft int NOT NULL,
primary key (CombatantId, Condition)
)
END;

-- The GM asks for a roll: CharacterId NULL = everyone at the table. Kind 1 ability check, 2 saving throw.
IF OBJECT_ID('DndDb.dbo.RollRequest')
	IS NULL
	BEGIN
CREATE TABLE RollRequest
(
Id int Identity(1,1) primary key,
SessionId int NOT NULL foreign key references CampaignSession(Id),
CharacterId int NULL foreign key references PlayerCharacterName(Id),
Kind tinyint NOT NULL,
Ability char(3) NOT NULL,
Dc int NOT NULL,
Closed bit NOT NULL DEFAULT 0,
CreatedTime bigint NOT NULL
)
END;

-- One row per character asked. Total is NULL until they send it.
IF OBJECT_ID('DndDb.dbo.RollResult')
	IS NULL
	BEGIN
CREATE TABLE RollResult
(
RequestId int NOT NULL foreign key references RollRequest(Id),
CharacterId int NOT NULL foreign key references PlayerCharacterName(Id),
Total int NULL,
SentTime bigint NULL,
primary key (RequestId, CharacterId)
)
END;

-- The party fund: coins the GM gives to the whole party (gp). Its own table, because CreateCampaign inserts
-- into CampaignName without naming columns.
IF OBJECT_ID('DndDb.dbo.PartyFund')
	IS NULL
	BEGIN
CREATE TABLE PartyFund
(
CampaignId int NOT NULL primary key foreign key references CampaignName(Id),
Gold int NOT NULL DEFAULT 0
)
END;
