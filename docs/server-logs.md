# API logs

Where to look when the API returns errors on the server (#197).

## The API's log file

`C:\inetpub\logs\DndServer\api-YYYYMMDD.log`: one file per day, the last 31 kept. It holds:

- **Every unhandled exception, with its stack trace** (`[ERR] ... An unhandled exception was thrown by the application`). This is what's behind a 500.
- **SQL connection failures** (`[ERR] Couldn't open a SQL connection to ...`), with SQL Server's reason: login failed, instance not found, certificate rejected.
- **Every database error the API recovers from** (`[ERR] GmSql.GetNpcs failed`, and so on). These requests don't 500: the app just gets "Couldn't ..." or an empty result, so this is the only place the real reason appears. A step the API deliberately carries on past (a notice, a presence check) is logged at `[WRN]`.
- One line as each request starts and one as it finishes, with the status code and time taken. The request id at the start of each line ties a request to its errors.
- A line at startup naming the SQL server it connects to.

The folder is outside the site so deploys don't delete it. The deploy creates it and gives the `DndServer` app pool write access. To change the path or levels, set `Logging:File` in `appsettings.json`: `PathFormat` (blank turns the file off), `RetainedFileCountLimit` and `LogLevel`. That last one is separate from `Logging:LogLevel`.

Passwords and tokens aren't logged. Request lines include the URL, which carries ids (user, campaign, character) but nothing secret.

## If the API doesn't start at all (HTTP 500.30 or 502.5)

The app fails before it can write its own log, usually because a setting is missing (`AppSettings:Token`, `Sql:Password`). Look in **Event Viewer > Windows Logs > Application**, source **IIS AspNetCore Module V2**: it records the startup exception. Warnings and errors the API logs while running also go there, under the source **.NET Runtime**.

## IIS's own logs

`C:\inetpub\logs\LogFiles\W3SVC<n>\` records every request with its status and sub-status (`sc-substatus`). They don't hold stack traces. The portal is static, so its requests appear only here; a 500 the portal shows comes from the API call it made, so it's in the API's log file.
