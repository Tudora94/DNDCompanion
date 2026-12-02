USE DndDb

-- Campaign journal: DM session recaps and player notes.
-- An entry is visible to its author, and to everyone in the campaign when IsShared = 1.
-- Only the author can edit or delete it.
IF OBJECT_ID('DndDb.dbo.CampaignJournalEntry')
	IS NULL
	BEGIN
CREATE TABLE CampaignJournalEntry
(
Id int Identity(1,1) primary key,
CampaignId int NOT NULL foreign key references CampaignName(Id),
AuthorUserId int NOT NULL foreign key references Users(Id),
Title varchar(255) NOT NULL DEFAULT '',
Body varchar(max) NOT NULL DEFAULT '',
SessionDate date NOT NULL,
IsShared bit NOT NULL DEFAULT 1,
CreatedTime BIGINT NOT NULL DEFAULT 0,
UpdateTime BIGINT NOT NULL DEFAULT 0
)
END;
