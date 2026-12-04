namespace DndServer.Session.Models
{
    public static class SessionStatus
    {
        public const int Live = 1;
        public const int Ended = 2;
    }

    public static class SessionEventKind
    {
        public const int General = 0;
        public const int Hp = 1;
        public const int Condition = 2;
        public const int Item = 3;
        public const int Rest = 4;
        /// <summary>A character dropping to 0 HP or a monster being defeated.</summary>
        public const int Down = 5;
    }

    public class SessionInfo
    {
        public int Id { get; set; }
        public int CampaignId { get; set; }
        public string CampaignName { get; set; } = "";
        public int SessionNumber { get; set; }
        public int Status { get; set; }
        public long StartedTime { get; set; }
        public long UpdateTime { get; set; }
    }

    public class SessionItem
    {
        public int Id { get; set; }
        public string Name { get; set; } = "";
        public int ItemType { get; set; }
        /// <summary>Only sent to the DM (0 for players): how many of the item's secret sections are still hidden.</summary>
        public int SectionCount { get; set; }
        /// <summary>Only sent to the DM: the prepared encounter this loot was set aside for, if any.</summary>
        public string? PreparedFor { get; set; }
    }

    public class Attendee
    {
        public int CharacterId { get; set; }
        public int OwnerUserId { get; set; }
        public string Name { get; set; } = "";
        public string ClassName { get; set; } = "";
        public int Level { get; set; }
        public int CurrentHp { get; set; }
        public int MaxHp { get; set; }
        public int TempHp { get; set; }
        public int ArmorClass { get; set; }
        public List<string> Conditions { get; set; } = new List<string>();
        /// <summary>For the DM: every attendee's items. For a player: only their own characters' items.</summary>
        public List<SessionItem> Items { get; set; } = new List<SessionItem>();
    }

    public class SessionEvent
    {
        public int Id { get; set; }
        public int Kind { get; set; }
        public string Text { get; set; } = "";
        public long CreatedTime { get; set; }
        /// <summary>The combat round, 0 while rolling initiative, null outside combat.</summary>
        public int? Round { get; set; }
    }

    public class SessionNotice
    {
        public int Id { get; set; }
        public int CharacterId { get; set; }
        public string Title { get; set; } = "";
        public string Body { get; set; } = "";
    }

    public class LiveSessionResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        /// <summary>Null when the campaign has no live session.</summary>
        public SessionInfo? Session { get; set; }
        public bool IsDm { get; set; }
        public List<Attendee> Attendees { get; set; } = new List<Attendee>();
        /// <summary>DM only. Newest first.</summary>
        public List<SessionEvent> Events { get; set; } = new List<SessionEvent>();
        /// <summary>DM only. Campaign items not yet given to anyone.</summary>
        public List<SessionItem> Loot { get; set; } = new List<SessionItem>();
        /// <summary>The active fight, or null.</summary>
        public EncounterState? Encounter { get; set; }
        /// <summary>Unseen pop-ups for the caller's characters.</summary>
        public List<SessionNotice> Notices { get; set; } = new List<SessionNotice>();
    }

    public abstract class SessionRequest
    {
        public int UserId { get; set; }
        public int SessionId { get; set; }
    }

    public class StartSessionRequest
    {
        public int UserId { get; set; }
        public int CampaignId { get; set; }
        public List<int> CharacterIds { get; set; } = new List<int>();
    }

    public class AdjustHpRequest : SessionRequest
    {
        public int CharacterId { get; set; }
        /// <summary>Negative for damage, positive for healing. Damage comes off temporary HP first.</summary>
        public int Delta { get; set; }
    }

    public class SetConditionRequest : SessionRequest
    {
        public int CharacterId { get; set; }
        public string Condition { get; set; } = "";
        public bool On { get; set; }
    }

    public class GiveItemRequest : SessionRequest
    {
        public int ItemId { get; set; }
        public int CharacterId { get; set; }
    }

    public class GiveItemToAllRequest : SessionRequest
    {
        public int ItemId { get; set; }
    }

    public class SimpleSessionRequest : SessionRequest { }

    public class MarkNoticesSeenRequest : SessionRequest
    {
        public List<int> NoticeIds { get; set; } = new List<int>();
    }

    public class SessionActionResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        public int SessionId { get; set; }
    }

    public class EndSessionResponse : SessionActionResponse
    {
        public string RecapTitle { get; set; } = "";
        public string RecapBody { get; set; } = "";
    }
}
