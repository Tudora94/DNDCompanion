using Microsoft.AspNetCore.SignalR;

namespace DndServer.Live
{
    /// <summary>What changed, so an app can tell which of its screens need to fetch again.</summary>
    public static class LiveChange
    {
        /// <summary>The live session: party HP and conditions, combat, rolls, loot, rests, start and end.</summary>
        public const string Live = "live";
    }

    /// <summary>
    /// Tells a campaign's connected apps that something changed (#138). Call it after the write has committed. It
    /// never throws and never waits: a notification that can't be sent only means the apps see the change at their
    /// next (slow) poll.
    /// </summary>
    public class LiveNotifier
    {
        /// <summary>The client method apps listen for.</summary>
        public const string Method = "changed";

        readonly IHubContext<LiveHub> hub;
        readonly ILogger<LiveNotifier> log;

        public LiveNotifier(IHubContext<LiveHub> hub, ILogger<LiveNotifier> log)
        {
            this.hub = hub;
            this.log = log;
        }

        public void Changed(int campaignId, string what)
        {
            if (campaignId <= 0) return;
            try
            {
                _ = hub.Clients.Group(LiveHub.Group(campaignId)).SendAsync(Method, new { campaignId, what })
                    .ContinueWith(t => log.LogWarning(t.Exception, "Couldn't notify campaign {CampaignId}", campaignId), TaskContinuationOptions.OnlyOnFaulted);
            }
            catch (Exception ex)
            {
                log.LogWarning(ex, "Couldn't notify campaign {CampaignId}", campaignId);
            }
        }
    }
}
