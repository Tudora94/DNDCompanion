using DndServer.Campaign.Models;
using DndServer.Dal;
using DndServer.Inventory.Models;
using DndServer.Prep.Models;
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
        SessionSql sessionSql = new SessionSql();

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
                // The campaign's DM can see any character's items; a player can only see their own character's.
                var isDm = accessSql.IsCampaignOwner(userId, campaignId);
                if (!isDm && !accessSql.OwnsCharacter(userId, playerId))
                {
                    response.Message = "You can only view your own character's items";
                    return StatusCode(StatusCodes.Status403Forbidden, response);
                }

                // Only the DM sees sections that haven't been revealed yet.
                inventoryService.getPlayerInventoryItems(playerId, campaignId, isDm, response);
                return Ok(response);
            }
            else
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }


        }
    

        // ----- Item sections (DM only: the SQL only touches items the caller created) -----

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

            var wasRevealed = sessionSql.IsSectionRevealed(request.SectionId);
            response.Success = inventoryService.SetSectionRevealed(request);
            response.Message = response.Success
                ? (request.IsRevealed ? "section revealed" : "section hidden")
                : "section failed to update";
            // A fresh reveal on an item someone holds pops up on their phone if they're at a live session.
            if (response.Success && request.IsRevealed && !wasRevealed) sessionSql.NotifyReveal(request.SectionId);
            return Ok(response);
        }

        /// <summary>DM only: every character in the campaign gets their own copy of an unassigned item, secret sections included.</summary>
        [HttpPost("GiveItemToCampaign")]
        public async Task<ActionResult<InventoryBaseResponse>> GiveItemToCampaign(GiveItemToCampaignRequest request)
        {
            var response = new InventoryBaseResponse();
            if (!callerIs(request.UserId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            if (!accessSql.IsCampaignOwner(request.UserId, request.CampaignId))
            {
                response.Message = "Only the campaign's GM can hand out its items";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }
            var error = sessionSql.GiveItemToCampaign(request.CampaignId, request.UserId, request.ItemId);
            response.Success = error == null;
            response.Message = error ?? "everyone received a copy";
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

        // ----- Names, charges, giving and the library (#176) -----

        /// <summary>GM only: show players an unidentified item's real name (or hide it again).</summary>
        [HttpPatch("SetNameRevealed")]
        public async Task<ActionResult<InventoryBaseResponse>> SetNameRevealed(SetNameRevealedRequest request)
        {
            var response = new InventoryBaseResponse();
            if (!callerIs(request.UserId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            response.Success = inventoryService.SetNameRevealed(request);
            if (!response.Success)
            {
                response.Message = "Only the GM who made the item can do that";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }
            response.Message = request.IsRevealed ? "name revealed" : "name hidden";
            return Ok(response);
        }

        /// <summary>The character holding the item, or the GM, uses one of its charges.</summary>
        [HttpPatch("UseCharge")]
        public async Task<ActionResult<ItemChargeResponse>> UseCharge(ItemChargeRequest request)
        {
            var response = new ItemChargeResponse();
            if (!callerIs(request.UserId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            var left = inventoryService.UseCharge(request);
            response.Success = left != null;
            response.Charges = left ?? 0;
            response.Message = left != null ? "charge used" : "No charges left, or that isn't your item";
            return Ok(response);
        }

        /// <summary>GM only: refill an item's charges.</summary>
        [HttpPatch("RefillCharges")]
        public async Task<ActionResult<ItemChargeResponse>> RefillCharges(ItemChargeRequest request)
        {
            var response = new ItemChargeResponse();
            if (!callerIs(request.UserId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            var charges = inventoryService.RefillCharges(request);
            response.Success = charges != null;
            response.Charges = charges ?? 0;
            response.Message = charges != null ? "charges refilled" : "That item has no charges, or isn't yours";
            return Ok(response);
        }

        /// <summary>A player gives an item their character holds to another character in the same campaign.</summary>
        [HttpPatch("GiveItemToCharacter")]
        public async Task<ActionResult<InventoryBaseResponse>> GiveItemToCharacter(GiveItemToCharacterRequest request)
        {
            var response = new InventoryBaseResponse();
            if (!callerIs(request.UserId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            var giver = sessionSql.HolderName(request.ItemId);
            response.Success = inventoryService.GiveToCharacter(request);
            if (!response.Success)
            {
                response.Message = "You can only give items your character holds, to someone in the same campaign";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }
            // At a live session the receiver gets a pop-up and the GM sees it in the log.
            if (giver != null) sessionSql.NotifyGift(request.ItemId, giver, request.UserId);
            response.Message = "item given";
            return Ok(response);
        }

        /// <summary>The GM's item library: reusable items kept apart from any campaign.</summary>
        [HttpGet("GetLibrary/{userId}")]
        public async Task<ActionResult<GetLibraryResponse>> GetLibrary([System.Web.Http.FromUri] int userId)
        {
            var response = new GetLibraryResponse();
            if (!callerIs(userId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            var items = inventoryService.GetLibrary(userId);
            response.Success = items != null;
            response.Items = items ?? new List<LibraryItem>();
            response.Message = items != null ? "library retrieved" : "unable to retrieve the library";
            return Ok(response);
        }

        /// <summary>GM only: put a copy of a library item in the campaign's unassigned items.</summary>
        [HttpPost("AddLibraryItemToCampaign")]
        public async Task<ActionResult<CreateInventoryItemResponse>> AddLibraryItemToCampaign(AddLibraryItemToCampaignRequest request)
        {
            var response = new CreateInventoryItemResponse();
            if (!callerIs(request.UserId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            if (!accessSql.IsCampaignOwner(request.UserId, request.CampaignId))
            {
                response.Message = "Only the campaign's GM can add items to it";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }
            response.ItemId = inventoryService.AddLibraryItemToCampaign(request);
            response.Success = response.ItemId != 0;
            response.Message = response.Success ? "item added to the campaign" : "That library item wasn't found";
            return Ok(response);
        }

        private bool callerIs(int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            return claimValidator.validateClaimUser(userId, token, authSql);
        }
    }
}
