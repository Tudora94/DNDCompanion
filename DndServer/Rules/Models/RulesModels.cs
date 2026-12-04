using System.Text.Json;

namespace DndServer.Rules.Models
{
    /// <summary>One rules entry: a class, background, species, feat, skill, tool, language, weapon or alignment.</summary>
    public class RulesEntryModel
    {
        public string Kind { get; set; } = "";
        public string Key { get; set; } = "";
        public string Name { get; set; } = "";
        /// <summary>"SRD 5.2.1" for the seeded rules; anything else (e.g. "Homebrew") was added by hand.</summary>
        public string Source { get; set; } = "";
        public int SortOrder { get; set; }
        /// <summary>The entry's details, in the shape docs/rules-data.md describes for its Kind.</summary>
        public JsonElement? Data { get; set; }
    }

    public class GetRulesResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public string RulesVersion { get; set; } = "";
        /// <summary>Changes whenever any entry of this rules version is added, changed or removed.</summary>
        public string Revision { get; set; } = "";
        /// <summary>True when the caller already has this revision; Entries is then empty.</summary>
        public bool UpToDate { get; set; }
        public List<RulesEntryModel> Entries { get; set; } = new List<RulesEntryModel>();
    }
}
