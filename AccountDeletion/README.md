# Account deletion web page

A small static web page (HTML, CSS and plain JavaScript; no server code) where people can delete their **TTRPG Digital Companion** account without the app. Google Play requires this web link in addition to the in-app option (Settings → Delete account). Tracked in #128.

It runs as its own IIS application under the main site, for example:

```
https://www.tudor-enterprises.com/account-deletion/
```

## Contents

| Path | What it is |
| --- | --- |
| `site/index.html` | The page: disclosures, sign-in, confirmation and "deleted" steps. |
| `site/app.js` | Sign-in and delete logic. |
| `site/styles.css` | Styles (responsive, WCAG AA contrast). |
| `site/config.json` | **Everything you might want to change:** names, API address, all disclosure text. |
| `site/web.config` | IIS settings: static files only, security headers, `.json` MIME type. |
| `tests/` | Browser test against a mock API (`tests/run.sh`). |
| `../.github/workflows/deploy-account-deletion.yml` | Deploy workflow (run by hand). |

## How it works

1. The page loads `config.json` and shows the Google Play disclosures: app and developer name, how to delete, what's deleted, what's kept and for how long, and when deletion happens. No sign-in is needed to read them.
2. The user signs in with their **username** and password. The page calls the existing API:
   `POST {apiBaseUrl}/api/auth/Login` with `{ "userName": "...", "password": "..." }`.
   The API answers `200` with `{ "success": true, "token": "...", "user": <userId> }`, or `200` with `success: false` for a wrong username or password.
3. The page shows "Signed in as …" and a permanent-deletion warning. The **Permanently Delete My Account** button only turns on once the user types `DELETE`.
4. The page calls `DELETE {apiBaseUrl}/api/auth/DeleteAccount/{userId}` with `Authorization: Bearer <token>`. This is the endpoint the app uses (#121). It deletes the account and its data in one transaction.
5. On `200` (or `204`) the page forgets the token, hides the form and confirms the deletion.

The token is only ever held in a JavaScript variable. It is never written to `localStorage`, `sessionStorage` or cookies. It's dropped on success, on **Cancel and sign out**, and when the user leaves the page. The page sends no cookies to the API.

## Google Play Console setup

1. Deploy the page (below) and open the public URL in a private browser window. Check that it loads without signing in to anything.
2. In Play Console go to **Policy and programs → App content → Data safety** and start or edit the form. In the data deletion questions, Google asks for a **Delete account URL**: paste the page's public URL, for example `https://www.tudor-enterprises.com/account-deletion/`.
3. Make sure your Data safety answers match the "Data that is deleted" and "Data that is kept" sections of this page.

**Before you submit, check these:**
- **Backups.** If the production database is backed up, deleted accounts stay in old backups until those expire. If so, say it on the page: add a line to `dataRetained` and change `retentionPeriod`, for example "Database backups are kept for up to 30 days, then deleted."
- **"Can't sign in?" contact.** There's no password reset, so someone who has forgotten their password can't use this page. Setting `supportEmail` shows a box telling them to email you. That box promises you'll delete the account and reply, so only set it if someone will act on those emails.
- **Test on production** with a throwaway account. Ideally use one that runs a campaign with a session, and also has a character in another user's campaign.

### CORS

**No CORS change is needed in the default setup.** The page and the API are on the same site (`www.tudor-enterprises.com/account-deletion` and `www.tudor-enterprises.com/DndServer`), so the browser treats the API calls as same-origin.

You only need CORS if the page is hosted on a **different** domain or subdomain from the API. In that case:
- Point `apiBaseUrl` at the full API URL, and add the API's origin to the Content-Security-Policy `connect-src` in `web.config`. The deploy workflow does this from the `ACCOUNT_DELETION_API_ORIGIN` variable.
- Allow the page's origin in `DndServer/Program.cs`:
  ```csharp
  builder.Services.AddCors(o => o.AddPolicy("AccountDeletion", p => p
      .WithOrigins("https://account-deletion.example.com")  // the page's origin, no trailing slash
      .WithMethods("POST", "DELETE")
      .WithHeaders("Content-Type", "Authorization")));
  // ...after var app = builder.Build(); and before UseAuthentication():
  app.UseCors("AccountDeletion");
  ```
- The `DELETE` call with an `Authorization` header makes the browser send an `OPTIONS` preflight first. IIS must pass `OPTIONS` through to the API. See troubleshooting below.

## Configuration (`site/config.json`)

The deploy workflow can override `apiBaseUrl` and `supportEmail` from GitHub variables. Everything else is edited in the file.

| Field | Meaning |
| --- | --- |
| `appName` | App name exactly as on Google Play. Shown in the heading, byline and browser title. |
| `developerName` | Developer name exactly as on Google Play. |
| `apiBaseUrl` | Where the API lives. Default `/DndServer` (same site, so no CORS). Can be a full URL, for example `https://www.tudor-enterprises.com/DndServer`. No trailing slash needed. |
| `loginPath` | Login endpoint, relative to `apiBaseUrl`. Default `api/auth/Login`. |
| `deleteAccountPath` | Delete endpoint, relative to `apiBaseUrl`. `{userId}` is replaced with the id returned by login. Default `api/auth/DeleteAccount/{userId}`. |
| `requestTimeoutSeconds` | How long to wait for the API before showing an error. Default 20. |
| `supportEmail` | Optional. If set, shows a "Can't sign in?" box with this address. Leave empty to hide it. |
| `howToDelete` | List of steps shown under **How to delete**. |
| `dataDeleted` | List shown under **Data that is deleted**. |
| `dataRetained` | List shown under **Data that is kept**. |
| `retentionPeriod` | Text after **How long it's kept:**. |
| `deletionTimeframe` | Text under **When deletion happens**. |

The disclosure text describes what `AuthSql.DeleteUser` actually does (see `docs/decisions.md`). **If the delete logic changes, update this text too.** All text is shown as plain text, so HTML in it won't render.

## IIS server installation

These steps make the page an IIS **application** under the main site. The deploy workflow then only copies files.

### 1. Create the folder

On the server, create the folder that will hold the site, for example:

```
C:\inetpub\wwwroot\account-deletion
```

Copy the **contents** of `site/` into it, so that `index.html` and `web.config` sit directly in that folder. (Or create the folder empty and let the workflow fill it.)

### 2. Add the IIS application

1. Open **IIS Manager** (`inetmgr`).
2. In **Connections**, expand the server → **Sites**, then right-click the main website (the one serving `www.tudor-enterprises.com`) → **Add Application…**
3. **Alias:** `account-deletion` (this becomes the URL path).
4. **Application pool:** select **Select…** if you already have a suitable pool; otherwise create one first:
   - **Application Pools** → **Add Application Pool…**
   - Name: `AccountDeletion`; **.NET CLR version: No Managed Code**; Managed pipeline mode: Integrated. Select **OK**.
   - Back in Add Application, select **Select…** and choose `AccountDeletion`.
5. **Physical path:** `C:\inetpub\wwwroot\account-deletion`.
6. Select **OK**. The application appears under the site with a globe-folder icon.

### 3. Check permissions

The app pool reads the files as `IIS AppPool\AccountDeletion` (a member of `IIS_IUSRS`), and anonymous visitors use `IUSR`. Both need read access:

1. Right-click the folder in Explorer → **Properties → Security → Edit…**
2. Make sure **IIS_IUSRS** has **Read & execute**, **List folder contents** and **Read**. Folders under `C:\inetpub\wwwroot` have this by default. Folders elsewhere (for example `C:\Program Files\...`) may not.
3. In IIS Manager, select the `account-deletion` application → **Authentication**. **Anonymous Authentication** must be **Enabled**, and every other method **Disabled**, so the disclosures load without a login prompt.

Or from an elevated PowerShell:

```powershell
icacls "C:\inetpub\wwwroot\account-deletion" /grant "IIS_IUSRS:(OI)(CI)RX"
```

### 4. Test anonymous access

In a private browser window, open `https://www.tudor-enterprises.com/account-deletion/`:
- The page shows the app name, developer name and all four disclosure sections, with no login prompt.
- In the browser's developer tools (Network tab), `config.json` returns `200`. The page response has the `Content-Security-Policy`, `X-Frame-Options: DENY` and `X-Content-Type-Options: nosniff` headers.
- Signing in with a wrong password shows "That username and password don't match an account."

From PowerShell:

```powershell
Invoke-WebRequest https://www.tudor-enterprises.com/account-deletion/config.json -UseBasicParsing | Select-Object StatusCode
```

### 5. Deploy updates with GitHub Actions (optional)

`.github/workflows/deploy-account-deletion.yml` packages `site/`, applies environment values, copies it to the server over WinRM (the same way `Publish-Dnd-server.yml` deploys the API), backs up the current files, unpacks the new ones and recycles the app pool. It runs only when started by hand (**Actions → Deploy Account Deletion Page → Run workflow**).

Set up first:

| Kind | Name | Notes |
| --- | --- | --- |
| Secret | `WEBDEPLOY_SERVER`, `WEBDEPLOY_USERNAME`, `WEBDEPLOY_PASSWORD` | Already used by the server deploy. |
| Variable (optional) | `ACCOUNT_DELETION_API_BASE_URL` | Overrides `apiBaseUrl`. |
| Variable (optional) | `ACCOUNT_DELETION_API_ORIGIN` | Replaces the API origin in the CSP `connect-src`. Only needed when the API is on another origin. |
| Variable (optional) | `ACCOUNT_DELETION_SUPPORT_EMAIL` | Sets `supportEmail`. |
| Variable (optional) | `ACCOUNT_DELETION_PUBLIC_URL` | If set, the workflow checks the page and its headers after deploying. |

The values marked `PLACEHOLDER` at the top of the workflow (app pool name, physical path, staging and backup folders) must match the server. The workflow refuses to deploy if the app pool or folder doesn't exist.

## Troubleshooting

**HTTP 500.19 "configuration data for the page is invalid"**
- *"Cannot add duplicate collection entry"*: the parent site adds the same header or MIME type. `web.config` already removes each one before adding it. If the error names another entry, add a matching `<remove>` before it.
- *"This configuration section cannot be used at this path"* (locked section, usually `handlers`): in IIS Manager select the **server** → **Feature Delegation** and set **Handler Mappings** to **Read/Write**. Or remove the `<handlers>` block from this app's `web.config`; it only stops a parent ASP.NET Core handler from taking over.
- *Unrecognised element `rewrite`*: the URL Rewrite module isn't installed. Keep the `<rewrite>` block in `web.config` commented out.

**The parent site's `web.config` interferes (500 errors, redirects, wrong page)**
Settings in the main site's `web.config` are inherited by every application under it. Common culprits are an ASP.NET Core `aspNetCore` handler, URL Rewrite rules that send everything to the parent's app, or authentication settings. This app's `web.config` clears handlers and default documents. If the parent has rewrite rules, uncomment the `<rewrite><rules><clear/></rules></rewrite>` block. The cleanest fix is in the **parent's** `web.config`: wrap its `<system.webServer>` in `<location path="." inheritInChildApplications="false">` so child applications don't inherit it.

**HTTP 404 for `config.json`**
IIS doesn't know the `.json` type, or the file wasn't copied. Check the file is in the folder. The `<staticContent>` block in `web.config` adds the type.

**The page loads but disclosures are empty, with "couldn't load its settings"**
`config.json` is missing, returned an error, or isn't valid JSON. Open `/account-deletion/config.json` directly to see.

**"We couldn't reach the server" on sign-in**
- Check the API works: open `https://www.tudor-enterprises.com/DndServer/swagger` (if enabled) or try logging in from the app.
- If `apiBaseUrl` points at another origin, the browser console shows the real reason. Either CORS isn't allowed (see CORS above), or the CSP blocked the call ("Refused to connect … violates Content-Security-Policy"). In that case add the origin to `connect-src`.

**CORS preflight (`OPTIONS`) fails with 404, 405 or 401** (only when the API is on another origin)
- Remove WebDAV from the **API** application, which often answers `OPTIONS`/`DELETE` itself: in its `web.config`, add `<modules><remove name="WebDAVModule" /></modules>` and `<handlers><remove name="WebDAV" /></handlers>`.
- Anonymous Authentication must be enabled for the API so the unauthenticated preflight isn't rejected before reaching ASP.NET Core.
- `app.UseCors(...)` must come before `UseAuthentication()` in `Program.cs`.

**Old text still shows after an update**
`web.config` tells browsers to revalidate every file on each visit. If a CDN or proxy sits in front of the site, purge it.

## Testing locally

```bash
AccountDeletion/tests/run.sh
```

This serves `site/` under `/account-deletion/` with the headers from `web.config`, behind a mock of the two API calls, and drives it in Chromium. It checks the disclosures, wrong-password handling, the `DELETE` gate, cancel, server and network errors, successful deletion, that nothing lands in browser storage or cookies, the phone layout, and that the CSP blocks nothing. Needs Python 3, Node and Playwright.
