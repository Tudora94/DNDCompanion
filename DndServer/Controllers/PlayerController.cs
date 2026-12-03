using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Authorization;
using DndServer.Campaign.Models;
using DndServer.Dal;
using DndServer.Campaign.Services;
using System.Net;
using System.Diagnostics;
using DndServer.Player.Models;
using DndServer.Player.Services;
using DndServer.User.Services;

namespace DndServer.Controllers
{
    [Route("api/[controller]")]
    [ApiController]
    [Authorize]
    public class PlayerController : ControllerBase
    {
        AuthSql authSql = new AuthSql();
        ClaimValidator claimValidator = new ClaimValidator();
        AccessSql accessSql = new AccessSql();
        CharacterSheetSql characterSheetSql = new CharacterSheetSql();

        private readonly ILogger<PlayerController> _logger;

        public PlayerController(ILogger<PlayerController> logger)
        {
            {
                _logger = logger;
            }
        }

        //TODO amend the below to eventually add player to campaign, already has the logic to validate campaign etc
        [HttpPatch("AddPlayerToCampaign")]
        public async Task<ActionResult<Response>> AddPlayerToCampaign(PlayerToCampaignRequest request)
        {

            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(request.UserId, token, authSql);

            if (claimAccepted)
            {

                PlayerServices services = new PlayerServices();
                PlayerToCampaignResponse response = new PlayerToCampaignResponse();

                if (services.ValidateRoomCode(request.RoomCode))
                {
                    var campaign = services.AddPlayerToCampaign(request);
                    if (campaign.campaignId != 0)
                    {
                        response.Success = true;
                        response.CampaignId = campaign.campaignId;
                        response.CampaignName = campaign.campaignName;
                        return Ok(response);
                    }
                }
                else
                {
                    return Ok(response);
                }
            }
            else
            {
                return BadRequest("invalid User");
            }
            return BadRequest("invalid User checking");

        }

        [HttpPost("CreatePlayer")]
        public async Task<ActionResult<Response>> CreatePlayer(NewCharacterModel request)
        {

            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(request.UserId, token, authSql);

            if (claimAccepted)
            {

                PlayerServices services = new PlayerServices();
                CreatePlayerResponse response = new CreatePlayerResponse();

                var playerId = services.AddPlayer(request);
                if (playerId != 0)
                {
                    response.PlayerId = playerId;
                    response.Success = true;
                    return Ok(response);
                }
                else
                {
                    return Ok(response);
                }
            }
            else
            {
                return BadRequest("Invalid user"); //TODO return a better response than a string.
            }
        }
        //TODO addPlayerToCampaign, getPlayer
        [HttpGet("GetPlayers/{userId}")]
        public async Task<ActionResult<Response>> GetPlayers([System.Web.Http.FromUri] int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(userId, token, authSql);

            if (claimAccepted)
            {
                PlayerServices services = new PlayerServices();

                var response = services.GetPlayers(userId);

                return Ok(response);
            }
            else
            {
                return BadRequest("Invalid user");
            }
        }

        [HttpDelete("DeleteCharacter/userId/{userId}/characterId/{characterId}/updateTime/{updateTime}")]
        public async Task<ActionResult<Response>> DeleteCharacter([System.Web.Http.FromUri] int characterId, [System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] long updateTime)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(userId, token, authSql);

            if (claimAccepted)
            {
                PlayerServices services = new PlayerServices();

                var response = new PlayerBaseResponse();
                var sqlResponse = services.DeletePlayer(characterId, userId, updateTime);
                if(sqlResponse)
                {
                    response.Success = true;
                    response.Message = "Character Deleted";
                }
                else
                {
                    response.Success = false;
                    response.Message = "Character not deleted";
                }
                return Ok(response);
            }
            else
            {
                return BadRequest("Invalid user");
            }
        }

        [HttpPut("UpdatePlayer")]
        public async Task<ActionResult<Response>> UpdatePlayer(UpdateCharacterRequest request)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(request.UserId, token, authSql);

            if (claimAccepted)
            {
                PlayerServices services = new PlayerServices();
                var response = new PlayerBaseResponse();

                var sqlResponse = services.UpdatePlayer(request);

                if(sqlResponse)
                {
                    response.Success = true;
                    response.Message = "Character Updated";
                }
                else
                {
                    response.Success = false;
                    response.Message = "Character failed to update";
                }
                return Ok(response);

            }
            else 
            {
                return BadRequest("Invalid user");
            }
        }
    

        /// <summary>The character's owner, or the DM of the campaign it has joined, can read its sheet.</summary>
        [HttpGet("GetCharacterSheet/{userId}/{characterId}")]
        public async Task<ActionResult<GetCharacterSheetResponse>> GetCharacterSheet([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int characterId)
        {
            var response = new GetCharacterSheetResponse();
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            if (!claimValidator.validateClaimUser(userId, token, authSql))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            if (!accessSql.OwnsCharacter(userId, characterId) && !accessSql.IsDmOfCharacter(userId, characterId))
            {
                response.Message = "You can only view your own characters or characters in your campaign";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }

            response.Sheet = characterSheetSql.GetSheet(characterId);
            response.Success = response.Sheet != null;
            response.Message = response.Success ? "sheet retrieved" : "unable to retrieve sheet";
            return Ok(response);
        }

        /// <summary>Only the character's owner can change its sheet.</summary>
        [HttpPut("UpdateCharacterSheet")]
        public async Task<ActionResult<PlayerBaseResponse>> UpdateCharacterSheet(UpdateCharacterSheetRequest request)
        {
            var response = new PlayerBaseResponse();
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            if (!claimValidator.validateClaimUser(request.UserId, token, authSql))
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
            if (!accessSql.OwnsCharacter(request.UserId, request.CharacterId))
            {
                response.Message = "You can only edit your own characters";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }

            response.Success = characterSheetSql.SaveSheet(request);
            response.Message = response.Success ? "Character sheet saved" : "Character sheet failed to save";
            return Ok(response);
        }
    }
}
