USE DndDb

-- #266 Which SRD monster a library monster was copied from (its RulesEntry.EntryKey, kind 'monster'), so the app can
-- tell the GM's own monsters from SRD copies ("Mine only" shows only their own). Null for monsters the GM made, and
-- for copies made before this script. Re-runnable: the column is added only if it isn't there.

IF COL_LENGTH('DndDb.dbo.Monster', 'SrdKey') IS NULL
	ALTER TABLE Monster ADD SrdKey nvarchar(100) NULL;
