using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.IdentityModel.Tokens;
using DndServer.Dal;
using DndServer.Live;
using DndServer.User.Services;
using System.Text;

var builder = WebApplication.CreateBuilder(args);

// Secrets come from configuration, never from source: appsettings.json written at deploy time from the
// JWT_SIGNING_KEY and SQL_PASS GitHub secrets, user-secrets in development, or environment variables
// (AppSettings__Token, Sql__Password). Refuse to start without them rather than run insecurely.
var jwtKey = builder.Configuration["AppSettings:Token"];
if (string.IsNullOrWhiteSpace(jwtKey) || Encoding.UTF8.GetByteCount(jwtKey) < 64)
{
    throw new InvalidOperationException(
        "AppSettings:Token (the JWT signing key) is missing or shorter than 64 bytes, which HS512 needs. " +
        "Set it in appsettings (written from the JWT_SIGNING_KEY secret on deploy), with " +
        "'dotnet user-secrets set AppSettings:Token ...' in development, or the AppSettings__Token environment variable.");
}
DbSettings.Configure(builder.Configuration);

// Under IIS the console goes nowhere, so also log to a daily file (#197): unhandled exceptions with their stack
// traces, SQL connection failures, and one line per request. Logging:File:PathFormat sets where ({Date} becomes the
// day) and Logging:File:LogLevel what; this logger doesn't use Logging:LogLevel. The default (appsettings.json) is
// outside the site folder so deploys don't delete it. A blank path turns it off.
var logFile = builder.Configuration.GetSection("Logging:File");
var logPath = logFile["PathFormat"];
if (!string.IsNullOrWhiteSpace(logPath))
{
    builder.Logging.AddFile(logFile);
}

// Add services to the container.

builder.Services.AddControllers();
// Learn more about configuring Swagger/OpenAPI at https://aka.ms/aspnetcore/swashbuckle
builder.Services.AddEndpointsApiExplorer();
builder.Services.AddSwaggerGen();
builder.Services.AddAuthRateLimit(builder.Configuration);
// Real-time "something changed" notifications for apps (#138): see Live/LiveHub.cs and docs/signalr-server-setup.md.
builder.Services.AddSignalR();
builder.Services.AddSingleton<LiveNotifier>();
// HSTS (#254): browsers that have reached the API over HTTPS keep using HTTPS for a year. Not includeSubDomains or
// preload, so a subdomain without HTTPS isn't affected. ASP.NET Core never sends it for localhost or over plain HTTP.
builder.Services.AddHsts(options => options.MaxAge = TimeSpan.FromDays(365));
builder.Services.AddAuthentication(JwtBearerDefaults.AuthenticationScheme).AddJwtBearer(options =>
{
    options.TokenValidationParameters = new TokenValidationParameters
    {
        ValidateIssuerSigningKey = true,
        IssuerSigningKey = new SymmetricSecurityKey(Encoding.UTF8.GetBytes(jwtKey)),
        ValidateIssuer = false,
        ValidateAudience = false,
    };
});

var app = builder.Build();
DbSettings.Log = app.Services.GetRequiredService<ILoggerFactory>().CreateLogger("DndServer.Dal");
app.Logger.LogInformation("API starting. SQL server: {DataSource}. Log file: {LogPath}", DbSettings.DataSource,
    string.IsNullOrWhiteSpace(logPath) ? "(off)" : logPath);

// Configure the HTTP request pipeline.
if (app.Environment.IsDevelopment())
{
    app.UseSwagger();
    app.UseSwaggerUI();
}
else
{
    app.UseHsts();
}

app.UseHttpsRedirection();

app.UseAuthentication();

app.UseAuthorization();

app.UseRateLimiter();

app.MapControllers();
app.MapHub<LiveHub>(LiveHub.Path);

app.Run();
