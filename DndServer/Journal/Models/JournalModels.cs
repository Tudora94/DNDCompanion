using System.Globalization;

namespace DndServer.Journal.Models
{
    public class JournalEntry
    {
        public int Id { get; set; }
        public int CampaignId { get; set; }
        public int AuthorUserId { get; set; }
        /// <summary>The author's first name, for display.</summary>
        public string AuthorName { get; set; } = "";
        /// <summary>True if the author is the campaign's DM.</summary>
        public bool IsDmEntry { get; set; }
        public string Title { get; set; } = "";
        public string Body { get; set; } = "";
        /// <summary>yyyy-MM-dd</summary>
        public string SessionDate { get; set; } = "";
        public bool IsShared { get; set; }
        public long CreatedTime { get; set; }
        public long UpdateTime { get; set; }
    }

    public abstract class JournalEntryFields
    {
        public int UserId { get; set; }
        public long UpdateTime { get; set; }
        public string Title { get; set; } = "";
        public string Body { get; set; } = "";
        /// <summary>yyyy-MM-dd</summary>
        public string SessionDate { get; set; } = "";
        public bool IsShared { get; set; } = true;

        /// <summary>Returns a description of the first invalid value, or null if the entry is valid.</summary>
        public string? Validate()
        {
            if (string.IsNullOrWhiteSpace(Title)) return "An entry needs a title";
            if (Title.Length > 255) return "Title must be 255 characters or fewer";
            if (ParsedDate() == null) return "Session date must be a date in the form yyyy-MM-dd";
            return null;
        }

        public DateTime? ParsedDate() =>
            DateTime.TryParseExact(SessionDate, "yyyy-MM-dd", CultureInfo.InvariantCulture, DateTimeStyles.None, out var d) ? d : null;
    }

    public class CreateJournalEntryRequest : JournalEntryFields
    {
        public int CampaignId { get; set; }
        /// <summary>The session this entry recaps. Only the campaign's GM may set it, to one of the campaign's sessions.</summary>
        public int? SessionId { get; set; }
    }

    public class UpdateJournalEntryRequest : JournalEntryFields
    {
        public int EntryId { get; set; }
    }

    public class GetJournalResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public List<JournalEntry> Entries { get; set; } = new List<JournalEntry>();
    }

    public class JournalEntryResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public int EntryId { get; set; }
    }
}
