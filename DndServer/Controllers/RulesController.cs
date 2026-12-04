using DndServer.Dal;
using DndServer.Rules.Models;
using DndServer.User.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace DndServer.Controllers
{
    /// <summary>
    /// Rules content (SRD 5.2.1 and, later, homebrew) for the character creation wizard. Any signed-in user can read
    /// it. The app caches it and passes the revision it has, so it only downloads the rules when they change.
    /// </summary>
    [Route("api/[controller]")]
    [ApiController]
    [Authorize]
    public class RulesController : ControllerBase
    {
        AuthSql authSql = new AuthSql();
        ClaimValidator claimValidator = new ClaimValidator();
        RulesSql rulesSql = new RulesSql();

        /// <summary>The default rules version the app uses (SRD 5.2.1, the 2024 rules).</summary>
        public const string DefaultRulesVersion = "srd-5.2.1";

        [HttpGet("GetRules/{userId}/{rulesVersion}")]
        public async Task<ActionResult<GetRulesResponse>> GetRules([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] string rulesVersion,
            [FromQuery] string? revision = null)
        {
            var response = new GetRulesResponse { RulesVersion = rulesVersion };
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            if (!claimValidator.validateClaimUser(userId, token, authSql))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            if (string.IsNullOrWhiteSpace(rulesVersion) || rulesVersion.Length > 20)
            {
                response.Message = "Unknown rules version";
                return NotFound(response);
            }

            var current = rulesSql.GetRevision(rulesVersion);
            if (current == null)
            {
                response.Message = "Couldn't read the rules";
                return StatusCode(StatusCodes.Status500InternalServerError, response);
            }
            if (current == "")
            {
                response.Message = "Unknown rules version";
                return NotFound(response);
            }

            response.Revision = current;
            if (revision == current)
            {
                response.Success = true;
                response.UpToDate = true;
                response.Message = "Rules up to date";
                return Ok(response);
            }

            var entries = rulesSql.GetEntries(rulesVersion);
            if (entries == null)
            {
                response.Message = "Couldn't read the rules";
                return StatusCode(StatusCodes.Status500InternalServerError, response);
            }
            response.Entries = entries;
            response.Success = true;
            response.Message = "Rules retrieved";
            return Ok(response);
        }
    }
}
