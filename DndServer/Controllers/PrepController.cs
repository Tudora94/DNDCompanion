using DndServer.Dal;
using DndServer.Prep.Models;
using DndServer.User.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace DndServer.Controllers
{
    /// <summary>Encounters the DM prepares ahead of a session. DM only.</summary>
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
            if (!accessSql.IsCampaignOwner(userId, campaignId)) { response.Message = "Only the campaign's DM can see its prepared encounters"; return StatusCode(StatusCodes.Status403Forbidden, response); }
            var list = prepSql.GetEncounters(campaignId);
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
            if (!accessSql.IsCampaignOwner(request.UserId, request.CampaignId)) { response.Message = "Only the campaign's DM can prepare encounters"; return StatusCode(StatusCodes.Status403Forbidden, response); }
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
            var campaignId = prepSql.CampaignOf(id);
            if (campaignId == null || !accessSql.IsCampaignOwner(userId, campaignId.Value)) { response.Message = "Only the campaign's DM can delete its prepared encounters"; return StatusCode(StatusCodes.Status403Forbidden, response); }
            response.Success = prepSql.Delete(campaignId.Value, id);
            response.Message = response.Success ? "encounter deleted" : "couldn't delete the encounter";
            return Ok(response);
        }

        bool callerIs(int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            return claimValidator.validateClaimUser(userId, token, authSql);
        }
    }
}
