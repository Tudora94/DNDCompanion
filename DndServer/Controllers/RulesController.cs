using DndServer.Dal;
using DndServer.Rules.Models;
using DndServer.User.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using System.Text.RegularExpressions;

namespace DndServer.Controllers
{
    /// <summary>
    /// Rules content (SRD 5.2.1 and, later, homebrew). Any signed-in user can read it.
    /// GetRules is what the character creation wizard needs; the reference kinds (monsters, spells, conditions,
    /// equipment, magic items, class level tables, #204) come from GetKind, Search and GetEntry instead. The app caches
    /// downloads and passes the revision it has, so it only downloads them again when they change.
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

        static readonly Regex KindPattern = new Regex("^[a-z][a-z-]{0,29}$");
        static readonly Regex KeyPattern = new Regex("^[a-z0-9][a-z0-9-]{0,99}$");

        bool ValidUser(int userId) =>
            claimValidator.validateClaimUser(userId, HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", ""), authSql);

        static bool ValidVersion(string rulesVersion) => !string.IsNullOrWhiteSpace(rulesVersion) && rulesVersion.Length <= 20;

        /// <summary>Every entry of one kind (e.g. "monster"), unless the caller already has this revision of it.</summary>
        [HttpGet("GetKind/{userId}/{rulesVersion}/{kind}")]
        public async Task<ActionResult<GetRulesKindResponse>> GetKind([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] string rulesVersion,
            [System.Web.Http.FromUri] string kind, [FromQuery] string? revision = null)
        {
            var response = new GetRulesKindResponse { RulesVersion = rulesVersion, Kind = kind };
            if (!ValidUser(userId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            if (!ValidVersion(rulesVersion) || !KindPattern.IsMatch(kind ?? ""))
            {
                response.Message = "Unknown rules";
                return NotFound(response);
            }

            var current = rulesSql.GetRevision(rulesVersion, kind);
            if (current == null)
            {
                response.Message = "Couldn't read the rules";
                return StatusCode(StatusCodes.Status500InternalServerError, response);
            }
            if (current == "")
            {
                response.Message = "Unknown rules";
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

            var entries = rulesSql.GetEntries(rulesVersion, kind);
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

        /// <summary>
        /// Entries of one kind whose name contains q (any case), at most limit (default 50, up to 200), as key, name,
        /// source and a one-line summary. For spells, spellClass ("wizard") and spellLevel (0-9) narrow the list.
        /// </summary>
        [HttpGet("Search/{userId}/{rulesVersion}/{kind}")]
        public async Task<ActionResult<SearchRulesResponse>> Search([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] string rulesVersion,
            [System.Web.Http.FromUri] string kind, [FromQuery] string? q = null, [FromQuery] string? spellClass = null,
            [FromQuery] int? spellLevel = null, [FromQuery] int limit = 50)
        {
            var response = new SearchRulesResponse();
            if (!ValidUser(userId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            if (!ValidVersion(rulesVersion) || !KindPattern.IsMatch(kind ?? ""))
            {
                response.Message = "Unknown rules";
                return NotFound(response);
            }
            var query = (q ?? "").Trim();
            if (query.Length > 50 || (spellClass != null && !KindPattern.IsMatch(spellClass)) || spellLevel is < 0 or > 9
                || limit < 1 || limit > RulesSql.MaxSearchResults)
            {
                response.Message = "Invalid search";
                return BadRequest(response);
            }

            var results = rulesSql.Search(rulesVersion, kind!, query, spellClass, spellLevel, limit);
            if (results == null)
            {
                response.Message = "Couldn't read the rules";
                return StatusCode(StatusCodes.Status500InternalServerError, response);
            }
            response.Results = results;
            response.Success = true;
            response.Message = results.Count == 0 ? "Nothing matches" : "Results retrieved";
            return Ok(response);
        }

        /// <summary>One entry with its details, e.g. kind "monster", key "goblin-warrior".</summary>
        [HttpGet("GetEntry/{userId}/{rulesVersion}/{kind}/{key}")]
        public async Task<ActionResult<GetRulesEntryResponse>> GetEntry([System.Web.Http.FromUri] int userId, [System.Web.Http.FromUri] string rulesVersion,
            [System.Web.Http.FromUri] string kind, [System.Web.Http.FromUri] string key)
        {
            var response = new GetRulesEntryResponse();
            if (!ValidUser(userId))
            {
                response.Message = "Invalid user";
                return BadRequest(response);
            }
            if (!ValidVersion(rulesVersion) || !KindPattern.IsMatch(kind ?? "") || !KeyPattern.IsMatch(key ?? ""))
            {
                response.Message = "Not found";
                return NotFound(response);
            }

            var entry = rulesSql.GetEntry(rulesVersion, kind!, key!, out bool failed);
            if (failed)
            {
                response.Message = "Couldn't read the rules";
                return StatusCode(StatusCodes.Status500InternalServerError, response);
            }
            if (entry == null)
            {
                response.Message = "Not found";
                return NotFound(response);
            }
            response.Entry = entry;
            response.Success = true;
            response.Message = "Entry retrieved";
            return Ok(response);
        }
    }
}
