# Web portal

A small static web portal (HTML, CSS and plain JavaScript; no server code) for **TTRPG Digital Companion** users and DMs. People sign in with the same username and password as the app. It currently has:

| Page | URL | Sign-in needed? |
| --- | --- | --- |
| **Sign in** | `/portal/` | No |
| **Home** (landing page after sign-in) | `/portal/home/` | Yes |
| **Delete your account** (the Google Play link) | `/portal/account-deletion/` | No to read; yes to delete |
| **Privacy policy** (the Google Play privacy policy URL) | `/portal/privacy/` | No |

It runs as its own IIS application under the main site:

```
https://www.tudor-enterprises.com/portal/
```

It uses **only existing API endpoints**, the same ones the app uses. No server changes are needed.

| Call | Used for |
| --- | --- |
| `POST api/auth/Login` | Signing in. Returns the token and user id. |
| `GET api/auth/validateToken/{userId}` | The home page checks the stored token is still accepted (for example, the account still exists). |
| `DELETE api/auth/DeleteAccount/{userId}` | Deleting the account (#121). |

Tracked in #128 (account deletion web link), #144 (sign-in and landing page) and #158 (privacy policy).

## Contents

| Path | What it is |
| --- | --- |
| `site/index.html` | Sign-in page (the portal's root). |
| `site/home/index.html` | Landing page after sign-in. |
| `site/account-deletion/index.html` | Account deletion page: Google Play disclosures and the delete flow. |
| `site/assets/portal.js` | Shared code: config, API calls, sign-in, the stored session, redirects. Every page loads it first. |
| `site/privacy/index.html` | Privacy policy. Plain HTML, complete without JavaScript; the text is in the page itself, not in `config.json`. |
| `site/assets/login.js`, `home.js`, `delete.js`, `privacy.js` | Each page's own script (`privacy.js` only adds `supportEmail` as a contact address). |
| `site/assets/styles.css` | Styles (responsive, WCAG AA contrast). |
| `site/config.json` | **Everything you might want to change:** names, API address and paths, all disclosure text. |
| `site/web.config` | IIS settings: static files only, security headers, `.json` MIME type. |
| `tests/` | Browser test against a mock API (`tests/run.sh`). |
| `../.github/workflows/deploy-portal.yml` | Deploy workflow, run by pushing a `portal_v*` tag. |

## How sign-in works

1. **Sign in** (`/portal/`): the page calls `POST {apiBaseUrl}/api/auth/Login` with `{ "userName": "...", "password": "..." }`. The API answers `200` with `{ "success": true, "token": "...", "user": <userId> }`, or `200` with `success: false` for a wrong username or password.
2. The portal stores the session (below) and goes to `home/`, or to the page the user was trying to reach (`?next=`).
3. **Home** (`/portal/home/`) greets the user, shows **Signed in as …** with **Sign out**, and links to account deletion. A "DM tools" card holds the place for future features. On load it checks the token with `validateToken`. If the server rejects it, the user is signed out and sent to sign in with "Your session has ended".
4. **Sign out** clears the session and returns to the sign-in page.

### Where the session is kept

After sign-in, the portal keeps `{ token, userId, username, expiresAt }` in the browser's **`sessionStorage`** under the key `portal.session`. Every portal page reads it through `assets/portal.js`.

Why `sessionStorage`, the usual choice for a token in a browser-only site:
- It's per browser tab and is **cleared when the tab is closed**, so a shared computer doesn't stay signed in.
- Only pages on this site can read it, and the browser never sends it anywhere by itself (unlike a cookie). That rules out cross-site request forgery.
- The Content-Security-Policy in `web.config` only runs scripts from this site, which guards it against injected scripts.
- It is **never** written to `localStorage` (which persists indefinitely) or to cookies.

The username comes from the token itself (its `unique_name` claim), and the expiry from its `exp` claim. The server's tokens last one day. An expired session is discarded the moment any page reads it.

**Trade-offs:** each new tab needs its own sign-in, and a page could read the token if a malicious script ever ran on it. The stronger option is an **HttpOnly cookie** session, which scripts can't read at all. That needs the API to issue and check the cookie, so it's left for later.

### Adding a page that needs sign-in

1. Make a folder under `site/` (for example `site/campaigns/`) with an `index.html`. Load `../assets/styles.css`, then `../assets/portal.js`, then your page's script, all with `defer`. Use relative paths only.
2. In your script, start with:
   ```js
   var session = Portal.requireSession(); // sends the user to sign in (and back here afterwards) if needed
   if (!session) return;
   Portal.loadConfig().then(function () {
     return Portal.request('GET', 'api/CampaignNew/GetCampaigns/' + session.userId, { token: session.token });
   }).then(function (res) { /* ... */ });
   ```
3. If a call returns `401`, or `400` "Invalid User", call `Portal.clearSession()` and then `Portal.goToSignIn('expired')`.
4. Link to it from `home/index.html`.

`Portal.request` adds the `Authorization: Bearer` header, a timeout and JSON handling. Every existing API endpoint already checks the token and the user's access, so a new page doesn't need new server code unless it needs data no endpoint returns. Remember `CLAUDE.md`'s rule: **DM-only information never leaves the server for players.**

## The account deletion page

1. The page shows the Google Play disclosures from `config.json`: app and developer name, how to delete, what's deleted, what's kept and for how long, and when deletion happens. No sign-in is needed to read them.
2. If the user is already signed in to the portal, it goes straight to confirmation. Otherwise they sign in on the page; this also signs them in to the portal.
3. It shows **Signed in as …** (with **Not you? Sign out**) and a permanent-deletion warning. **Permanently Delete My Account** only turns on once the user types `DELETE`. **Cancel** goes back to the portal home.
4. It calls `DELETE {apiBaseUrl}/api/auth/DeleteAccount/{userId}`. On `200` (or `204`) it clears the session, hides the form and confirms the deletion.

The page sends no cookies to the API (`credentials: 'omit'`).

## The privacy policy page

`/portal/privacy/` is the app's privacy policy. It's a plain page that anyone can read without signing in, from anywhere, as Google Play requires. It describes:
- what the app and server collect: username, first name, email, a password hash, the user's game content and server request logs
- who can see what within a campaign
- that nothing goes to third parties (no ads, analytics or tracking SDKs)
- what's stored on the device, how long data is kept, deletion, rights, children and contact

**Keep it true.** When a change collects new data, sends data somewhere new or adds a third-party SDK, update the page and its "Last updated" date in the same PR. Also update the Play Console Data safety form and, if deletion changes, `dataDeleted`/`dataRetained` in `config.json`.

The contact line points to the developer email on the Play listing, and also shows `supportEmail` when that's set.

## Google Play Console setup

**Privacy policy:** after deploying, open `https://www.tudor-enterprises.com/portal/privacy/` in a private window to check that it loads over HTTPS without signing in. Then paste that URL into **Policy and programs → App content → Privacy policy**, and into the store listing if it asks. In the **Data safety** form:
- data collected: name, email address, user IDs (username) and other user-generated content
- shared: none
- encrypted in transit: yes
- users can ask for deletion: yes

These answers must match the policy.

**Account deletion:**


1. Deploy the portal (below) and open `https://www.tudor-enterprises.com/portal/account-deletion/` in a private browser window. Check that it loads without signing in to anything.
2. In Play Console go to **Policy and programs → App content → Data safety** and start or edit the form. In the data deletion questions, Google asks for a **Delete account URL**: paste `https://www.tudor-enterprises.com/portal/account-deletion/`.
3. Make sure your Data safety answers match the "Data that is deleted" and "Data that is kept" sections of the page.

**Before you submit, check these:**
- **Backups.** If the production database is backed up, deleted accounts stay in old backups until those expire. If so, say it on the page: add a line to `dataRetained` and change `retentionPeriod`, for example "Database backups are kept for up to 30 days, then deleted."
- **"Can't sign in?" contact.** There's no password reset, so someone who has forgotten their password can't use the page. Setting `supportEmail` shows a box telling them to email you. That box promises you'll delete the account and reply, so only set it if someone will act on those emails.
- **Test on production** with a throwaway account. Ideally use one that runs a campaign with a session, and also has a character in another user's campaign.
- **If you change the portal's address later, update the URL in Play Console too.** The page's address is the Play link.

### CORS

**No CORS change is needed in the default setup.** The portal and the API are on the same site (`www.tudor-enterprises.com/portal` and `www.tudor-enterprises.com/DndServer`), so the browser treats the API calls as same-origin.

You only need CORS if the portal is hosted on a **different** domain or subdomain from the API. In that case:
- Point `apiBaseUrl` at the full API URL, and add the API's origin to the Content-Security-Policy `connect-src` in `web.config`. The deploy workflow does this from the `PORTAL_API_ORIGIN` variable.
- Allow the portal's origin in `DndServer/Program.cs`:
  ```csharp
  builder.Services.AddCors(o => o.AddPolicy("Portal", p => p
      .WithOrigins("https://portal.example.com")  // the portal's origin, no trailing slash
      .WithMethods("GET", "POST", "DELETE")
      .WithHeaders("Content-Type", "Authorization")));
  // ...after var app = builder.Build(); and before UseAuthentication():
  app.UseCors("Portal");
  ```
- Calls with an `Authorization` header make the browser send an `OPTIONS` preflight first. IIS must pass `OPTIONS` through to the API. See troubleshooting below.

## Configuration (`site/config.json`)

The deploy workflow can override `apiBaseUrl` and `supportEmail` from GitHub variables. Everything else is edited in the file.

| Field | Meaning |
| --- | --- |
| `appName` | App name exactly as on Google Play. Shown in headings and browser titles. |
| `developerName` | Developer name exactly as on Google Play. |
| `apiBaseUrl` | Where the API lives. Default `/DndServer` (same site, so no CORS). Can be a full URL, for example `https://www.tudor-enterprises.com/DndServer`. No trailing slash needed. |
| `loginPath` | Login endpoint, relative to `apiBaseUrl`. Default `api/auth/Login`. |
| `deleteAccountPath` | Delete endpoint, relative to `apiBaseUrl`. `{userId}` is replaced with the signed-in user's id. Default `api/auth/DeleteAccount/{userId}`. |
| `validateTokenPath` | Token check used by the home page. Default `api/auth/validateToken/{userId}`. |
| `requestTimeoutSeconds` | How long to wait for the API before showing an error. Default 20. |
| `supportEmail` | Optional. If set, the deletion page shows a "Can't sign in?" box with this address. Leave empty to hide it. |
| `howToDelete` | List of steps shown under **How to delete**. |
| `dataDeleted` | List shown under **Data that is deleted**. |
| `dataRetained` | List shown under **Data that is kept**. |
| `retentionPeriod` | Text after **How long it's kept:**. |
| `deletionTimeframe` | Text under **When deletion happens**. |

The disclosure text describes what `AuthSql.DeleteUser` actually does (see `docs/decisions.md`). **If the delete logic changes, update this text too.** All text is shown as plain text, so HTML in it won't render.

## IIS server installation

These steps make the portal an IIS **application** under the main site. The deploy workflow then only copies files.

### 1. Create the folder

On the server, create the folder that will hold the portal, for example:

```
C:\inetpub\wwwroot\portal
```

Copy the **contents** of `site/` into it, so that `index.html`, `web.config`, `config.json` and the `assets`, `home` and `account-deletion` folders sit directly in that folder. (Or create the folder empty and let the workflow fill it.)

### 2. Add the IIS application

1. Open **IIS Manager** (`inetmgr`).
2. In **Connections**, expand the server → **Sites**, then right-click the main website (the one serving `www.tudor-enterprises.com`) → **Add Application…**
3. **Alias:** `portal` (this becomes the URL path).
4. **Application pool:** select **Select…** if you already have a suitable pool; otherwise create one first:
   - **Application Pools** → **Add Application Pool…**
   - Name: `Portal`; **.NET CLR version: No Managed Code**; Managed pipeline mode: Integrated. Select **OK**.
   - Back in Add Application, select **Select…** and choose `Portal`.
5. **Physical path:** `C:\inetpub\wwwroot\portal`.
6. Select **OK**. The application appears under the site with a globe-folder icon.

`home/` and `account-deletion/` are ordinary folders inside the application. Don't make them applications of their own.

### 3. Check permissions

The app pool reads the files as `IIS AppPool\Portal` (a member of `IIS_IUSRS`), and anonymous visitors use `IUSR`. Both need read access:

1. Right-click the folder in Explorer → **Properties → Security → Edit…**
2. Make sure **IIS_IUSRS** has **Read & execute**, **List folder contents** and **Read**. Folders under `C:\inetpub\wwwroot` have this by default. Folders elsewhere (for example `C:\Program Files\...`) may not.
3. In IIS Manager, select the `portal` application → **Authentication**. **Anonymous Authentication** must be **Enabled**, and every other method **Disabled**. The portal does its own sign-in through the API, and the deletion page must load without a login prompt.

Or from an elevated PowerShell:

```powershell
icacls "C:\inetpub\wwwroot\portal" /grant "IIS_IUSRS:(OI)(CI)RX"
```

### 4. Test it

In a private browser window:
1. Open `https://www.tudor-enterprises.com/portal/`. The sign-in page loads.
2. Sign in with a real account. You land on **Home** with "Welcome, <your username>".
3. Refresh: you stay signed in. Select **Sign out**: you're back at sign-in with "You've been signed out".
4. Open `https://www.tudor-enterprises.com/portal/home/` while signed out. You're sent to sign in, and back to Home afterwards.
5. Open `https://www.tudor-enterprises.com/portal/account-deletion/`. The app name, developer name and all four disclosure sections show, with no login prompt.
6. In the browser's developer tools (Network tab), `config.json` returns `200`. The pages have the `Content-Security-Policy`, `X-Frame-Options: DENY` and `X-Content-Type-Options: nosniff` headers.

From PowerShell:

```powershell
Invoke-WebRequest https://www.tudor-enterprises.com/portal/config.json -UseBasicParsing | Select-Object StatusCode
```

### 5. Deploy updates with GitHub Actions (optional)

`.github/workflows/deploy-portal.yml` packages `site/`, applies environment values, and the server's own self-hosted runner (the same way `Publish-Dnd-server.yml` deploys the API; see `docs/self-hosted-runners.md`) backs up the current files, unpacks the new ones and recycles the app pool. It runs only from a `portal_v*` tag on `Main` (#164):

```bash
git tag portal_v1.0.0 origin/Main && git push origin portal_v1.0.0
```

To run it again by hand, go to **Actions → Deploy Portal → Run workflow** and pick the tag under **Use workflow from**. A run from a branch, or from a tag whose commit isn't on `Main`, stops before deploying. PRs that change `Portal/` run `tests/run.sh` automatically (`.github/workflows/pr-checks.yml`).

Set up first:

| Kind | Name | Notes |
| --- | --- | --- |
| Runner | A self-hosted runner on the server, labelled `dnd-production` (or `dnd-uat`) | Already used by the server deploy. See `docs/self-hosted-runners.md`. |
| Variable (optional) | `PORTAL_API_BASE_URL` | Overrides `apiBaseUrl`. |
| Variable (optional) | `PORTAL_API_ORIGIN` | Replaces the API origin in the CSP `connect-src`. Only needed when the API is on another origin. |
| Variable (optional) | `PORTAL_SUPPORT_EMAIL` | Sets `supportEmail`. |
| Variable (optional) | `PORTAL_PUBLIC_URL` | For example `https://www.tudor-enterprises.com/portal/`. If set, the workflow checks the sign-in page, `config.json` and `account-deletion/` after deploying. |

The values marked `PLACEHOLDER` at the top of the workflow (app pool name, physical path, backup folder) must match the server. The workflow refuses to deploy if the app pool or folder doesn't exist.

## Troubleshooting

**HTTP 500.19 "configuration data for the page is invalid"**
- *"Cannot add duplicate collection entry"*: the parent site adds the same header or MIME type. `web.config` already removes each one before adding it. If the error names another entry, add a matching `<remove>` before it.
- *"This configuration section cannot be used at this path"* (locked section, usually `handlers`): in IIS Manager select the **server** → **Feature Delegation** and set **Handler Mappings** to **Read/Write**. Or remove the `<handlers>` block from this app's `web.config`; it only stops a parent ASP.NET Core handler from taking over.
- *Unrecognised element `rewrite`*: the URL Rewrite module isn't installed. Keep the `<rewrite>` block in `web.config` commented out.

**The parent site's `web.config` interferes (500 errors, redirects, wrong page)**
Settings in the main site's `web.config` are inherited by every application under it. Common culprits are an ASP.NET Core `aspNetCore` handler, URL Rewrite rules that send everything to the parent's app, or authentication settings. This app's `web.config` clears handlers and default documents. If the parent has rewrite rules, uncomment the `<rewrite><rules><clear/></rules></rewrite>` block. The cleanest fix is in the **parent's** `web.config`: wrap its `<system.webServer>` in `<location path="." inheritInChildApplications="false">` so child applications don't inherit it.

**`/portal/home` or `/portal/account-deletion` gives 404 or a blank page**
Links use a trailing slash (`home/`). Without one, IIS should redirect to it. If it doesn't, check that `index.html` is in each folder and that `web.config`'s `<defaultDocument>` wasn't removed.

**HTTP 404 for `config.json`**
IIS doesn't know the `.json` type, or the file wasn't copied. Check the file is in the folder. The `<staticContent>` block in `web.config` adds the type.

**Pages load but stay empty, with "couldn't load its settings"**
`config.json` is missing, returned an error, or isn't valid JSON. Open `/portal/config.json` directly to see.

**"We couldn't reach the server" on sign-in**
- Check the API works: try logging in from the app.
- If `apiBaseUrl` points at another origin, the browser console shows the real reason. Either CORS isn't allowed (see CORS above), or the CSP blocked the call ("Refused to connect … violates Content-Security-Policy"). In that case add the origin to `connect-src`.

**Signed out straight after signing in, with "Your session has ended"**
The home page's `validateToken` call was rejected. Check the server's JWT key hasn't changed between instances, and the server clock is right (tokens carry an expiry).

**CORS preflight (`OPTIONS`) fails with 404, 405 or 401** (only when the API is on another origin)
- Remove WebDAV from the **API** application, which often answers `OPTIONS`/`DELETE` itself: in its `web.config`, add `<modules><remove name="WebDAVModule" /></modules>` and `<handlers><remove name="WebDAV" /></handlers>`.
- Anonymous Authentication must be enabled for the API so the unauthenticated preflight isn't rejected before reaching ASP.NET Core.
- `app.UseCors(...)` must come before `UseAuthentication()` in `Program.cs`.

**Old text still shows after an update**
`web.config` tells browsers to revalidate every file on each visit. If a CDN or proxy sits in front of the site, purge it.

## Testing locally

```bash
Portal/tests/run.sh
```

This serves `site/` under `/portal/` with the headers from `web.config`, behind a mock of the API calls, and drives it in Chromium. It covers:
- **Sign-in:** errors, redirects to `home/` and back to `?next=`, off-site `?next=` ignored, sign out.
- **The stored session:** in `sessionStorage` only, survives a reload, discarded when expired or rejected by the server.
- **Account deletion:** reuses the session, the `DELETE` gate, cancel, server and network errors, successful deletion clearing the session, and the deleted account can't sign in.
- **Layout and security:** the phone layout, and that the CSP blocks nothing.

Needs Python 3, Node and Playwright.
