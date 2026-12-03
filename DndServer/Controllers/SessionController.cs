using DndServer.Dal;
using DndServer.Session.Models;
using DndServer.User.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace DndServer.Controllers
{
    /// <summary>
    /// Live sessions. The DM starts and ends a session, hands out items and calls rests. The DM can change any attendee's
    /// HP and conditions; a player can change their own character's. Apps poll GetLiveSession every 2 seconds.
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

        [HttpGet("GetLiveSession/{userId}/{campaignId}")]
        public async Task<ActionResult<LiveSessionResponse>> GetLiveSession([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int campaignId)
        {
            var response = new LiveSessionResponse();
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (!accessSql.IsCampaignMember(userId, campaignId)) { response.Message = "Not a member of this campaign"; return StatusCode(StatusCodes.Status403Forbidden, response); }

            response.IsDm = accessSql.IsCampaignOwner(userId, campaignId);
            response.Session = sessionSql.GetLiveSession(campaignId);
            response.Success = response.Session == null || sessionSql.FillLiveState(response, userId);
            response.Message = response.Session == null ? "no live session" : response.Success ? "live session" : "unable to load the session";
            return Ok(response);
        }

        [HttpPost("StartSession")]
        public async Task<ActionResult<SessionActionResponse>> StartSession(StartSessionRequest request)
        {
            var response = new SessionActionResponse();
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (!accessSql.IsCampaignOwner(request.UserId, request.CampaignId)) { response.Message = "Only the campaign's DM can start a session"; return StatusCode(StatusCodes.Status403Forbidden, response); }
            if (request.CharacterIds.Count == 0) { response.Message = "Choose who's at the table"; return BadRequest(response); }

            var id = sessionSql.StartSession(request.CampaignId, request.UserId, request.CharacterIds);
            response.SessionId = Math.Max(id, 0);
            response.Success = id > 0;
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

        [HttpPost("EndSession")]
        public async Task<ActionResult<EndSessionResponse>> EndSession(SimpleSessionRequest request)
        {
            var response = new EndSessionResponse { SessionId = request.SessionId };
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            var session = sessionSql.GetSession(request.SessionId);
            if (session == null || !accessSql.IsCampaignOwner(request.UserId, session.CampaignId)) { response.Message = "Only the campaign's DM can end the session"; return StatusCode(StatusCodes.Status403Forbidden, response); }

            var lines = sessionSql.EndSession(request.SessionId, request.UserId);
            response.Success = lines != null;
            response.Message = response.Success ? "session ended" : "This session isn't live";
            response.RecapTitle = $"Session {session.SessionNumber}: {session.CampaignName}";
            response.RecapBody = string.Join("\n", (lines ?? new List<string>()).Select(l => "• " + l));
            return Ok(response);
        }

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
        public async Task<ActionResult<SessionActionResponse>> BeginCombat(SimpleSessionRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.BeginCombat(request));

        [HttpPost("NextTurn")]
        public async Task<ActionResult<SessionActionResponse>> NextTurn(SimpleSessionRequest request) =>
            Run(request, null, dmOnly: true, _ => sessionSql.NextTurn(request));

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
            if (!allowed) { response.Message = dmOnly ? "Only the DM can do that" : "You can only change your own character"; return StatusCode(StatusCodes.Status403Forbidden, response); }

            var error = change(isDm);
            response.Success = error == null;
            response.Message = error ?? "done";
            return Ok(response);
        }

        bool callerIs(int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            return claimValidator.validateClaimUser(userId, token, authSql);
        }
    }
}
