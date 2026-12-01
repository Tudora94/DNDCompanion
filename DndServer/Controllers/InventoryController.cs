using DndServer.Campaign.Models;
using DndServer.Dal;
using DndServer.Inventory.Models;
using DndServer.Inventory.Services;
using DndServer.User.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace DndServer.Controllers
{
    [Route("api/[controller]")]
    [ApiController]
    [Authorize]
    public class InventoryController : ControllerBase
    {
        AuthSql authSql = new AuthSql();
        ClaimValidator claimValidator = new ClaimValidator();
        InventoryService inventoryService = new InventoryService();
        AccessSql accessSql = new AccessSql();

        private readonly ILogger<PlayerController> _logger;

        public InventoryController(ILogger<PlayerController> logger)
        {
            {
                _logger = logger;
            }
        }

        [HttpPost("CreateInventoryItem")]
        public async Task<ActionResult<CreateInventoryItemResponse>> CreateInventoryItem(CreateInventoryItemRequest request)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(request.UserId, token, authSql);

            var response = new CreateInventoryItemResponse();

            if (claimAccepted)
            {
                if (request.CampaignId != null && !accessSql.IsCampaignOwner(request.UserId, request.CampaignId.Value))
                {
                    response.Message = "Only the campaign's GM can add items to it";
                    return StatusCode(StatusCodes.Status403Forbidden, response);
                }

                var itemId = inventoryService.CreateInventoryItemAndGetId(request);



                //TODO handle failure to add
                if(itemId == 0)
                {
                    response.Message = "item failed to add";

                    return Ok(response);
                }
                else
                {
                    response.ItemId = itemId;
                    response.Message = "item added successfully";
                    response.Success = true;

                    return Ok(response);
                }

            }
            else
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
        }
        [HttpPut("UpdateInventoryItem")]
        public async Task<ActionResult<InventoryBaseResponse>> UpdateInventoryItem(UpdateInventoryItemRequest request)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(request.UserId, token, authSql);

            var response = new InventoryBaseResponse();
            if (claimAccepted)
            {
                var success = inventoryService.UpdateInventoryItem(request);
                if (success)
                {
                    response.Success = true;
                    response.Message = "Update Successful";
                    return Ok(response);
                }
                else
                {
                    response.Message = "update failed";
                    return Ok(response);
                }
            }
            else
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
        }

        [HttpGet("GetCampaignInventory/{userId}/{campaignId}")]
        public async Task<ActionResult<GetInventoryItemsForCampaignResponse>> GetInventoryItemsForCampaign([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int campaignId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(userId, token, authSql);

            var response = new GetInventoryItemsForCampaignResponse();
            if (claimAccepted)
            {
                var itemList = inventoryService.GetInventoryItems(userId, campaignId);
                if(itemList != null)
                {
                    response.Success = true;
                    response.Message = "successfully retrieved items";
                    response.InventoryItems = itemList;

                    return Ok(response);
                }
                else
                {
                    response.Message = "unable to retrieve items";
                    return Ok(response);
                }
            }
            else
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }

        }

        [HttpDelete("DeleteInventoryItem/{userId}/{itemId}")]
        public async Task<ActionResult<InventoryBaseResponse>> DeleteInventoryItem([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int itemId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(userId, token, authSql);

            var response = new InventoryBaseResponse();
            if (claimAccepted)
            {
                inventoryService.DeleteInventoryItem(userId, itemId, response);
                return Ok(response);
            }
            else
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
        }

        [HttpPatch("AddItemToPlayer")]
        public async Task<ActionResult<InventoryBaseResponse>> AddItemToPlayer(AddItemToPlayerRequest request)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(request.UserId, token, authSql);

            var response = new InventoryBaseResponse();
            if (claimAccepted)
            {
                if (!accessSql.IsCampaignOwner(request.UserId, request.CampaignId))
                {
                    response.Message = "Only the campaign's GM can hand out its items";
                    return StatusCode(StatusCodes.Status403Forbidden, response);
                }
                if (request.PlayerId != null && !accessSql.IsCharacterInCampaign(request.PlayerId.Value, request.CampaignId))
                {
                    response.Message = "That character is not in this campaign";
                    return StatusCode(StatusCodes.Status403Forbidden, response);
                }

                inventoryService.assignItemToPlayer(request, response);
                return Ok(response);
            }
            else
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }

        }

        [HttpGet("GetPlayerItems/{userId}/{playerId}/{campaignId}")]
        public async Task<ActionResult<GetInventoryItemsForCampaignResponse>> GetPlayerItems([System.Web.Http.FromUri] int userId,[System.Web.Http.FromUri] int playerId, [System.Web.Http.FromUri] int campaignId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(userId, token, authSql);

            var response = new GetInventoryItemsForCampaignResponse();
            if (claimAccepted)
            {
                // The campaign's GM can see any character's items; a player can only see their own character's.
                var isGm = accessSql.IsCampaignOwner(userId, campaignId);
                if (!isGm && !accessSql.OwnsCharacter(userId, playerId))
                {
                    response.Message = "You can only view your own character's items";
                    return StatusCode(StatusCodes.Status403Forbidden, response);
                }

                // Only the GM sees sections that haven't been revealed yet.
                inventoryService.getPlayerInventoryItems(playerId, campaignId, isGm, response);
                return Ok(response);
            }
            else
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }


        }
    

        // ----- Item sections (GM only: the SQL only touches items the caller created) -----

        [HttpPost("AddItemSection")]
        public async Task<ActionResult<AddItemSectionResponse>> AddItemSection(AddItemSectionRequest request)
        {
            var response = new AddItemSectionResponse();
            if (!callerIs(request.UserId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }

            response.SectionId = inventoryService.AddItemSection(request);
            response.Success = response.SectionId != 0;
            response.Message = response.Success ? "section added" : "section failed to add";
            return Ok(response);
        }

        [HttpPut("UpdateItemSection")]
        public async Task<ActionResult<InventoryBaseResponse>> UpdateItemSection(UpdateItemSectionRequest request)
        {
            var response = new InventoryBaseResponse();
            if (!callerIs(request.UserId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }

            response.Success = inventoryService.UpdateItemSection(request);
            response.Message = response.Success ? "section updated" : "section failed to update";
            return Ok(response);
        }

        [HttpPatch("SetSectionRevealed")]
        public async Task<ActionResult<InventoryBaseResponse>> SetSectionRevealed(SetSectionRevealedRequest request)
        {
            var response = new InventoryBaseResponse();
            if (!callerIs(request.UserId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }

            response.Success = inventoryService.SetSectionRevealed(request);
            response.Message = response.Success
                ? (request.IsRevealed ? "section revealed" : "section hidden")
                : "section failed to update";
            return Ok(response);
        }

        [HttpDelete("DeleteItemSection/{userId}/{sectionId}/{updateTime}")]
        public async Task<ActionResult<InventoryBaseResponse>> DeleteItemSection([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int sectionId, [System.Web.Http.FromUri] long updateTime)
        {
            var response = new InventoryBaseResponse();
            if (!callerIs(userId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }

            response.Success = inventoryService.DeleteItemSection(userId, sectionId, updateTime);
            response.Message = response.Success ? "section deleted" : "section failed to delete";
            return Ok(response);
        }

        private bool callerIs(int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            return claimValidator.validateClaimUser(userId, token, authSql);
        }
    }
}
