USE DndDb

-- Live play sessions. One campaign has at most one live session (Status = 1) at a time.
IF OBJECT_ID('DndDb.dbo.CampaignSession')
	IS NULL
	BEGIN
CREATE TABLE CampaignSession
(
Id int Identity(1,1) primary key,
CampaignId int NOT NULL foreign key references CampaignName(Id),
SessionNumber int NOT NULL,
Status tinyint NOT NULL DEFAULT 1, -- 1 = live, 2 = ended
StartedTime BIGINT NOT NULL DEFAULT 0,
EndedTime BIGINT NULL,
UpdateTime BIGINT NOT NULL DEFAULT 0 -- milliseconds; bumped on every change so clients can tell something moved
)
END;

IF OBJECT_ID('DndDb.dbo.SessionAttendee')
	IS NULL
	BEGIN
CREATE TABLE SessionAttendee
(
SessionId int NOT NULL foreign key references CampaignSession(Id),
CharacterId int NOT NULL foreign key references PlayerCharacterName(Id),
primary key (SessionId, CharacterId)
)
END;

-- The session log. Quick HP taps on the same character by the same person within 3 seconds are merged into one row.
IF OBJECT_ID('DndDb.dbo.SessionEvent')
	IS NULL
	BEGIN
CREATE TABLE SessionEvent
(
Id int Identity(1,1) primary key,
SessionId int NOT NULL foreign key references CampaignSession(Id),
Kind tinyint NOT NULL, -- 0 = general, 1 = HP change, 2 = condition, 3 = item, 4 = rest
TargetId int NULL, -- character id for kinds 1-3
ActorUserId int NOT NULL,
Amount int NULL, -- net HP change for kind 1
Text nvarchar(500) NOT NULL,
InRecap bit NOT NULL DEFAULT 0, -- offered in the end-of-session recap draft
CreatedTime BIGINT NOT NULL,
LastTapTime BIGINT NOT NULL
)
END;

-- Pop-ups for a player's phone, e.g. "You received: Amulet of Whispers".
IF OBJECT_ID('DndDb.dbo.SessionNotice')
	IS NULL
	BEGIN
CREATE TABLE SessionNotice
(
Id int Identity(1,1) primary key,
SessionId int NOT NULL foreign key references CampaignSession(Id),
CharacterId int NOT NULL foreign key references PlayerCharacterName(Id),
Title nvarchar(255) NOT NULL,
Body nvarchar(500) NOT NULL DEFAULT '',
CreatedTime BIGINT NOT NULL,
Seen bit NOT NULL DEFAULT 0
)
END;
