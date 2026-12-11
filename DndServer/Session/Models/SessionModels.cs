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
        /// <summary>Introducing an NPC, or revealing their name or a secret.</summary>
        public const int Npc = 6;
        /// <summary>Roll requests and their results.</summary>
        public const int Roll = 7;
        /// <summary>An entry the GM undid.</summary>
        public const int Undo = 8;
    }

    /// <summary>What a player's pop-up is about, so the app can label it.</summary>
    public static class NoticeKind
    {
        public const int General = 0;
        public const int ItemReceived = 1;
        public const int SecretRevealed = 2;
        public const int SomeoneNew = 3;
        public const int Coins = 4;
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
        /// <summary>The GM has called a short rest that hasn't ended (#135): players spend Hit Dice on their phones.</summary>
        public bool ShortRest { get; set; }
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
        /// <summary>For Use: 1 Weapon, 2 Armour, 3 Wondrous, 4 Consumable, 5 Gear, null if not set.</summary>
        public int? Category { get; set; }
        public int Quantity { get; set; } = 1;
        /// <summary>Null if the item has no charges.</summary>
        public int? Charges { get; set; }
        public int? MaxCharges { get; set; }
        /// <summary>0 none, 1 heals, 2 deals damage, 3 other.</summary>
        public int UseEffect { get; set; }
        /// <summary>e.g. "2d4+2".</summary>
        public string? UseRoll { get; set; }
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
        /// <summary>Whether their app has checked in during the last 20 seconds.</summary>
        public bool Online { get; set; }
        /// <summary>Death saves while at 0 HP (0-3 each). Reset when they're healed.</summary>
        public int DeathSuccesses { get; set; }
        public int DeathFailures { get; set; }
        // #135 Hit Dice and spell slots. Not secret: the same numbers are on the character's sheet.
        public int HitDie { get; set; } = 8;
        public int HitDiceSpent { get; set; }
        public int Constitution { get; set; } = 10;
        /// <summary>The class's spell slots at each spell level, 1 to 9 (all zeros for a class without them).</summary>
        public List<int> SpellSlots { get; set; } = DndServer.Player.Models.SpellSlotInfo.None();
        public List<int> SpellSlotsUsed { get; set; } = DndServer.Player.Models.SpellSlotInfo.None();
        public bool PactMagic { get; set; }
    }

    public class SessionEvent
    {
        public int Id { get; set; }
        public int Kind { get; set; }
        public string Text { get; set; } = "";
        public long CreatedTime { get; set; }
        /// <summary>The combat round, 0 while rolling initiative, null outside combat.</summary>
        public int? Round { get; set; }
        /// <summary>True if the GM can still undo this entry.</summary>
        public bool CanUndo { get; set; }
    }

    public class SessionNotice
    {
        public int Id { get; set; }
        public int CharacterId { get; set; }
        public string Title { get; set; } = "";
        public string Body { get; set; } = "";
        /// <summary>See NoticeKind.</summary>
        public int Kind { get; set; }
    }

    /// <summary>
    /// A roll the GM asked for. The GM gets the DC and everyone's results; a player gets only the request, their
    /// bonus and whether they've sent it (never the DC or anyone else's result).
    /// </summary>
    public class RollRequestState
    {
        public int Id { get; set; }
        /// <summary>1 ability check, 2 saving throw.</summary>
        public int Kind { get; set; }
        /// <summary>STR, DEX, CON, INT, WIS or CHA.</summary>
        public string Ability { get; set; } = "";
        /// <summary>GM only (0 for players).</summary>
        public int Dc { get; set; }
        /// <summary>True when the whole party was asked.</summary>
        public bool Everyone { get; set; }
        public List<RollResultState> Results { get; set; } = new List<RollResultState>();
    }

    public class RollResultState
    {
        public int CharacterId { get; set; }
        public string Name { get; set; } = "";
        /// <summary>Null until they send it.</summary>
        public int? Total { get; set; }
        /// <summary>GM only: Total >= DC. Null until sent.</summary>
        public bool? Passed { get; set; }
        /// <summary>The character's bonus for this roll (ability modifier, plus proficiency for a save they're proficient in).</summary>
        public int Bonus { get; set; }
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
        /// <summary>DM only. Gold from finished fights' prepared encounters, waiting to be given out or skipped (#222).</summary>
        public List<EncounterGold> EncounterGold { get; set; } = new List<EncounterGold>();
        /// <summary>The active fight, or null.</summary>
        public EncounterState? Encounter { get; set; }
        /// <summary>Unseen pop-ups for the caller's characters.</summary>
        public List<SessionNotice> Notices { get; set; } = new List<SessionNotice>();
        /// <summary>The open roll request, if any. Players only get it while one of their characters is asked.</summary>
        public RollRequestState? RollRequest { get; set; }
        /// <summary>Coins in the party fund (gp).</summary>
        public int PartyGold { get; set; }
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
        /// <summary>In a fight: how many rounds it lasts (counting down at the end of their turns). 0 = until removed.</summary>
        public int Rounds { get; set; }
    }

    public class UndoRequest : SessionRequest
    {
        public int EventId { get; set; }
    }

    public static class NpcActionKind
    {
        public const int Introduce = 1;
        public const int RevealName = 2;
        public const int RevealSection = 3;
    }

    public class NpcActionRequest : SessionRequest
    {
        public int NpcId { get; set; }
        /// <summary>See NpcActionKind.</summary>
        public int Action { get; set; }
        /// <summary>For RevealSection.</summary>
        public int? SectionId { get; set; }
    }

    public class RequestRollRequest : SessionRequest
    {
        /// <summary>Null = everyone at the table.</summary>
        public int? CharacterId { get; set; }
        /// <summary>1 ability check, 2 saving throw.</summary>
        public int Kind { get; set; }
        public string Ability { get; set; } = "";
        public int Dc { get; set; }

        public static readonly string[] Abilities = { "STR", "DEX", "CON", "INT", "WIS", "CHA" };

        public string? Validate()
        {
            if (Kind != 1 && Kind != 2) return "Choose an ability check or a saving throw";
            if (!Abilities.Contains((Ability ?? "").ToUpperInvariant())) return "Choose an ability";
            if (Dc < 1 || Dc > 40) return "The DC must be between 1 and 40";
            return null;
        }
    }

    public class SendRollRequest : SessionRequest
    {
        public int RequestId { get; set; }
        public int CharacterId { get; set; }
        public int Total { get; set; }
    }

    public class DeathSaveRequest : SessionRequest
    {
        public int CharacterId { get; set; }
        /// <summary>The d20 as rolled (1-20).</summary>
        public int Roll { get; set; }
    }

    public class UseItemRequest : SessionRequest
    {
        public int CharacterId { get; set; }
        public int ItemId { get; set; }
        /// <summary>For an item that heals: the HP rolled. 0 otherwise.</summary>
        public int Amount { get; set; }
    }

    public class GiveCoinsRequest : SessionRequest
    {
        /// <summary>Gold pieces in all.</summary>
        public int Gold { get; set; }
        /// <summary>Split evenly between these characters (any left over goes to the party fund if it's included, otherwise to the first).</summary>
        public List<int> CharacterIds { get; set; } = new List<int>();
        public bool ToPartyFund { get; set; }
        /// <summary>The finished fight whose gold this is, if any: giving it clears it from the Loot tab.</summary>
        public int? FromEncounterId { get; set; }
    }

    /// <summary>Gold a finished fight's prepared encounter carried, ready to split in the Loot tab.</summary>
    public class EncounterGold
    {
        public int EncounterId { get; set; }
        public string Name { get; set; } = "";
        public int Gold { get; set; }
    }

    /// <summary>Leaves a finished fight's gold out: it's cleared from the Loot tab without handing anything out.</summary>
    public class SkipEncounterGoldRequest : SessionRequest
    {
        public int EncounterId { get; set; }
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
        /// <summary>The log entry the GM can undo, with its text for the Undo toast. Null if there's nothing to undo.</summary>
        public int? UndoEventId { get; set; }
        public string? UndoText { get; set; }
    }

    public class RecapFight
    {
        public string Name { get; set; } = "";
        public int Rounds { get; set; }
        /// <summary>e.g. "3 defeated", "Brother Caddoc fled".</summary>
        public string Summary { get; set; } = "";
    }

    public class EndSessionResponse : SessionActionResponse
    {
        public string RecapTitle { get; set; } = "";
        public string RecapBody { get; set; } = "";
        public long StartedTime { get; set; }
        public long EndedTime { get; set; }
        public List<RecapFight> Fights { get; set; } = new List<RecapFight>();
        /// <summary>Items and coins handed out, as log lines.</summary>
        public List<string> Loot { get; set; } = new List<string>();
    }
}

namespace DndServer.Session.Models
{
    /// <summary>A past session on the campaign page: "6 · Into the crypt · Nov 28 · 3 h 40 m · 2 combats · 340 gp loot".</summary>
    public class SessionSummary
    {
        public int Id { get; set; }
        public int SessionNumber { get; set; }
        public long StartedTime { get; set; }
        public long EndedTime { get; set; }
        /// <summary>The title of the GM's recap, or "" if they didn't save one.</summary>
        public string Title { get; set; } = "";
        public int Combats { get; set; }
        /// <summary>Gold handed out with Give coins during the session.</summary>
        public int LootGold { get; set; }
    }

    public class GetSessionHistoryResponse
    {
        public bool Success { get; set; }
        public string Message { get; set; } = "";
        /// <summary>The number the next session will get, for "Start session 7".</summary>
        public int NextSessionNumber { get; set; } = 1;
        /// <summary>The live session's number, or null when none is running.</summary>
        public int? LiveSessionNumber { get; set; }
        public List<SessionSummary> Sessions { get; set; } = new List<SessionSummary>();
    }

    /// <summary>A past session's recap page. RecapTitle and RecapBody are the GM's saved recap, if any.</summary>
    public class GetSessionRecapResponse : EndSessionResponse
    {
        public int SessionNumber { get; set; }
        public int CampaignId { get; set; }
        public string CampaignName { get; set; } = "";
        public bool IsLive { get; set; }
        public int? RecapEntryId { get; set; }
        public bool RecapShared { get; set; }
        /// <summary>The recap entry's date (yyyy-MM-dd), so it can be shared or unshared without changing it.</summary>
        public string RecapDate { get; set; } = "";
        /// <summary>Gold handed out during the session (the sum of its coin awards).</summary>
        public int LootGold { get; set; }
        /// <summary>The GM's private notes for the session; only ever sent to the GM.</summary>
        public int? NotesEntryId { get; set; }
        public string Notes { get; set; } = "";
    }

    /// <summary>
    /// A player spends Hit Dice during the GM's short rest (#135): they roll the real dice and send the total. The server
    /// adds the Constitution modifier per die and the HP.
    /// </summary>
    public class SpendHitDiceRequest : SessionRequest
    {
        public int CharacterId { get; set; }
        public int Dice { get; set; }
        /// <summary>The dice's total, before the Constitution modifier.</summary>
        public int Rolled { get; set; }
    }
}
