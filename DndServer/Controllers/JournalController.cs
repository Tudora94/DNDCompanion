using DndServer.Dal;
using DndServer.Journal.Models;
using DndServer.User.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace DndServer.Controllers
{
    /// <summary>
    /// The campaign journal: GM session recaps and player notes. Anyone in the campaign (the DM or a player with a
    /// character in it) can read shared entries and write their own; only an entry's author can change or delete it.
    /// </summary>
    [Route("api/[controller]")]
    [ApiController]
    [Authorize]
    public class JournalController : ControllerBase
    {
        AuthSql authSql = new AuthSql();
        AccessSql accessSql = new AccessSql();
        ClaimValidator claimValidator = new ClaimValidator();
        JournalSql journalSql = new JournalSql();
        SessionSql sessionSql = new SessionSql();

        [HttpGet("GetJournal/{userId}/{campaignId}")]
        public async Task<ActionResult<GetJournalResponse>> GetJournal([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int campaignId)
        {
            var response = new GetJournalResponse();
            if (!callerIs(userId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            if (!accessSql.IsCampaignMember(userId, campaignId))
            {
                response.Message = "Not a member of this campaign";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }

            var entries = journalSql.GetEntries(userId, campaignId);
            response.Success = entries != null;
            response.Entries = entries ?? new List<JournalEntry>();
            response.Message = response.Success ? "journal retrieved" : "unable to retrieve journal";
            return Ok(response);
        }

        [HttpPost("CreateJournalEntry")]
        public async Task<ActionResult<JournalEntryResponse>> CreateJournalEntry(CreateJournalEntryRequest request)
        {
            var response = new JournalEntryResponse();
            if (!callerIs(request.UserId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            var invalid = request.Validate();
            if (invalid != null)
            {
                response.Message = invalid;
                return BadRequest(response);
            }
            if (!accessSql.IsCampaignMember(request.UserId, request.CampaignId))
            {
                response.Message = "Not a member of this campaign";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }
            if (request.SessionId != null)
            {
                // Only the GM files recaps under a session, and only under one of this campaign's.
                var session = sessionSql.GetSession(request.SessionId.Value);
                if (session == null || session.CampaignId != request.CampaignId || !accessSql.IsCampaignOwner(request.UserId, request.CampaignId))
                {
                    response.Message = "Only the campaign's GM can link an entry to one of its sessions";
                    return StatusCode(StatusCodes.Status403Forbidden, response);
                }
            }

            response.EntryId = journalSql.CreateEntry(request);
            response.Success = response.EntryId != 0;
            response.Message = response.Success ? "entry added" : "entry failed to add";
            return Ok(response);
        }

        [HttpPut("UpdateJournalEntry")]
        public async Task<ActionResult<JournalEntryResponse>> UpdateJournalEntry(UpdateJournalEntryRequest request)
        {
            var response = new JournalEntryResponse { EntryId = request.EntryId };
            if (!callerIs(request.UserId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            var invalid = request.Validate();
            if (invalid != null)
            {
                response.Message = invalid;
                return BadRequest(response);
            }

            // Scoped to the author in SQL, so another user's id simply matches nothing.
            response.Success = journalSql.UpdateEntry(request);
            response.Message = response.Success ? "entry updated" : "entry not found or not yours";
            return Ok(response);
        }

        [HttpDelete("DeleteJournalEntry/{userId}/{entryId}")]
        public async Task<ActionResult<JournalEntryResponse>> DeleteJournalEntry([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int entryId)
        {
            var response = new JournalEntryResponse { EntryId = entryId };
            if (!callerIs(userId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }

            response.Success = journalSql.DeleteEntry(userId, entryId);
            response.Message = response.Success ? "entry deleted" : "entry not found or not yours";
            return Ok(response);
        }

        private bool callerIs(int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            return claimValidator.validateClaimUser(userId, token, authSql);
        }
    }
}
