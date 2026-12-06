using System.Data.SqlClient;

namespace DndServer.Dal
{
    /// <summary>
    /// The SQL Server connection string, built once at startup from configuration (the "Sql" section).
    /// The DAL classes create their own connections without dependency injection, so this is static.
    /// Nothing secret is committed: the password comes from appsettings written at deploy time
    /// (the SQL_PASS secret), user-secrets in development, or the Sql__Password environment variable.
    /// </summary>
    public static class DbSettings
    {
        private static string? connectionString;

        /// <summary>
        /// Logger for the DAL, which has no dependency injection. Set at startup; until then it logs nowhere.
        /// </summary>
        public static ILogger Log { get; set; } = Microsoft.Extensions.Logging.Abstractions.NullLogger.Instance;

        /// <summary>The server the API connects to, for log messages (never the password).</summary>
        public static string DataSource { get; private set; } = "";

        public static string ConnectionString =>
            connectionString ?? throw new InvalidOperationException("DbSettings.Configure hasn't been called.");

        public static void Configure(IConfiguration configuration)
        {
            var sql = configuration.GetSection("Sql");
            var password = sql["Password"];
            if (string.IsNullOrWhiteSpace(password))
            {
                throw new InvalidOperationException(
                    "Sql:Password is not set. Set it in appsettings (written from the SQL_PASS secret on deploy), " +
                    "with 'dotnet user-secrets set Sql:Password ...' in development, or the Sql__Password environment variable.");
            }

            var dataSource = sql["DataSource"];
            var builder = new SqlConnectionStringBuilder
            {
                DataSource = string.IsNullOrWhiteSpace(dataSource) ? Environment.MachineName : dataSource,
                InitialCatalog = string.IsNullOrWhiteSpace(sql["Database"]) ? "Master" : sql["Database"],
                UserID = string.IsNullOrWhiteSpace(sql["UserId"]) ? "DnDLogin" : sql["UserId"],
                Password = password,
                PersistSecurityInfo = true,
                // The hosted server's SQL Express uses its own self-signed certificate, so production encrypts the
                // connection and trusts that certificate (#192). Both default to off.
                Encrypt = IsOn(sql["Encrypt"]),
                TrustServerCertificate = IsOn(sql["TrustServerCertificate"]),
            };
            connectionString = builder.ConnectionString;
            DataSource = builder.DataSource;
        }

        private static bool IsOn(string? value) => bool.TryParse(value, out var on) && on;
    }
}
