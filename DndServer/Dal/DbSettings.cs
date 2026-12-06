using System.Data.SqlClient;
using System.Runtime.CompilerServices;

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

        /// <summary>
        /// Records an exception a DAL method caught and turned into a failure result (null, false, 0 or a message), so
        /// the real cause reaches the log file (#197). The class and method are filled in by the compiler.
        /// </summary>
        public static void LogFailure(Exception ex, [CallerMemberName] string operation = "", [CallerFilePath] string file = "") =>
            Log.LogError(ex, "{Dal}.{Operation} failed", Path.GetFileNameWithoutExtension(file), operation);

        /// <summary>
        /// Records an exception in a step the DAL deliberately carries on past (a notice, a presence check), at Warning.
        /// </summary>
        public static void LogSkipped(Exception ex, [CallerMemberName] string operation = "", [CallerFilePath] string file = "") =>
            Log.LogWarning(ex, "{Dal}.{Operation}: a non-essential step failed and was skipped", Path.GetFileNameWithoutExtension(file), operation);

        /// <summary>How many times a live-session write runs before a deadlock counts as a failure (#199).</summary>
        public const int DeadlockAttempts = 3;

        /// <summary>
        /// True if SQL Server chose this transaction as a deadlock victim (error 1205). Its transaction was rolled
        /// back, so the whole thing can safely run again.
        /// </summary>
        public static bool IsDeadlock(Exception ex) => ex is SqlException sql && sql.Number == 1205;

        /// <summary>Logs a deadlock that's about to be retried, then waits a moment so the other transaction can finish.</summary>
        public static void BeforeDeadlockRetry(Exception ex, int attempt, [CallerMemberName] string operation = "", [CallerFilePath] string file = "")
        {
            Log.LogWarning(ex, "{Dal}.{Operation} was a deadlock victim (attempt {Attempt} of {Attempts}); retrying",
                Path.GetFileNameWithoutExtension(file), operation, attempt, DeadlockAttempts);
            Thread.Sleep(Random.Shared.Next(10, 50) * attempt);
        }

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
