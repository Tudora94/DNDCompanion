using DndServer.Dal;
using DndServer.Prep.Models;
using DndServer.User.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace DndServer.Controllers
{
    /// <summary>Encounters the GM prepares ahead of a session, in a campaign or kept in GM tools (#222). GM only.</summary>
    [Route("api/[controller]")]
    [ApiController]
    [Authorize]
    public class PrepController : ControllerBase
    {
        AuthSql authSql = new AuthSql();
        AccessSql accessSql = new AccessSql();
        ClaimValidator claimValidator = new ClaimValidator();
        PrepSql prepSql = new PrepSql();

        [HttpGet("GetPreparedEncounters/{userId}/{campaignId}")]
        public async Task<ActionResult<GetPreparedEncountersResponse>> GetPreparedEncounters([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int campaignId)
        {
            var response = new GetPreparedEncountersResponse();
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (!accessSql.IsCampaignOwner(userId, campaignId)) { response.Message = "Only the campaign's GM can see its prepared encounters"; return StatusCode(StatusCodes.Status403Forbidden, response); }
            var list = prepSql.GetEncounters(campaignId);
            response.Success = list != null;
            response.Encounters = list ?? new List<PreparedEncounter>();
            response.Message = response.Success ? "prepared encounters" : "unable to load prepared encounters";
            return Ok(response);
        }

        /// <summary>The encounters the GM keeps in GM tools, not in any campaign yet.</summary>
        [HttpGet("GetLibraryEncounters/{userId}")]
        public async Task<ActionResult<GetPreparedEncountersResponse>> GetLibraryEncounters([System.Web.Http.FromUri] int userId)
        {
            var response = new GetPreparedEncountersResponse();
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            var list = prepSql.GetLibraryEncounters(userId);
            response.Success = list != null;
            response.Encounters = list ?? new List<PreparedEncounter>();
            response.Message = response.Success ? "prepared encounters" : "unable to load prepared encounters";
            return Ok(response);
        }

        [HttpPost("SavePreparedEncounter")]
        public async Task<ActionResult<PrepActionResponse>> SavePreparedEncounter(SavePreparedEncounterRequest request)
        {
            var response = new PrepActionResponse { Id = request.Id };
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (request.CampaignId != null && !accessSql.IsCampaignOwner(request.UserId, request.CampaignId.Value)) { response.Message = "Only the campaign's GM can prepare encounters"; return StatusCode(StatusCodes.Status403Forbidden, response); }
            if (request.Id != 0 && prepSql.OwnerOf(request.Id) != request.UserId) { response.Message = "That encounter isn't yours"; return StatusCode(StatusCodes.Status403Forbidden, response); }
            var invalid = request.Validate();
            if (invalid != null) { response.Message = invalid; return BadRequest(response); }
            var (id, error) = prepSql.Save(request);
            response.Id = id;
            response.Success = error == null;
            response.Message = error ?? "encounter saved";
            return Ok(response);
        }

        [HttpDelete("DeletePreparedEncounter/{userId}/{id}")]
        public async Task<ActionResult<PrepActionResponse>> DeletePreparedEncounter([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int id)
        {
            var response = new PrepActionResponse { Id = id };
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (prepSql.OwnerOf(id) != userId) { response.Message = "Only the GM who prepared it can delete an encounter"; return StatusCode(StatusCodes.Status403Forbidden, response); }
            response.Success = prepSql.Delete(id);
            response.Message = response.Success ? "encounter deleted" : "couldn't delete the encounter";
            return Ok(response);
        }

        /// <summary>Copies an encounter from GM tools into one of the GM's campaigns; the original stays for reuse.</summary>
        [HttpPost("CopyEncounterToCampaign")]
        public async Task<ActionResult<PrepActionResponse>> CopyEncounterToCampaign(CopyEncounterToCampaignRequest request)
        {
            var response = new PrepActionResponse();
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (prepSql.OwnerOf(request.Id) != request.UserId || !accessSql.IsCampaignOwner(request.UserId, request.CampaignId))
            { response.Message = "You can only add your own encounters to your own campaigns"; return StatusCode(StatusCodes.Status403Forbidden, response); }
            var (id, error) = prepSql.CopyToCampaign(request.UserId, request.Id, request.CampaignId);
            response.Id = id;
            response.Success = error == null;
            response.Message = error ?? "encounter added to the campaign";
            return Ok(response);
        }

        bool callerIs(int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            return claimValidator.validateClaimUser(userId, token, authSql);
        }
    }
}
