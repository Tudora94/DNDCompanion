USE DndDb

-- Every choice made in the character creation wizard (#162): class, background, species and their sub-choices,
-- ability scores, skills, tools, feats, languages, equipment. BuildJson is the app's CharacterBuild, described in
-- docs/rules-data.md. The keys refer to RulesEntry rows of the same RulesVersion. One build per character; the
-- character sheet (CharacterSheet) is filled in from it when the character is created.
IF OBJECT_ID('DndDb.dbo.CharacterBuild')
	IS NULL
	BEGIN
CREATE TABLE CharacterBuild
(
CharacterId int NOT NULL primary key foreign key references PlayerCharacterName(Id),
RulesVersion varchar(20) NOT NULL,
ClassKey varchar(100) NOT NULL,
BackgroundKey varchar(100) NOT NULL,
SpeciesKey varchar(100) NOT NULL,
BuildJson nvarchar(max) NOT NULL CHECK (ISJSON(BuildJson) = 1),
UpdateTime BIGINT NOT NULL DEFAULT 0
)
END;
