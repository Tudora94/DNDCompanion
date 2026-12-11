using System.Text.Json;

namespace DndServer.Player.Models
{
    /// <summary>
    /// A character made in the creation wizard (#162): the new character's name, its sheet (computed by the app from
    /// the choices), and the build itself (every choice, as the app's CharacterBuild JSON; see docs/rules-data.md).
    /// </summary>
    public class CreateCharacterFromBuildRequest
    {
        public const int MaxBuildLength = 32000;

        public int UserId { get; set; }
        public long UpdateTime { get; set; }
        public string Name { get; set; } = "";
        /// <summary>Optional campaign code to join straight away.</summary>
        public string? RoomCode { get; set; }
        public CharacterSheetFields Sheet { get; set; } = new CharacterSheetFields();
        public JsonElement? Build { get; set; }
        /// <summary>The spells the character starts with (#275): chosen in the creator, or given by its species. Saved on the sheet.</summary>
        public List<CharacterSpellChoice>? Spells { get; set; }

        /// <summary>Returns a description of the first invalid value, or null if the request is usable.</summary>
        public string? Validate()
        {
            if (string.IsNullOrWhiteSpace(Name)) return "Give your character a name";
            if (Name.Trim().Length > 255) return "The name must be 255 characters or fewer";
            if (Sheet == null) return "The character sheet is missing";
            if (Sheet.Level != 1) return "New characters start at level 1";
            var sheetError = Sheet.Validate();
            if (sheetError != null) return sheetError;
            if ((Sheet.Notes ?? "").Length > 10000) return "Notes must be 10000 characters or fewer";
            if (RoomCode != null && RoomCode.Trim().Length > 6) return "Campaign codes are 6 characters";
            var spells = Spells ?? new();
            if (spells.Count > 100 || spells.Any(s => string.IsNullOrWhiteSpace(s?.Key) || s.Key.Length > 80)) return "Up to 100 spells, each with a key";
            if (spells.Select(s => s.Key).Distinct().Count() != spells.Count) return "A spell is listed twice";

            if (Build == null || Build.Value.ValueKind != JsonValueKind.Object) return "The character's choices are missing";
            if (Build.Value.GetRawText().Length > MaxBuildLength) return "The character's choices are too long";
            foreach (var (field, max) in new[] { ("rulesVersion", 20), ("classKey", 100), ("backgroundKey", 100), ("speciesKey", 100) })
            {
                var value = BuildString(field);
                if (string.IsNullOrWhiteSpace(value)) return $"The character's choices have no {field}";
                if (value.Length > max) return $"The character's {field} is too long";
            }
            return null;
        }

        /// <summary>A top-level string field of the build, or null if it's missing or not a string.</summary>
        public string? BuildString(string field) =>
            Build != null && Build.Value.ValueKind == JsonValueKind.Object &&
            Build.Value.TryGetProperty(field, out var value) && value.ValueKind == JsonValueKind.String
                ? value.GetString()
                : null;
    }

    public class CreateCharacterFromBuildResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public int PlayerId { get; set; }
        /// <summary>True if a campaign code was given and the character joined that campaign.</summary>
        public bool JoinedCampaign { get; set; }
        public int? CampaignId { get; set; }
        public string? CampaignName { get; set; }
    }

    public class CharacterBuildModel
    {
        public int CharacterId { get; set; }
        public string RulesVersion { get; set; } = "";
        public string ClassKey { get; set; } = "";
        public string BackgroundKey { get; set; } = "";
        public string SpeciesKey { get; set; } = "";
        public JsonElement? Build { get; set; }
        public long UpdateTime { get; set; }
    }

    public class GetCharacterBuildResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        /// <summary>False for characters made without the wizard (only a name).</summary>
        public bool Exists { get; set; }
        public CharacterBuildModel? Build { get; set; }
    }
}
