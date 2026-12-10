using System.Text.RegularExpressions;

namespace DndServer.User.Services
{
    /// <summary>
    /// What a new account's username, email and password must look like (#248). The app checks the same rules
    /// (RegistrationValidation.kt) so people see the problem before sending, but this is the real guard.
    /// </summary>
    public static class RegistrationRules
    {
        public const int UsernameMinLength = 3;
        public const int UsernameMaxLength = 32;

        // ASCII only: the username column is varchar, and look-alike letters from other alphabets would let one
        // account pass for another in player lists.
        private static readonly Regex UsernamePattern = new Regex("^[A-Za-z0-9_.-]+$", RegexOptions.CultureInvariant);

        /// <summary>Usernames are stored and looked up without surrounding spaces.</summary>
        public static string NormalizeUsername(string? username) => (username ?? string.Empty).Trim();

        /// <summary>Returns a message to show the user, or null if the username is fine. Pass a normalized username.</summary>
        public static string? UsernameProblem(string username)
        {
            if (string.IsNullOrWhiteSpace(username))
                return "Choose a username.";
            if (username.Length < UsernameMinLength || username.Length > UsernameMaxLength)
                return $"Usernames are {UsernameMinLength} to {UsernameMaxLength} characters long.";
            if (!UsernamePattern.IsMatch(username))
                return "Usernames can only use letters, numbers, dots, dashes and underscores.";
            return null;
        }

        /// <summary>Returns a message for the first problem with the request, or null if it can be registered.</summary>
        public static string? Problem(string username, string email, string? password)
        {
            var usernameProblem = UsernameProblem(username);
            if (usernameProblem != null)
                return usernameProblem;
            if (string.IsNullOrWhiteSpace(email))
                return "Enter your email address.";
            if (string.IsNullOrWhiteSpace(password))
                return "Choose a password.";
            return null;
        }
    }
}
