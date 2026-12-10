using System.Threading.RateLimiting;
using Microsoft.AspNetCore.RateLimiting;

namespace DndServer.User.Services
{
    /// <summary>
    /// Limits sign-in and registration attempts per client IP address (#253), so passwords can't be guessed as fast as
    /// the server answers. Configured by Auth:RateLimit:PermitLimit (attempts, default 10) per
    /// Auth:RateLimit:WindowSeconds (default 60). Over the limit the API answers 429 with a message the app can show.
    /// </summary>
    public static class AuthRateLimit
    {
        public const string Policy = "auth";

        public static IServiceCollection AddAuthRateLimit(this IServiceCollection services, IConfiguration configuration)
        {
            var section = configuration.GetSection("Auth:RateLimit");
            var permitLimit = section.GetValue("PermitLimit", 10);
            var window = TimeSpan.FromSeconds(section.GetValue("WindowSeconds", 60));

            return services.AddRateLimiter(options =>
            {
                options.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
                options.AddPolicy(Policy, context =>
                    RateLimitPartition.GetFixedWindowLimiter(
                        context.Connection.RemoteIpAddress?.ToString() ?? "unknown",
                        _ => new FixedWindowRateLimiterOptions
                        {
                            PermitLimit = permitLimit,
                            Window = window,
                            QueueLimit = 0,
                        }));
                options.OnRejected = async (context, cancellationToken) =>
                {
                    if (context.Lease.TryGetMetadata(MetadataName.RetryAfter, out var retryAfter))
                    {
                        context.HttpContext.Response.Headers.RetryAfter = ((int)Math.Ceiling(retryAfter.TotalSeconds)).ToString();
                    }
                    await context.HttpContext.Response.WriteAsJsonAsync(new
                    {
                        success = false,
                        message = "Too many sign-in attempts. Please wait a minute and try again.",
                    }, cancellationToken);
                };
            });
        }
    }
}
