using DndServer.Dal;
using DndServer.User.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http.Connections.Features;
using Microsoft.AspNetCore.SignalR;

namespace DndServer.Live
{
    /// <summary>
    /// Real-time "something changed" notifications (#138), at /hubs/live. An app connects with its usual JWT in the
    /// Authorization header, then calls JoinCampaign for the campaign it's showing. When a write to that campaign
    /// commits, <see cref="LiveNotifier"/> sends "changed" with { campaignId, what } to everyone in the campaign's
    /// group, and the app fetches the data again with the endpoint it already uses.
    ///
    /// Notifications carry no game data on purpose: endpoints such as GetLiveSession build a different answer for the
    /// GM and for players (no monster HP or AC, no GM log, no unrevealed item sections), and that filtering stays there.
    /// The token is never read from the query string, so it doesn't end up in IIS or API request logs.
    /// </summary>
    [Authorize]
    public class LiveHub : Hub
    {
        public const string Path = "/hubs/live";
        public static string Group(int campaignId) => $"campaign-{campaignId}";

        readonly ILogger<LiveHub> log;
        AccessSql accessSql = new AccessSql();

        public LiveHub(ILogger<LiveHub> log) => this.log = log;

        public override Task OnConnectedAsync()
        {
            // Without the IIS WebSocket Protocol feature, connections fall back to Server-Sent Events or long polling:
            // they still work, just less efficiently. This line shows which one each app ended up with.
            var transport = Context.Features.Get<IHttpTransportFeature>()?.TransportType.ToString() ?? "unknown";
            log.LogInformation("Live connection {ConnectionId} opened by {User} over {Transport}", Context.ConnectionId, Context.User?.Identity?.Name, transport);
            return base.OnConnectedAsync();
        }

        public override Task OnDisconnectedAsync(Exception? exception)
        {
            log.LogInformation("Live connection {ConnectionId} closed{Reason}", Context.ConnectionId, exception == null ? "" : ": " + exception.Message);
            return base.OnDisconnectedAsync(exception);
        }

        /// <summary>
        /// Start getting notifications for a campaign. Only its GM and members may: returns false for anyone else (or if
        /// the check can't be made), and the connection isn't added.
        /// </summary>
        public async Task<bool> JoinCampaign(int campaignId)
        {
            var userId = Context.User == null ? 0 : CurrentUser.GetUserId(Context.User, accessSql);
            if (userId == 0 || !accessSql.IsCampaignMember(userId, campaignId))
            {
                log.LogInformation("Live connection {ConnectionId} ({User}) refused for campaign {CampaignId}", Context.ConnectionId, Context.User?.Identity?.Name, campaignId);
                return false;
            }
            await Groups.AddToGroupAsync(Context.ConnectionId, Group(campaignId));
            return true;
        }

        /// <summary>Stop getting notifications for a campaign, for example when leaving its screens.</summary>
        public Task LeaveCampaign(int campaignId) => Groups.RemoveFromGroupAsync(Context.ConnectionId, Group(campaignId));
    }
}
