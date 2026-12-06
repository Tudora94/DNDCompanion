USE DndDb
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
