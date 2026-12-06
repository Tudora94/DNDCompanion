USE DndDb

-- #187 Session history: link the GM's recap (and their private notes) to the session it's about, so the campaign
-- page can list past sessions by title and open each one's recap.
-- Re-runnable: the column, key and index are added only if they're missing.

-- The session a journal entry recaps. NULL for every other entry, and for recaps saved before this script.
IF COL_LENGTH('DndDb.dbo.CampaignJournalEntry', 'SessionId') IS NULL
	ALTER TABLE CampaignJournalEntry ADD SessionId int NULL;
GO

IF OBJECT_ID('DndDb.dbo.FK_CampaignJournalEntry_Session') IS NULL
	ALTER TABLE CampaignJournalEntry ADD CONSTRAINT FK_CampaignJournalEntry_Session
		FOREIGN KEY (SessionId) REFERENCES CampaignSession(Id);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'IX_CampaignJournalEntry_SessionId' AND object_id = OBJECT_ID('DndDb.dbo.CampaignJournalEntry'))
	CREATE INDEX IX_CampaignJournalEntry_SessionId ON CampaignJournalEntry (SessionId);
GO
