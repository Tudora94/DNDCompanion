using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Authorization;
using DndServer.Campaign.Models;
using DndServer.Dal;
using DndServer.Campaign.Services;
using System.Net;
using System.Diagnostics;
using DndServer.User.Services;
using System.Security.Claims;

namespace DndServer.Controllers
{
    [Route("api/[controller]")]
    [ApiController]
    public class CampaignNewController : ControllerBase
    {
        CampaignSql campaignSql = new CampaignSql();
        AuthSql authSql = new AuthSql();
        ClaimValidator claimValidator = new ClaimValidator();
        AccessSql accessSql = new AccessSql();


        [HttpPost("CreateCampaign")]
        [Authorize]
        public async Task<ActionResult<int>> createCampaign(CreateCampaignRequestModel request)
        {
            //Check if CampaignName Exists
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(request.UserId, token, authSql);

                        var response = new CreateCampaignResponseModel();
            response.UserId = request.UserId;
            response.Name = request.Name;
            response.UpdateTime = request.UpdateTime;

            if (claimAccepted)
            {
                if(request.UpdateTime == 0)
                {
                    return BadRequest("Cannot have timestamp of 0");
                }

                var username = authSql.getUserNameFromId(request.UserId);

                var nameCheck = campaignSql.checkCampaignName(request.Name, request.UserId);

                if (!nameCheck)
                {
                    return BadRequest("Campaign Name already exists");
                }

                int CampaignId = campaignSql.CreateCampaign(username, request.Name, request.UpdateTime);

                response.CampaignId = CampaignId;

                return Ok(response);
            }
            return BadRequest("invalid User");
        }

        [HttpGet("GetCampaigns/{userId}")]
        [Authorize]
        public async Task<ActionResult<List<CreateCampaignResponseModel>>> getCampagins([System.Web.Http.FromUri] int userId) //pass in UserId
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(userId, token, authSql);

            if (claimAccepted)
            {

                CampaignListModel responseList = new CampaignListModel();

                responseList = campaignSql.getCampaigns(userId);

                return Ok(responseList.CampaignModels);
            } else
            {
                return BadRequest();
                //TODO update bad request to be better.
            }
        }

        [HttpGet("GetCampaign/{campaignId}")]
        [Authorize]
        public async Task<ActionResult<CampaignModel>> getCampaign([System.Web.Http.FromUri] int campaignId)
        {
            var userId = CurrentUser.GetUserId(User, accessSql);
            if (!accessSql.IsCampaignMember(userId, campaignId))
            {
                return StatusCode(StatusCodes.Status403Forbidden, "Not a member of this campaign");
            }

            //GetCampaignModelServices
            CampaignGeneratorService camp = new CampaignGeneratorService();
            var campaignResponse = camp.Campaign(campaignId);
            return Ok(campaignResponse);

        }

        [HttpPost("SetCampaignAttributes")]
        [Authorize]
        public async Task<ActionResult<Response>> setCampaignAttributes(CampaignModel model)
        {
            Response response = new Response();

            var userId = CurrentUser.GetUserId(User, accessSql);
            if (!accessSql.IsCampaignOwner(userId, model.CampaignID))
            {
                response.StatusCode = HttpStatusCode.Forbidden;
                response.ResponseString = "Only the campaign's GM can change its settings";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }

            CampaignSql campaignSql = new CampaignSql();

            response.ResponseString = campaignSql.setCampaignAttributes(model);

            response.StatusCode = HttpStatusCode.OK;

            return response;
        }

        [HttpPost("GenerateCampaignCode")]
        [Authorize]
        public async Task<ActionResult<CampaignCode>> setCampaignCode(CampaignIdModel model)
        {
            int campaignId = model.CampaignId;

            var userId = CurrentUser.GetUserId(User, accessSql);
            if (!accessSql.IsCampaignOwner(userId, campaignId))
            {
                return StatusCode(StatusCodes.Status403Forbidden, "Only the campaign's GM can generate a join code");
            }
            if (accessSql.IsCampaignArchived(campaignId))
            {
                return BadRequest("This campaign is archived. Restore it to invite players.");
            }

            CampaignCode code = new CampaignCode();
            CodeGeneratorService gen = new CodeGeneratorService();
            CampaignSql campaignSql = new CampaignSql();

            gen.generator();
            var randomCode = gen.GeneratedCode;
            code.CampaignRoomCode = randomCode;

            var success = campaignSql.setRoomCode(code, campaignId);

            if(success)
            {
                return Ok(code);
            }
            return BadRequest("Code generation failed");
        }

        /// <summary>The campaign's current join code ("" if none, or it has expired), for the GM's campaign page.</summary>
        [HttpGet("GetCampaignCode/{campaignId}")]
        [Authorize]
        public async Task<ActionResult<CampaignCode>> getCampaignCode([System.Web.Http.FromUri] int campaignId)
        {
            var userId = CurrentUser.GetUserId(User, accessSql);
            if (!accessSql.IsCampaignOwner(userId, campaignId))
            {
                return StatusCode(StatusCodes.Status403Forbidden, "Only the campaign's GM can see its join code");
            }
            var code = new CampaignSql().GetRoomCode(campaignId);
            if (code == null) return BadRequest("Couldn't look up the code");
            return Ok(new CampaignCode { CampaignRoomCode = code });
        }

        [HttpGet("GetPlayers/{campaignId}")]
        [Authorize]
        public async Task<ActionResult<List<CampaignPlayerModel>>> getPlayers([System.Web.Http.FromUri] int campaignId)
        {
            var userId = CurrentUser.GetUserId(User, accessSql);
            if (!accessSql.IsCampaignMember(userId, campaignId))
            {
                return StatusCode(StatusCodes.Status403Forbidden, "Not a member of this campaign");
            }

            List<CampaignPlayerModel> players = new List<CampaignPlayerModel>();
            CampaignSql campaignSql = new CampaignSql();
            players = campaignSql.getPlayers(campaignId);

            return Ok(players);
        }

        /// <summary>Archives (or restores) a campaign. GM only.</summary>
        [HttpPost("ArchiveCampaign")]
        [Authorize]
        public async Task<ActionResult<CampaignActionResponse>> archiveCampaign(ArchiveCampaignRequest request)
        {
            var response = new CampaignActionResponse();
            var userId = CurrentUser.GetUserId(User, accessSql);
            if (!accessSql.IsCampaignOwner(userId, request.CampaignId))
            {
                response.Message = "Only the campaign's GM can archive it";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }
            response.Success = campaignSql.setArchived(request.CampaignId, request.Archived, request.UpdateTime);
            response.Message = response.Success ? (request.Archived ? "Campaign archived" : "Campaign restored") : "Couldn't change the campaign";
            return Ok(response);
        }

        /// <summary>Renames a campaign. GM only.</summary>
        [HttpPost("RenameCampaign")]
        [Authorize]
        public async Task<ActionResult<CampaignActionResponse>> renameCampaign(RenameCampaignRequest request)
        {
            var response = new CampaignActionResponse();
            var userId = CurrentUser.GetUserId(User, accessSql);
            if (!accessSql.IsCampaignOwner(userId, request.CampaignId))
            {
                response.Message = "Only the campaign's GM can rename it";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }
            var name = (request.Name ?? "").Trim();
            if (name.Length == 0 || name.Length > 255)
            {
                response.Message = "Give the campaign a name (up to 255 characters)";
                return BadRequest(response);
            }
            var renamed = campaignSql.renameCampaign(request.CampaignId, name, request.UpdateTime);
            response.Success = renamed == 1;
            if (renamed == 0)
            {
                response.Message = "You already have a campaign with that name";
                return BadRequest(response);
            }
            response.Message = response.Success ? "Campaign renamed" : "Couldn't rename the campaign";
            return response.Success ? Ok(response) : StatusCode(StatusCodes.Status500InternalServerError, response);
        }

        /// <summary>Takes a character out of the campaign. GM only.</summary>
        [HttpPost("RemovePlayer")]
        [Authorize]
        public async Task<ActionResult<CampaignActionResponse>> removePlayer(RemovePlayerRequest request)
        {
            var response = new CampaignActionResponse();
            var userId = CurrentUser.GetUserId(User, accessSql);
            if (!accessSql.IsCampaignOwner(userId, request.CampaignId))
            {
                response.Message = "Only the campaign's GM can remove players";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }
            response.Success = campaignSql.removePlayer(request.CampaignId, request.CharacterId, request.UpdateTime);
            response.Message = response.Success ? "Player removed" : "That character isn't in this campaign";
            return response.Success ? Ok(response) : BadRequest(response);
        }

        /// <summary>Awards one level to each chosen character; their players take it on their own phones. GM only.</summary>
        [HttpPost("AwardLevel")]
        [Authorize]
        public async Task<ActionResult<CampaignActionResponse>> awardLevel(AwardLevelRequest request)
        {
            var response = new CampaignActionResponse();
            var userId = CurrentUser.GetUserId(User, accessSql);
            if (!accessSql.IsCampaignOwner(userId, request.CampaignId))
            {
                response.Message = "Only the campaign's GM can award levels";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }
            if (request.CharacterIds == null || request.CharacterIds.Count == 0 || request.CharacterIds.Count > 50)
            {
                response.Message = "Choose at least one character";
                return BadRequest(response);
            }
            if (accessSql.IsCampaignArchived(request.CampaignId))
            {
                response.Message = "This campaign is archived";
                return BadRequest(response);
            }
            var n = campaignSql.awardLevel(request.CampaignId, request.CharacterIds, request.UpdateTime);
            response.Success = n > 0;
            response.Message = n > 0 ? $"Level awarded to {n}" : "Every character must be in this campaign and below level 20";
            return response.Success ? Ok(response) : BadRequest(response);
        }

        [HttpDelete("DeleteCampaign/userId/{userId}/campaignId/{campaignId}")]
        [Authorize]
        public async Task<ActionResult<List<BaseResponse>>> deleteCampaign([System.Web.Http.FromUri] int campaignId, [System.Web.Http.FromUri] int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(userId, token, authSql);

            var response = new BaseResponse();

            if (claimAccepted) {

                if (!accessSql.IsCampaignOwner(userId, campaignId))
                {
                    response.Success = false;
                    response.Message = "Only the campaign's GM can delete it";
                    return StatusCode(StatusCodes.Status403Forbidden, response);
                }

                CampaignSql campaignSql = new CampaignSql();
                response.Success = campaignSql.deleteCampaign(campaignId);
                response.Message = response.Success ? "Campaign Deleted" : "Campaign could not be deleted";

                return Ok(response);

            }
            else {
                response.Success = false;
                response.Message = "Invalid User";
            return BadRequest(response);
            }

        }
    }
}
