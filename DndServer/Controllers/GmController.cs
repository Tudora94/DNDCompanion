using DndServer.Dal;
using DndServer.Gm.Models;
using DndServer.User.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace DndServer.Controllers
{
    /// <summary>
    /// GM tools: NPCs (per campaign, or kept in GM tools until they're moved into one, #222) and the GM's monster library.
    /// Players can only read the NPCs they've met.
    /// </summary>
    [Route("api/[controller]")]
    [ApiController]
    [Authorize]
    public class GmController : ControllerBase
    {
        AuthSql authSql = new AuthSql();
        AccessSql accessSql = new AccessSql();
        ClaimValidator claimValidator = new ClaimValidator();
        GmSql gmSql = new GmSql();

        // ---------- NPCs ----------

        [HttpGet("GetNpcs/{userId}")]
        public async Task<ActionResult<GetNpcsResponse>> GetNpcs([System.Web.Http.FromUri] int userId)
        {
            var response = new GetNpcsResponse();
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            var list = gmSql.GetNpcs(userId);
            response.Success = list != null;
            response.Npcs = list ?? new List<Npc>();
            response.Message = response.Success ? "npcs" : "unable to load NPCs";
            return Ok(response);
        }

        [HttpPost("SaveNpc")]
        public async Task<ActionResult<GmActionResponse>> SaveNpc(SaveNpcRequest request)
        {
            var response = new GmActionResponse { Id = request.Id };
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            var allowed = request.Id == 0
                ? request.CampaignId == null || accessSql.IsCampaignOwner(request.UserId, request.CampaignId.Value)
                : gmSql.OwnerOfNpc(request.Id) == request.UserId;
            if (!allowed) return Forbidden(response, "Only the campaign's GM can change its NPCs");
            var invalid = request.Validate();
            if (invalid != null) { response.Message = invalid; return BadRequest(response); }
            var (id, error) = gmSql.SaveNpc(request);
            response.Id = id;
            response.Success = error == null;
            response.Message = error ?? "NPC saved";
            return Ok(response);
        }

        [HttpPatch("IntroduceNpc")]
        public Task<ActionResult<GmActionResponse>> IntroduceNpc(NpcRequest request) => NpcAction(request, gmSql.Introduce, "introduced");

        [HttpPatch("RevealNpcName")]
        public Task<ActionResult<GmActionResponse>> RevealNpcName(NpcRequest request) => NpcAction(request, gmSql.RevealName, "name revealed");

        [HttpPatch("HealNpc")]
        public Task<ActionResult<GmActionResponse>> HealNpc(NpcRequest request) => NpcAction(request, gmSql.HealToFull, "healed to full");

        async Task<ActionResult<GmActionResponse>> NpcAction(NpcRequest request, Func<int, bool> action, string done)
        {
            var response = new GmActionResponse { Id = request.NpcId };
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (gmSql.OwnerOfNpc(request.NpcId) != request.UserId) return Forbidden(response, "Only the campaign's GM can change its NPCs");
            response.Success = action(request.NpcId);
            response.Message = response.Success ? done : "couldn't change the NPC";
            return Ok(response);
        }

        [HttpPatch("SetNpcSectionRevealed")]
        public async Task<ActionResult<GmActionResponse>> SetNpcSectionRevealed(SetNpcSectionRevealedRequest request)
        {
            var response = new GmActionResponse { Id = request.SectionId };
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (gmSql.OwnerOfNpcSection(request.SectionId) != request.UserId) return Forbidden(response, "Only the campaign's GM can reveal an NPC's secrets");
            response.Success = gmSql.SetSectionRevealed(request.SectionId, request.IsRevealed);
            response.Message = response.Success ? "section updated" : "couldn't update the section";
            return Ok(response);
        }

        [HttpPost("CopyNpc")]
        public async Task<ActionResult<GmActionResponse>> CopyNpc(CopyNpcRequest request)
        {
            var response = new GmActionResponse();
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (gmSql.OwnerOfNpc(request.NpcId) != request.UserId || !accessSql.IsCampaignOwner(request.UserId, request.ToCampaignId))
                return Forbidden(response, "You can only copy NPCs between your own campaigns");
            response.Id = gmSql.CopyNpc(request.UserId, request.NpcId, request.ToCampaignId);
            response.Success = response.Id != 0;
            response.Message = response.Success ? "NPC copied" : "couldn't copy the NPC";
            return Ok(response);
        }

        /// <summary>Moves an NPC kept in GM tools into one of the GM's campaigns, HP and secrets included.</summary>
        [HttpPatch("MoveNpcToCampaign")]
        public async Task<ActionResult<GmActionResponse>> MoveNpcToCampaign(MoveNpcToCampaignRequest request)
        {
            var response = new GmActionResponse { Id = request.NpcId };
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (gmSql.OwnerOfNpc(request.NpcId) != request.UserId || !accessSql.IsCampaignOwner(request.UserId, request.CampaignId))
                return Forbidden(response, "You can only move your own NPCs into your own campaigns");
            response.Success = gmSql.MoveToCampaign(request.NpcId, request.CampaignId);
            response.Message = response.Success ? "NPC moved to the campaign" : "That NPC is already in a campaign";
            return Ok(response);
        }

        [HttpDelete("DeleteNpc/{userId}/{npcId}")]
        public async Task<ActionResult<GmActionResponse>> DeleteNpc([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int npcId)
        {
            var response = new GmActionResponse { Id = npcId };
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (gmSql.OwnerOfNpc(npcId) != userId) return Forbidden(response, "Only the campaign's GM can delete its NPCs");
            response.Success = gmSql.DeleteNpc(npcId);
            response.Message = response.Success ? "NPC deleted" : "couldn't delete the NPC";
            return Ok(response);
        }

        /// <summary>For everyone in the campaign: the NPCs the party has met, as the party knows them.</summary>
        [HttpGet("GetKnownNpcs/{userId}/{campaignId}")]
        public async Task<ActionResult<GetKnownNpcsResponse>> GetKnownNpcs([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int campaignId)
        {
            var response = new GetKnownNpcsResponse();
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            if (!accessSql.IsCampaignMember(userId, campaignId))
            {
                response.Message = "Not a member of this campaign";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }
            var list = gmSql.GetKnownNpcs(campaignId);
            response.Success = list != null;
            response.Npcs = list ?? new List<KnownNpc>();
            response.Message = response.Success ? "known npcs" : "unable to load NPCs";
            return Ok(response);
        }

        // ---------- monsters ----------

        [HttpGet("GetMonsters/{userId}")]
        public async Task<ActionResult<GetMonstersResponse>> GetMonsters([System.Web.Http.FromUri] int userId)
        {
            var response = new GetMonstersResponse();
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            var list = gmSql.GetMonsters(userId);
            response.Success = list != null;
            response.Monsters = list ?? new List<Monster>();
            response.Message = response.Success ? "monsters" : "unable to load monsters";
            return Ok(response);
        }

        [HttpPost("SaveMonster")]
        public async Task<ActionResult<GmActionResponse>> SaveMonster(SaveMonsterRequest request)
        {
            var response = new GmActionResponse { Id = request.Id };
            if (!callerIs(request.UserId)) { response.Message = "Invalid user"; return BadRequest(response); }
            var invalid = request.Validate();
            if (invalid != null) { response.Message = invalid; return BadRequest(response); }
            var (id, error) = gmSql.SaveMonster(request);
            response.Id = id;
            response.Success = error == null;
            response.Message = error ?? "monster saved";
            return Ok(response);
        }

        [HttpDelete("DeleteMonster/{userId}/{monsterId}")]
        public async Task<ActionResult<GmActionResponse>> DeleteMonster([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] int monsterId)
        {
            var response = new GmActionResponse { Id = monsterId };
            if (!callerIs(userId)) { response.Message = "Invalid user"; return BadRequest(response); }
            response.Success = gmSql.DeleteMonster(userId, monsterId);
            response.Message = response.Success ? "monster deleted" : "That monster isn't in your library";
            return Ok(response);
        }

        ActionResult<GmActionResponse> Forbidden(GmActionResponse response, string message)
        {
            response.Message = message;
            return StatusCode(StatusCodes.Status403Forbidden, response);
        }

        bool callerIs(int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            return claimValidator.validateClaimUser(userId, token, authSql);
        }
    }
}
