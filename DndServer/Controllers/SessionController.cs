using DndServer.Dal;
using DndServer.Live;
using DndServer.Session.Models;
using DndServer.User.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace DndServer.Controllers
{
    /// <summary>
    /// Live sessions. The DM starts and ends a session, hands out items and calls rests. The DM can change any attendee's
    /// HP and conditions; a player can change their own character's. Apps poll GetLiveSession; after every change that
    /// succeeds, the campaign's connected apps are told through <see cref="LiveNotifier"/> (#138) so they fetch at once.
    /// </summary>
    [Route("api/[controller]")]
    [ApiController]
    [Authorize]
    public class SessionController : ControllerBase
    {
        AuthSql authSql = new AuthSql();
        AccessSql accessSql = new AccessSql();
        ClaimValidator claimValidator = new ClaimValidator();
        SessionSql sessionSql = new SessionSql();
        readonly LiveNotifier notifier;

        public SessionController(LiveNotifier notifier) => this.notifier = notifier;

        [HttpGet("GetLiveSession/{userId}/{campaignId}")]
        public async Task<ActionResult<LiveSessionResponse>> GetLiveSession(int userId, int campaignId)
        {
            var response = new LiveSessionResponse();
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (!accessSql.IsCampaignMember(userId, campaignId)) { response.Message = "Not a member of this campaign"; return StatusCode(StatusCodes.Status403Forbidden, response); }

            response.IsDm = accessSql.IsCampaignOwner(userId, campaignId);
            response.Session = sessionSql.GetLiveSession(campaignId);
            // Polling is how the GM sees who's connected.
            if (response.Session != null) sessionSql.MarkSeen(response.Session.Id, userId);
            response.Success = response.Session == null || sessionSql.FillLiveState(response, userId);
            response.Message = response.Session == null ? "no live session" : response.Success ? "live session" : "unable to load the session";
            return Ok(response);
        }

        /// <summary>The campaign's ended sessions for the GM's campaign page, and the next session's number.</summary>
        [HttpGet("GetSessionHistory/{userId}/{campaignId}")]
        public async Task<ActionResult<GetSessionHistoryResponse>> GetSessionHistory(int userId, int campaignId)
        {
            var response = new GetSessionHistoryResponse();
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (!accessSql.IsCampaignOwner(userId, campaignId)) { response.Message = "Only the campaign's GM can see its sessions"; return StatusCode(StatusCodes.Status403Forbidden, response); }

            var history = sessionSql.GetSessionHistory(campaignId);
            if (history == null) { response.Message = "unable to load the sessions"; return Ok(response); }
            return Ok(history);
        }

        /// <summary>One session's recap for the GM: fights, loot, their saved recap and their private notes.</summary>
        [HttpGet("GetSessionRecap/{userId}/{sessionId}")]
        public async Task<ActionResult<GetSessionRecapResponse>> GetSessionRecap(int userId, int sessionId)
        {
            var response = new GetSessionRecapResponse { SessionId = sessionId };
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            var session = sessionSql.GetSession(sessionId);
            // The GM's private notes are in here, so only the campaign's GM may read it.
            if (session == null || !accessSql.IsCampaignOwner(userId, session.CampaignId)) { response.Message = "Only the campaign's GM can see this recap"; return StatusCode(StatusCodes.Status403Forbidden, response); }

            var recap = sessionSql.GetSessionRecap(session);
            if (recap == null) { response.Message = "unable to load the recap"; return Ok(response); }
            return Ok(recap);
        }

        [HttpPost("StartSession")]
        public async Task<ActionResult<SessionActionResponse>> StartSession(StartSessionRequest request)
        {
            var response = new SessionActionResponse();
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (!accessSql.IsCampaignOwner(request.UserId, request.CampaignId)) { response.Message = "Only the campaign's GM can start a session"; return StatusCode(StatusCodes.Status403Forbidden, response); }
            if (request.CharacterIds.Count == 0) { response.Message = "Choose who's at the table"; return BadRequest(response); }
            if (accessSql.IsCampaignArchived(request.CampaignId)) { response.Message = "This campaign is archived. Restore it to start a session."; return BadRequest(response); }

            var id = sessionSql.StartSession(request.CampaignId, request.UserId, request.CharacterIds);
            response.SessionId = Math.Max(id, 0);
            response.Success = id > 0;
            if (id > 0) notifier.Changed(request.CampaignId, LiveChange.Live);
            response.Message = id > 0 ? "session started" : id == 0 ? "This campaign already has a live session" : "Couldn't start the session (are those characters in the campaign?)";
            return Ok(response);
        }

        [HttpPost("AdjustHp")]
        public async Task<ActionResult<SessionActionResponse>> AdjustHp(AdjustHpRequest request)
        {
            if (Math.Abs(request.Delta) > 9999) return BadRequest(new SessionActionResponse { Message = "That's too big a change" });
            return Run(request, request.CharacterId, dmOnly: false, isDm => sessionSql.AdjustHp(request, isDm));
        }

        [HttpPost("SetCondition")]
        public async Task<ActionResult<SessionActionResponse>> SetCondition(SetConditionRequest request)
        {
            if (string.IsNullOrWhiteSpace(request.Condition) || request.Condition.Contains(',') || request.Condition.Length > 50)
                return BadRequest(new SessionActionResponse { Message = "That isn't a valid condition" });
            if (request.Rounds < 0 || request.Rounds > 100) return BadRequest(new SessionActionResponse { Message = "A condition can last up to 100 rounds" });
            return Run(request, request.CharacterId, dmOnly: false, _ => sessionSql.SetCondition(request));
        }

        [HttpPost("GiveItem")]
        public async Task<ActionResult<SessionActionResponse>> GiveItem(GiveItemRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.GiveItem(request));

        [HttpPost("GiveItemToAll")]
        public async Task<ActionResult<SessionActionResponse>> GiveItemToAll(GiveItemToAllRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.GiveItemToAll(request));

        [HttpPost("LongRest")]
        public async Task<ActionResult<SessionActionResponse>> LongRest(SimpleSessionRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.LongRest(request));

        /// <summary>The GM calls a short rest (#135): players spend Hit Dice on their phones, and Pact Magic slots come back.</summary>
        [HttpPost("ShortRest")]
        public async Task<ActionResult<SessionActionResponse>> ShortRest(SimpleSessionRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.ShortRest(request));

        [HttpPost("EndShortRest")]
        public async Task<ActionResult<SessionActionResponse>> EndShortRest(SimpleSessionRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.EndShortRest(request));

        /// <summary>A player spends Hit Dice during the short rest, sending what the real dice rolled (or the GM does for them).</summary>
        [HttpPost("SpendHitDice")]
        public async Task<ActionResult<SessionActionResponse>> SpendHitDice(SpendHitDiceRequest request)
        {
            if (request.Dice < 1 || request.Dice > 20 || request.Rolled < 0 || request.Rolled > 240)
                return BadRequest(new SessionActionResponse { SessionId = request.SessionId, Message = "That isn't a Hit Dice roll" });
            return Run(request, request.CharacterId, dmOnly: false, _ => sessionSql.SpendHitDice(request));
        }

        [HttpPost("EndSession")]
        public async Task<ActionResult<EndSessionResponse>> EndSession(SimpleSessionRequest request)
        {
            var response = new EndSessionResponse { SessionId = request.SessionId };
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            var session = sessionSql.GetSession(request.SessionId);
            if (session == null || !accessSql.IsCampaignOwner(request.UserId, session.CampaignId)) { response.Message = "Only the campaign's GM can end the session"; return StatusCode(StatusCodes.Status403Forbidden, response); }

            var lines = sessionSql.EndSession(request.SessionId, request.UserId);
            response.Success = lines != null;
            response.Message = response.Success ? "session ended" : "This session isn't live";
            response.RecapTitle = $"Session {session.SessionNumber}: {session.CampaignName}";
            response.RecapBody = string.Join("\n", (lines ?? new List<string>()).Select(l => "• " + l));
            if (response.Success)
            {
                notifier.Changed(session.CampaignId, LiveChange.Live);
                sessionSql.FillRecap(request.SessionId, response);
            }
            return Ok(response);
        }

        // ----- The table: undo, NPCs, rolls, death saves, items and coins -----

        /// <summary>Undoes the GM's latest undoable change (HP, a condition, an NPC reveal, a removal, a fate).</summary>
        [HttpPost("Undo")]
        public async Task<ActionResult<SessionActionResponse>> Undo(UndoRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.Undo(request.SessionId, request.UserId, request.EventId));

        /// <summary>Introduce an NPC, reveal their real name, or one of their secrets. Everyone at the table gets a pop-up.</summary>
        [HttpPost("NpcAction")]
        public async Task<ActionResult<SessionActionResponse>> NpcAction(NpcActionRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.NpcAction(request));

        [HttpPost("RequestRoll")]
        public async Task<ActionResult<SessionActionResponse>> RequestRoll(RequestRollRequest request)
        {
            var invalid = request.Validate();
            if (invalid != null) return BadRequest(new SessionActionResponse { SessionId = request.SessionId, Message = invalid });
            return Run(request, null, dmOnly: true, _ => sessionSql.RequestRoll(request));
        }

        /// <summary>A player sends their total for a roll the GM asked for (or the GM types it in for them).</summary>
        [HttpPost("SendRoll")]
        public async Task<ActionResult<SessionActionResponse>> SendRoll(SendRollRequest request) =>
            Run(request, request.CharacterId, dmOnly: false, _ => sessionSql.SendRoll(request));

        [HttpPost("CloseRoll")]
        public async Task<ActionResult<SessionActionResponse>> CloseRoll(SimpleSessionRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.CloseRoll(request));

        [HttpPost("DeathSave")]
        public async Task<ActionResult<SessionActionResponse>> DeathSave(DeathSaveRequest request) =>
            Run(request, request.CharacterId, dmOnly: false, _ => sessionSql.DeathSave(request));

        /// <summary>Use a potion or a charge of an item the character holds.</summary>
        [HttpPost("UseItem")]
        public async Task<ActionResult<SessionActionResponse>> UseItem(UseItemRequest request) =>
            Run(request, request.CharacterId, dmOnly: false, _ => sessionSql.UseItem(request));

        [HttpPost("GiveCoins")]
        public async Task<ActionResult<SessionActionResponse>> GiveCoins(GiveCoinsRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.GiveCoins(request));

        /// <summary>Leaves a finished fight's prepared gold out, without handing anything out (#222).</summary>
        [HttpPost("SkipEncounterGold")]
        public async Task<ActionResult<SessionActionResponse>> SkipEncounterGold(SkipEncounterGoldRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.SkipEncounterGold(request));

        // ----- Combat -----

        [HttpPost("StartEncounter")]
        public async Task<ActionResult<SessionActionResponse>> StartEncounter(StartEncounterRequest request)
        {
            var invalid = request.Monsters.Select(m => m.Validate()).FirstOrDefault(v => v != null);
            if (invalid != null) return BadRequest(new SessionActionResponse { SessionId = request.SessionId, Message = invalid });
            return Run(request, null, dmOnly: true, _ => sessionSql.StartEncounter(request));
        }

        [HttpPost("AddMonsters")]
        public async Task<ActionResult<SessionActionResponse>> AddMonsters(AddMonstersRequest request)
        {
            if (request.Monsters.Count == 0) return BadRequest(new SessionActionResponse { SessionId = request.SessionId, Message = "Add at least one monster" });
            var invalid = request.Monsters.Select(m => m.Validate()).FirstOrDefault(v => v != null);
            if (invalid != null) return BadRequest(new SessionActionResponse { SessionId = request.SessionId, Message = invalid });
            return Run(request, null, dmOnly: true, _ => sessionSql.AddMonsters(request));
        }

        /// <summary>The DM can set anyone's initiative at any time; a player can set their own character's while initiative is being rolled.</summary>
        [HttpPost("SetInitiative")]
        public async Task<ActionResult<SessionActionResponse>> SetInitiative(SetInitiativeRequest request)
        {
            if (request.Initiative < -20 || request.Initiative > 60) return BadRequest(new SessionActionResponse { SessionId = request.SessionId, Message = "Initiative must be between -20 and 60" });
            var combatant = sessionSql.GetCombatant(request.CombatantId);
            if (combatant == null || combatant.Value.sessionId != request.SessionId) return BadRequest(new SessionActionResponse { SessionId = request.SessionId, Message = "That combatant isn't in this fight" });
            var playerMayRoll = combatant.Value.characterId != null && combatant.Value.encounterStatus == EncounterStatus.Rolling;
            return Run(request, playerMayRoll ? combatant.Value.characterId : null, dmOnly: !playerMayRoll, _ => sessionSql.SetInitiative(request));
        }

        [HttpPost("BeginCombat")]
        public async Task<ActionResult<SessionActionResponse>> BeginCombat(BeginCombatRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.BeginCombat(request));

        [HttpPost("RollForMonsters")]
        public async Task<ActionResult<SessionActionResponse>> RollForMonsters(SimpleSessionRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.RollForMonsters(request));

        [HttpPost("NextTurn")]
        public async Task<ActionResult<SessionActionResponse>> NextTurn(SimpleSessionRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.NextTurn(request));

        [HttpPost("PreviousTurn")]
        public async Task<ActionResult<SessionActionResponse>> PreviousTurn(SimpleSessionRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.PreviousTurn(request));

        [HttpPost("RemoveCombatant")]
        public async Task<ActionResult<SessionActionResponse>> RemoveCombatant(CombatantRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.RemoveCombatant(request));

        /// <summary>Players see a monster's (or NPC's) real name in the turn order from now on.</summary>
        [HttpPost("RevealCombatantName")]
        public async Task<ActionResult<SessionActionResponse>> RevealCombatantName(CombatantRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.RevealCombatantName(request));

        /// <summary>What happened to an NPC at 0 HP: dead, knocked out or fled.</summary>
        [HttpPost("SetFate")]
        public async Task<ActionResult<SessionActionResponse>> SetFate(SetFateRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.SetFate(request));

        [HttpPost("AdjustMonsterHp")]
        public async Task<ActionResult<SessionActionResponse>> AdjustMonsterHp(AdjustMonsterHpRequest request)
        {
            if (Math.Abs(request.Delta) > 9999) return BadRequest(new SessionActionResponse { SessionId = request.SessionId, Message = "That's too big a change" });
            return Run(request, null, dmOnly: true, _ => sessionSql.AdjustMonsterHp(request));
        }

        [HttpPost("SetMonsterCondition")]
        public async Task<ActionResult<SessionActionResponse>> SetMonsterCondition(SetMonsterConditionRequest request)
        {
            if (string.IsNullOrWhiteSpace(request.Condition) || request.Condition.Contains(',') || request.Condition.Length > 50)
                return BadRequest(new SessionActionResponse { SessionId = request.SessionId, Message = "That isn't a valid condition" });
            if (request.Rounds < 0 || request.Rounds > 100) return BadRequest(new SessionActionResponse { SessionId = request.SessionId, Message = "A condition can last up to 100 rounds" });
            return Run(request, null, dmOnly: true, _ => sessionSql.SetMonsterCondition(request));
        }

        [HttpPost("EndCombat")]
        public async Task<ActionResult<SessionActionResponse>> EndCombat(SimpleSessionRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.EndCombat(request));

        [HttpPost("MarkNoticesSeen")]
        public async Task<ActionResult<SessionActionResponse>> MarkNoticesSeen(MarkNoticesSeenRequest request)
        {
            var response = new SessionActionResponse { SessionId = request.SessionId };
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            response.Success = sessionSql.MarkNoticesSeen(request.SessionId, request.UserId, request.NoticeIds);
            return Ok(response);
        }

        /// <summary>
        /// Checks the caller, then runs a session change. DM-only actions need the campaign's DM; character actions are
        /// allowed for the DM or the character's owner. The change returns null on success or a message.
        /// </summary>
        ActionResult<SessionActionResponse> Run(SessionRequest request, int? characterId, bool dmOnly, Func<bool, string?> change)
        {
            var response = new SessionActionResponse { SessionId = request.SessionId };
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            var session = sessionSql.GetSession(request.SessionId);
            if (session == null || session.Status != SessionStatus.Live) { response.Message = "This session isn't live"; return BadRequest(response); }
            var isDm = accessSql.IsCampaignOwner(request.UserId, session.CampaignId);
            var allowed = isDm || (!dmOnly && characterId != null && accessSql.OwnsCharacter(request.UserId, characterId.Value));
            if (!allowed) { response.Message = dmOnly ? "Only the GM can do that" : "You can only change your own character"; return StatusCode(StatusCodes.Status403Forbidden, response); }

            var error = change(isDm);
            response.Success = error == null;
            if (error == null) notifier.Changed(session.CampaignId, LiveChange.Live);
            response.Message = error ?? "done";
            if (error == null && isDm)
            {
                response.UndoEventId = sessionSql.LastUndoEventId;
                response.UndoText = sessionSql.LastUndoText;
            }
            return Ok(response);
        }

        bool callerIs(int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            return claimValidator.validateClaimUser(userId, token, authSql);
        }
    }
}
