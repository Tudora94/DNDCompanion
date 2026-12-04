using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.IdentityModel.Tokens;
using DndServer.Dal;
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

// Add services to the container.

builder.Services.AddControllers();
// Learn more about configuring Swagger/OpenAPI at https://aka.ms/aspnetcore/swashbuckle
builder.Services.AddEndpointsApiExplorer();
builder.Services.AddSwaggerGen();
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

// Configure the HTTP request pipeline.
if (app.Environment.IsDevelopment())
{
    app.UseSwagger();
    app.UseSwaggerUI();
}

app.UseHttpsRedirection();

app.UseAuthentication();

app.UseAuthorization();

app.MapControllers();

app.Run();
