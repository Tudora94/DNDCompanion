USE DndDb

-- Rules content for the app (#133, #162): classes, backgrounds, species, feats, skills, tools, languages, weapons...
-- One row per entry. Kind says what it is; DataJson holds the details in the shape described in docs/rules-data.md.
-- Source is 'SRD 5.2.1' for the seeded rules (SeedSrd521Level1Rules.sql) and something else (e.g. 'Homebrew') for
-- anything added later, so re-seeding never touches homebrew rows.
IF OBJECT_ID('DndDb.dbo.RulesEntry')
	IS NULL
	BEGIN
CREATE TABLE RulesEntry
(
Id int Identity(1,1) primary key,
RulesVersion varchar(20) NOT NULL,
Kind varchar(30) NOT NULL,
EntryKey varchar(100) NOT NULL,
Name nvarchar(200) NOT NULL,
Source nvarchar(100) NOT NULL DEFAULT 'SRD 5.2.1',
SortOrder int NOT NULL DEFAULT 0,
DataJson nvarchar(max) NOT NULL DEFAULT '{}' CHECK (ISJSON(DataJson) = 1),
UpdateTime BIGINT NOT NULL DEFAULT 0,
CONSTRAINT UQ_RulesEntry_Key UNIQUE (RulesVersion, Kind, EntryKey)
)
END;
