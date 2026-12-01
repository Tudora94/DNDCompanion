using DndServer.Dal;
using System.Security.Claims;

namespace DndServer.User.Services
{
    public static class CurrentUser
    {
        /// <summary>
        /// Resolves the id of the user who signed the request. The token has already been validated by the
        /// JWT bearer middleware, so its name claim can be trusted. Returns 0 if the user can't be found.
        /// </summary>
        public static int GetUserId(ClaimsPrincipal principal, AccessSql accessSql)
        {
            var username = principal.FindFirst(ClaimTypes.Name)?.Value;
            if (string.IsNullOrEmpty(username))
            {
                return 0;
            }
            return accessSql.GetUserIdFromName(username);
        }
    }
}
