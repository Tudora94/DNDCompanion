# Real-time updates: server setup

The API has a SignalR hub at `/hubs/live` (#138). Apps connect to it while open and are told "campaign N changed" the moment a live-session change commits, then fetch `GetLiveSession` as before. This page is what each server needs for it. It's all one-off, and nothing here involves secrets or SQL scripts.

Both servers are standalone Windows VPSs on OVHcloud with nothing in front of IIS: UAT on Windows Server 2022, production on Windows Server 2025 (Alex, Dec 2026). Both have IIS 10, which supports WebSockets.

## Why it matters

SignalR prefers **WebSockets**: one connection per phone, kept open, with messages both ways at once. If IIS doesn't have WebSockets, SignalR quietly falls back to Server-Sent Events or long polling. Those still work, but each phone then holds extra HTTP requests open and messages arrive a little later. So the app works without these steps, just less well.

## 1. Install the WebSocket Protocol feature (each server, once)

In an elevated PowerShell on the server:

```powershell
Install-WindowsFeature Web-WebSockets
Get-WindowsFeature Web-WebSockets   # "Install State" should say Installed
iisreset
```

Or in Server Manager: **Manage → Add Roles and Features → Server Roles → Web Server (IIS) → Web Server → Application Development → WebSocket Protocol**.

No reboot is needed. `iisreset` restarts the sites for a few seconds; on production, do it when no one is playing. Recycling the API's app pool and the portal's is enough if you'd rather not restart all of IIS.

## 2. Check WebSockets is on for the site

It's on by default once the feature is installed. To check: **IIS Manager → the site → Configuration Editor → section `system.webServer/webSocket`**: `enabled` should be `True`. Leave `pingInterval` at its default; SignalR sends its own keep-alive every 15 seconds.

The `web.config` that `dotnet publish` writes (in-process hosting, AspNetCoreModuleV2) passes WebSockets through as it is. Nothing to change there.

## 3. App pool settings

The API's app pool (`DndServer`, "No Managed Code") needs no change, but keep these as they are:

- **Maximum Worker Processes = 1** (no web garden). The hub keeps track of who is in which campaign in memory, in one process. With two worker processes, a notification sent from one wouldn't reach phones connected to the other. Scaling to more than one process or server would need a SignalR backplane (Redis or Azure SignalR), which we don't need.
- **Recycling** (the default every 29 hours, or after a deploy) drops every connection. Apps reconnect by themselves within seconds and fetch once when they do, so that's fine.
- **Idle time-out** (default 20 minutes) doesn't matter: an open connection counts as activity, and the app's slow safety-net poll keeps going anyway.

## 4. Firewall and network

Nothing new. WebSockets runs over the same HTTPS port (443) and certificate as the API (`wss://` is to `https://` what `ws://` is to `http://`). The Windows firewall rules and, if it's enabled, the OVHcloud network firewall already allow 443.

If a proxy, CDN or load balancer (Cloudflare, an OVHcloud load balancer, ...) is ever put in front of IIS, it must allow WebSockets and long-lived connections (at least 2 minutes idle), and with more than one server it needs sticky sessions plus a backplane.

## 5. Check it works

After deploying an API with the hub (an `api_uat_v*` tag on UAT first, then `api_v*`):

1. Open the app on a phone and go into a campaign's live session (or, before the app supports it, run the **Session → LiveHubNegotiate** request in Postman: a signed-in call should get 200 listing `WebSockets` under `availableTransports`; without a token it gets 401).
2. Look in the API's log file, `C:\inetpub\logs\DndServer\api-YYYYMMDD.log` (see `docs/server-logs.md`), for a line like:

   ```
   Live connection 3f2a... opened by alice over WebSockets
   ```

   `over WebSockets` means it's all working. `over ServerSentEvents` or `over LongPolling` means the phone couldn't open a WebSocket: check steps 1 and 2. A join a user isn't allowed shows as `Live connection ... refused for campaign N`.

## Troubleshooting

- **Still `LongPolling` after installing the feature:** make sure you ran `iisreset` (or recycled the app pool), and that `system.webServer/webSocket` is enabled for the site. If it still won't, repair the **ASP.NET Core Hosting Bundle** (Apps & features → Microsoft .NET ... Windows Server Hosting → Modify → Repair), then `iisreset`.
- **Connections drop every few minutes:** something between the phone and IIS is closing idle connections; see step 4.
- **Tokens:** apps send their sign-in token in the `Authorization` header, never in the URL, so it never appears in IIS's request logs or the API's log file. Keep it that way if you add a browser client: browsers can't set headers on WebSockets, so a portal client would need the `access_token` query string and the logs scrubbed first.
