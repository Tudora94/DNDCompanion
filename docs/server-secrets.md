# Server secrets (JWT key and SQL password)

The API needs two secrets. Neither is in the repository; the server **refuses to start** if either is missing (#124).

| Setting | What it is | Production source | Environment variable |
|---|---|---|---|
| `AppSettings:Token` | Key that signs and checks login tokens (HMAC-SHA512, at least 64 characters) | GitHub secret `JWT_SIGNING_KEY` | `AppSettings__Token` |
| `Sql:Password` | Password of the SQL login the API uses | GitHub secret `SQL_PASS` | `Sql__Password` |

Not secret (in `DndServer/appsettings.json`):

| Setting | Production | Blank or missing means |
|---|---|---|
| `Sql:DataSource` | `WIN-3J08I5JCCBG\SQLEXPRESS`, the hosted server (#192) | this machine's name |
| `Sql:Database` | `Master` (the API names `DndDb` in its queries) | `Master` |
| `Sql:UserId` | `DnDLogin` | `DnDLogin` |
| `Sql:Encrypt` | `true` | `false` |
| `Sql:TrustServerCertificate` | `true`: SQL Express uses its own self-signed certificate, the same as ticking "Trust server certificate" in SSMS | `false` |

`appsettings.Development.json` sets the data source back to blank and turns encryption off, so local runs use the SQL Server on your own machine. Override any of these with environment variables, e.g. `Sql__DataSource`.

## Production

`.github/workflows/Publish-Dnd-server.yml` writes both secrets into the published `appsettings.json` just before zipping the deploy package. It does this after the build artifact is uploaded, so the artifact you can download from the Actions run never contains them. The job fails if either secret is missing, or if the JWT key is shorter than 64 characters.

The committed `appsettings.json` has empty values. Don't put real values in it.

## Local development

Use user-secrets (stored outside the repo, loaded when `ASPNETCORE_ENVIRONMENT=Development`):

```bash
cd DndServer
dotnet user-secrets set AppSettings:Token "$(openssl rand -base64 64 | tr -d '\n')"
dotnet user-secrets set Sql:Password "<your local DnDLogin password>"
```

Or set the environment variables `AppSettings__Token` and `Sql__Password`. The e2e runner (`tests/e2e/run.sh`) makes its own random values for every run.

## Creating the SQL login

On a new server, `SQL/InstallFreshDatabase.sql` creates the login along with the database and every table (see `SQL/README.md`). It takes the password as a sqlcmd variable:

```bash
sqlcmd -S <server> -E -C -i SQL/InstallFreshDatabase.sql -v SqlPassword="<password>"
```

In SSMS, turn on SQLCMD mode (Query menu) and add `:setvar SqlPassword "<password>"` at the top. The login it creates is `db_owner` of `DndDb` only. If `DnDLogin` already exists, its password is left as it is; change it with `ALTER LOGIN` (see Rotating).

The older `SQL/CreateServerUser.sql` creates just the login, as `sysadmin`, and takes the same `-v SqlPassword`. Prefer the install script.

## Rotating

1. Generate new values: `openssl rand -base64 64` for the JWT key, and a long random password for SQL. Avoid `'` in the SQL password.
2. On the SQL Server: `ALTER LOGIN [DnDLogin] WITH PASSWORD = N'<new password>';`
3. Update the `JWT_SIGNING_KEY` and `SQL_PASS` repository secrets (Settings → Secrets and variables → Actions).
4. Deploy (a PR into `Main`, or run the workflow by hand). Between step 2 and the deploy finishing, the running API can't reach the database, so do these close together.

Changing the JWT key **signs everyone out once**: tokens signed with the old key are rejected, and the app and portal ask people to sign in again.

The values committed before #124 are still in git history, so they must be treated as public and never reused.
