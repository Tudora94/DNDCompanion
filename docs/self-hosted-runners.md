# Self-hosted deploy runners

Since #257 the deploy workflows don't connect to the servers. Each server runs its own GitHub Actions runner, which
picks up deploy jobs from GitHub over outbound HTTPS. So the servers need **no inbound WinRM (port 5986)**.

| Workflow | Builds on (GitHub-hosted) | Deploys on (self-hosted) |
|---|---|---|
| `Publish-Dnd-server.yml` (`api_v*`, `api_uat_v*`) | checks the tag, `dotnet publish`, uploads the package (no secrets) | writes `JWT_SIGNING_KEY` / `SQL_PASS` into `appsettings.json`, stops the pool, backs up, unpacks, starts |
| `deploy-portal.yml` (`portal_v*`, `portal_uat_v*`) | checks the tag, packages `Portal/site` | backs up, unpacks, recycles the pool; a hosted job then checks the public page |
| `install-database.yml` (manual) | checks the run, uploads `SQL/InstallFreshDatabase.sql` | backs up DndDb, runs the script with `sqlcmd -E` |

The self-hosted jobs never check out the repository. They only download what the hosted job built. They pick a runner by label:

| Server | Labels |
|---|---|
| Production (`www.tudor-enterprises.com`) | `self-hosted`, `Windows`, `dnd-production` |
| UAT (`uat.tudor-enterprises.com`) | `self-hosted`, `Windows`, `dnd-uat` |

If no runner with the label is online, the job waits in the queue (for up to 24 hours) rather than failing.

## Switching over, in this order

1. **Repository settings (do this first: the repo is public).** Settings → Actions → General → *Fork pull request workflows from outside collaborators*: choose **Require approval for all outside collaborators**. A pull request from a fork can change a workflow to `runs-on: dnd-production`, and this setting stops it running until you've read it. `pr-checks.yml` only ever uses GitHub-hosted runners.
2. **A Windows account for each runner.** Create a local account on the server, for example `ghrunner`, with a long random password. It needs:
   - membership of the local **Administrators** group, to stop and start IIS app pools and write to `C:\inetpub\wwwroot` and `C:\Deployment`;
   - a SQL Server login with the **sysadmin** role on the instance, for `install-database.yml` (`sqlcmd -E` signs in as this account): `CREATE LOGIN [SERVERNAME\ghrunner] FROM WINDOWS; ALTER SERVER ROLE sysadmin ADD MEMBER [SERVERNAME\ghrunner];`
   - `sqlcmd` on its PATH.
3. **Install the runner on each server.** Settings → Actions → Runners → **New self-hosted runner** → Windows, x64. Follow the download steps it shows (into `C:\actions-runner`), then run `config.cmd` as an administrator:
   - Runner group: the default.
   - Name: for example `dnd-production`.
   - **Additional labels: `dnd-production`** on production, **`dnd-uat`** on UAT.
   - Work folder: the default `_work`.
   - **Run as service: Y**, and give the `ghrunner` account and its password when asked for the service's user account.

   The runner then appears as *Idle* in Settings → Actions → Runners. `Get-Service "actions.runner.*"` shows the service on the server.
4. **Merge the PR**, then deploy to UAT (`api_uat_v*` and `portal_uat_v*` tags) and check the site, then production.
5. **Close WinRM.** Once both servers have deployed through their runner, remove the inbound rule for 5986 from the firewall (and from any cloud or router firewall in front of it). Then on each server, remove the HTTPS listener and turn off Basic auth:
   ```powershell
   Get-ChildItem WSMan:\localhost\Listener | Where-Object { $_.Keys -contains 'Transport=HTTPS' } | Remove-Item -Recurse
   Set-Item WSMan:\localhost\Service\Auth\Basic $false
   ```
   (Or stop the `WinRM` service altogether if nothing else uses it.)
6. **Delete the old secrets** `WEBDEPLOY_SERVER`, `WEBDEPLOY_USERNAME`, `WEBDEPLOY_PASSWORD` and `WEBDEPLOY_SITE_NAME`, the `DEPLOY_SERVER` variable on the `uat` environment, and the Windows account they used, if nothing else needs it.

## Keeping it safe

- The runner runs whatever a workflow on this repository sends it, as `ghrunner`, an administrator. Only people with write access can push workflows, and fork PRs wait for your approval (step 1). Keep write access to the people who need it, and read any outside PR's workflow changes before approving it.
- Optionally, add **required reviewers** to the `production` environment (Settings → Environments): a production deploy then waits for your click.
- The runner updates itself. If it goes offline, deploys queue until it's back.
- Secrets reach the runner only for jobs in the `production` / `uat` environments. The deploy job deletes its temporary copy of the package (with `appsettings.json`) when it finishes.
