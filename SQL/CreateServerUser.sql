-- One-time server setup: creates the SQL login the API uses (Sql:UserId in appsettings, default DnDLogin).
-- The password is not stored here. Run with sqlcmd (or SSMS in SQLCMD mode) and pass it in:
--   sqlcmd -S <server> -E -i CreateServerUser.sql -v SqlPassword="<the SQL_PASS secret>"
-- To change the password of an existing login instead:
--   ALTER LOGIN [DnDLogin] WITH PASSWORD = N'<new password>';
USE [master]
GO
CREATE LOGIN [DnDLogin] WITH PASSWORD=N'$(SqlPassword)', DEFAULT_DATABASE=[master], CHECK_EXPIRATION=OFF, CHECK_POLICY=OFF
GO
ALTER SERVER ROLE [dbcreator] ADD MEMBER [DnDLogin]
GO
ALTER SERVER ROLE [sysadmin] ADD MEMBER [DnDLogin]
GO
