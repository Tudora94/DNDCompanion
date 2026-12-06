USE DndDb

-- #176 sections 8 and 9: archiving a campaign, and levels the GM awards for players to take.
-- Re-runnable: every column is added only if it's missing.

-- An archived campaign can't start new sessions; everyone can still read its journal and recaps. The GM can restore it.
IF COL_LENGTH('DndDb.dbo.CampaignName', 'Archived') IS NULL
	ALTER TABLE CampaignName ADD Archived bit NOT NULL DEFAULT 0;

-- The GM has awarded this character a level that its player hasn't taken yet.
IF COL_LENGTH('DndDb.dbo.PlayerCharacterName', 'LevelUpPending') IS NULL
	ALTER TABLE PlayerCharacterName ADD LevelUpPending bit NOT NULL DEFAULT 0;
GO

-- The two procedures below inserted without naming columns, so the new columns above broke them. These are the same
-- procedures as CreateCampaignSpo.sql and AddPlayerNameSpo.sql, with the columns named; recreated here so a database
-- that already has them is fixed by running this script.
CREATE OR ALTER PROCEDURE CreateCampaign
	@userName nvarchar(255),
	@campaignName nvarchar(255),
	@updateTime BIGINT,
	@CampaignId INT OUTPUT

AS
BEGIN
	DECLARE @userId INT = (SELECT Id FROM DndDb.dbo.Users WHERE username = @username)
	DECLARE @id INT

	INSERT INTO DndDb.dbo.CampaignName (UserId, CampaignName, UpdateTime) VALUES (@userId, @campaignName, @updateTime)

	SET @id = (SELECT Id FROM DndDb.dbo.CampaignName WHERE UserId =@userId AND CampaignName = @campaignName)

	INSERT INTO DndDb.dbo.CampaignData (CampaignId) VALUES (@id)
	INSERT INTO DndDb.dbo.CampaignSourceData (CampaignId) VALUES (@id)

	SET @campaignId = @id
END
GO
CREATE OR ALTER PROCEDURE AddNewPlayer
@name VARCHAR(255),
@userId INT,
@updateTime BIGINT,
@playerId INT OUTPUT
AS
BEGIN

INSERT INTO PlayerCharacterName (UserId, CampaignId, CharacterName, UpdateTime)
VALUES
(
@userId,
NULL,
@name,
@updateTime
)
SET @playerId = (SELECT Id FROM PlayerCharacterName WHERE UserId = @userId AND updateTime = @updateTime)
END
