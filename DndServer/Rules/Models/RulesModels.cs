using System.Text.Json;

namespace DndServer.Rules.Models
{
    /// <summary>
    /// One rules entry: a class, background, species, feat, skill, tool, language, weapon or alignment (the wizard's),
    /// or a monster, spell, condition, equipment, magic-item or class-level (the reference kinds, #204).
    /// </summary>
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
        /// <summary>
        /// Changes whenever an entry this response covers is added, changed or removed: every kind but the reference
        /// kinds for GetRules, the one kind for GetKind.
        /// </summary>
        public string Revision { get; set; } = "";
        /// <summary>True when the caller already has this revision; Entries is then empty.</summary>
        public bool UpToDate { get; set; }
        public List<RulesEntryModel> Entries { get; set; } = new List<RulesEntryModel>();
    }

    /// <summary>GetKind: every entry of one kind, for the app to cache.</summary>
    public class GetRulesKindResponse : GetRulesResponse
    {
        public string Kind { get; set; } = "";
    }

    /// <summary>One search match, without its details (GetEntry has those).</summary>
    public class RulesSearchResult
    {
        public string Key { get; set; } = "";
        public string Name { get; set; } = "";
        public string Source { get; set; } = "";
        /// <summary>A one-line summary, e.g. "CR 1/4 · Small fey · 10 HP · AC 15". Empty for kinds without one.</summary>
        public string Line { get; set; } = "";
    }

    public class SearchRulesResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public List<RulesSearchResult> Results { get; set; } = new List<RulesSearchResult>();
    }

    public class GetRulesEntryResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public RulesEntryModel? Entry { get; set; }
    }
}
