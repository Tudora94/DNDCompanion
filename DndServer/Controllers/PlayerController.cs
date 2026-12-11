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
        CharacterBuildSql characterBuildSql = new CharacterBuildSql();
        RulesSql rulesSql = new RulesSql();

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
        public async Task<ActionResult<Response>> GetPlayers(int userId)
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
        public async Task<ActionResult<Response>> DeleteCharacter(int characterId, int userId, long updateTime)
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
    

        /// <summary>
        /// Creates a character from the creation wizard: the character, its sheet and every choice made (the build),
        /// in one transaction, then joins the campaign if a code was given. A bad code doesn't stop the character
        /// being created; the response says it didn't join.
        /// </summary>
        [HttpPost("CreateCharacterFromBuild")]
        public async Task<ActionResult<CreateCharacterFromBuildResponse>> CreateCharacterFromBuild(CreateCharacterFromBuildRequest request)
        {
            var response = new CreateCharacterFromBuildResponse();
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
            var rulesVersion = request.BuildString("rulesVersion")!;
            foreach (var (kind, field, label) in new[] { ("class", "classKey", "class"), ("background", "backgroundKey", "background"), ("species", "speciesKey", "species") })
            {
                if (!rulesSql.EntryExists(rulesVersion, kind, request.BuildString(field)!))
                {
                    response.Message = $"Unknown {label}. Update the app and try again.";
                    return BadRequest(response);
                }
            }

            var spellKeys = (request.Spells ?? new()).Select(sp => sp.Key).ToList();
            string? unknownSpell;
            try
            {
                unknownSpell = spellKeys.Count == 0 ? null : characterSheetSql.FirstUnknownSpell(spellKeys);
            }
            catch (Exception ex)
            {
                DbSettings.LogFailure(ex);
                response.Message = "Couldn't create the character";
                return StatusCode(StatusCodes.Status500InternalServerError, response);
            }
            if (unknownSpell != null)
            {
                response.Message = $"\"{unknownSpell}\" isn't a spell in the rules. Update the app and try again.";
                return BadRequest(response);
            }

            var characterId = characterBuildSql.CreateCharacter(request);
            if (characterId == 0)
            {
                response.Message = "Couldn't create the character";
                return StatusCode(StatusCodes.Status500InternalServerError, response);
            }
            response.Success = true;
            response.PlayerId = characterId;
            response.Message = "Character created";

            var code = request.RoomCode?.Trim() ?? "";
            if (code.Length > 0)
            {
                var services = new PlayerServices();
                var joined = services.ValidateRoomCode(code)
                    ? services.AddPlayerToCampaign(new PlayerToCampaignRequest { UserId = request.UserId, CharacterId = characterId, RoomCode = code, UpdateTime = request.UpdateTime })
                    : (campaignId: 0, campaignName: "");
                if (joined.campaignId != 0)
                {
                    response.JoinedCampaign = true;
                    response.CampaignId = joined.campaignId;
                    response.CampaignName = joined.campaignName;
                    response.Message = $"Character created and joined {joined.campaignName}";
                }
                else
                {
                    response.Message = "Character created, but that campaign code didn't work. You can join from the character's page.";
                }
            }
            return Ok(response);
        }

        /// <summary>The choices a character was made with. The owner, or the GM of the campaign it has joined, can read them.</summary>
        [HttpGet("GetCharacterBuild/{userId}/{characterId}")]
        public async Task<ActionResult<GetCharacterBuildResponse>> GetCharacterBuild(int userId, int characterId)
        {
            var response = new GetCharacterBuildResponse();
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
            try
            {
                response.Build = characterBuildSql.GetBuild(characterId);
            }
            catch
            {
                response.Message = "Couldn't read the character's choices";
                return StatusCode(StatusCodes.Status500InternalServerError, response);
            }
            response.Success = true;
            response.Exists = response.Build != null;
            response.Message = response.Exists ? "Build retrieved" : "This character was made without the creation wizard";
            return Ok(response);
        }

        /// <summary>The character's owner, or the DM of the campaign it has joined, can read its sheet.</summary>
        [HttpGet("GetCharacterSheet/{userId}/{characterId}")]
        public async Task<ActionResult<GetCharacterSheetResponse>> GetCharacterSheet(int userId, int characterId)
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
            if (response.Sheet != null) characterSheetSql.AddLevelInfo(response.Sheet);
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
    
        /// <summary>Spends or gets back spell slots at one spell level (#135). The character's owner or its GM can.</summary>
        [HttpPost("SetSpellSlotsUsed")]
        public async Task<ActionResult<PlayerBaseResponse>> SetSpellSlotsUsed(SetSpellSlotsUsedRequest request)
        {
            var response = new PlayerBaseResponse();
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            if (!claimValidator.validateClaimUser(request.UserId, token, authSql))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            if (request.Level < 1 || request.Level > 9 || request.Used < 0 || request.Used > 9)
            {
                response.Message = "Spell levels go from 1 to 9, and slots spent from 0 to 9";
                return BadRequest(response);
            }
            if (!accessSql.OwnsCharacter(request.UserId, request.CharacterId) && !accessSql.IsDmOfCharacter(request.UserId, request.CharacterId))
            {
                response.Message = "You can only change your own characters or characters in your campaign";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }

            var error = characterSheetSql.SetSpellSlotsUsed(request);
            response.Success = error == null;
            response.Message = error ?? "Spell slots saved";
            return response.Success ? Ok(response) : BadRequest(response);
        }

        /// <summary>Replaces a character's spells (#136). The character's owner or its GM can.</summary>
        [HttpPost("SetCharacterSpells")]
        public async Task<ActionResult<PlayerBaseResponse>> SetCharacterSpells(SetCharacterSpellsRequest request)
        {
            var response = new PlayerBaseResponse();
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            if (!claimValidator.validateClaimUser(request.UserId, token, authSql))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            var spells = request.Spells ?? new();
            if (spells.Count > 100 || spells.Any(s => string.IsNullOrWhiteSpace(s?.Key) || s.Key.Length > 80))
            {
                response.Message = "Up to 100 spells, each with a key";
                return BadRequest(response);
            }
            if (spells.Select(s => s.Key).Distinct().Count() != spells.Count)
            {
                response.Message = "A spell is listed twice";
                return BadRequest(response);
            }
            if (!accessSql.OwnsCharacter(request.UserId, request.CharacterId) && !accessSql.IsDmOfCharacter(request.UserId, request.CharacterId))
            {
                response.Message = "You can only change your own characters or characters in your campaign";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }

            request.Spells = spells;
            var error = characterSheetSql.SetCharacterSpells(request);
            response.Success = error == null;
            response.Message = error ?? "Spells saved";
            return response.Success ? Ok(response) : BadRequest(response);
        }

        /// <summary>Takes the level the GM awarded: hit points, and an Ability Score Improvement where the level gives one. Owner only.</summary>
        [HttpPost("LevelUp")]
        public async Task<ActionResult<LevelUpResponse>> LevelUp(LevelUpRequest request)
        {
            var response = new LevelUpResponse();
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            if (!claimValidator.validateClaimUser(request.UserId, token, authSql))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            if (!accessSql.OwnsCharacter(request.UserId, request.CharacterId))
            {
                response.Message = "You can only level up your own characters";
                return StatusCode(StatusCodes.Status403Forbidden, response);
            }
            var sheet = characterSheetSql.GetSheet(request.CharacterId);
            if (sheet == null)
            {
                response.Message = "Couldn't read the character sheet";
                return StatusCode(StatusCodes.Status500InternalServerError, response);
            }
            characterSheetSql.AddLevelInfo(sheet);
            if (!sheet.LevelUpPending)
            {
                response.Message = "Your GM hasn't awarded a level yet";
                return BadRequest(response);
            }
            if (!sheet.Exists)
            {
                response.Message = "Fill in the character sheet first";
                return BadRequest(response);
            }
            var invalid = LevelUpRules.Apply(sheet, sheet.HitDie, request, out var result);
            if (invalid != null)
            {
                response.Message = invalid;
                return BadRequest(response);
            }

            // New spells join the character's spells, saved with the level.
            var newSpells = request.NewSpells ?? new();
            string? spellsJson = null;
            if (newSpells.Count > 0)
            {
                if (newSpells.Count > 20 || newSpells.Any(s => string.IsNullOrWhiteSpace(s?.Key) || s.Key.Length > 80))
                {
                    response.Message = "Up to 20 new spells, each with a key";
                    return BadRequest(response);
                }
                if (newSpells.Select(s => s.Key).Distinct().Count() != newSpells.Count)
                {
                    response.Message = "A spell is listed twice";
                    return BadRequest(response);
                }
                var have = (sheet.Spells ?? new()).Select(s => s.Key).ToHashSet();
                var already = newSpells.FirstOrDefault(s => have.Contains(s.Key));
                if (already != null)
                {
                    response.Message = $"You already have \"{already.Key}\"";
                    return BadRequest(response);
                }
                string? unknown;
                try { unknown = characterSheetSql.FirstUnknownSpell(newSpells.Select(s => s.Key).ToList()); }
                catch (Exception ex)
                {
                    DbSettings.LogFailure(ex);
                    response.Message = "Couldn't take the level";
                    return StatusCode(StatusCodes.Status500InternalServerError, response);
                }
                if (unknown != null)
                {
                    response.Message = $"\"{unknown}\" isn't a spell in the rules. Update the app and try again.";
                    return BadRequest(response);
                }
                spellsJson = System.Text.Json.JsonSerializer.Serialize(
                    (sheet.Spells ?? new()).Select(s => new { key = s.Key, prepared = s.Prepared })
                        .Concat(newSpells.Select(s => new { key = s.Key, prepared = s.Prepared })));
            }

            response.Success = characterSheetSql.SaveLevelUp(request.CharacterId, sheet.Level, result, request.UpdateTime, spellsJson);
            response.Message = response.Success ? $"Level {result.Level}" : "The sheet changed meanwhile. Open it again and retry.";
            response.Result = response.Success ? result : null;
            return response.Success ? Ok(response) : StatusCode(StatusCodes.Status409Conflict, response);
        }
}
}
