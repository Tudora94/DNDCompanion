using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using DndServer.User.Models;
using DndServer.User.Services;
using DndServer.Dal;
using DndServer.Campaign.Models;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.RateLimiting;

namespace DndServer.Controllers
{


    [Route("api/[controller]")]
    [ApiController]
    public class AuthController : ControllerBase

    {
        ClaimValidator claimValidator = new ClaimValidator();
        private readonly IConfiguration _configuration;

        public AuthController(IConfiguration configuration)
        {
            _configuration = configuration;
        }

        AuthSql authentication = new AuthSql();
        PasswordHashing passwordHashing = new PasswordHashing();


        [HttpPost("Register")]
        [EnableRateLimiting(AuthRateLimit.Policy)]
        public async Task<ActionResult<string>> Register(RegistrationModel request)
        {
            UserModel user = new UserModel();
            RegistrationResponseModel responseModel = new RegistrationResponseModel();

            // Blank, padded or odd usernames are refused before anything is written (#248).
            string username = RegistrationRules.NormalizeUsername(request.username);
            string email = (request.email ?? string.Empty).Trim();
            var problem = RegistrationRules.Problem(username, email, request.password);
            if (problem != null)
            {
                responseModel.success = false;
                responseModel.message = problem;
                return Ok(responseModel);
            }

            passwordHashing.CreatePasswordHash(request.password, out byte[] passwordHash, out byte[] passwordSalt);

            user.firstName = request.firstName ?? string.Empty;
            user.UserName = username;
            user.PasswordHash = passwordHash;
            user.PaswordSalt = passwordSalt;

            if (!authentication.CheckUser(user.UserName))
            {
                responseModel.success = false;
                responseModel.message = "UserName already in use";
                return Ok(responseModel);
            }
            if (!authentication.CheckEmail(email))
            {
                responseModel.success = false;
                responseModel.message = "Email already in use";
                return Ok(responseModel);
            }

            if (authentication.AddUser(user) && authentication.AddEmail(user, email))
            {
                responseModel.success = true;
                responseModel.message = "User Registered Successfully";
                return Ok(responseModel);
            }
            else
            {
                responseModel.success = false;
                responseModel.message = "User was not added";
                return BadRequest(responseModel);
            }


        }

        [HttpPost("Login")]
        [EnableRateLimiting(AuthRateLimit.Policy)]
        public async Task<ActionResult<TokenModel>> Login(UserLoginModel login) //return TokenModel
        {
            TokenModel token = new TokenModel();
            TokenGenerator tokenGenerator = new TokenGenerator();
            UserModel user = new UserModel();
            // Usernames are stored trimmed (#248); a blank one never matches an account.
            string username = RegistrationRules.NormalizeUsername(login.UserName);
            if (username.Length == 0)
            {
                token.Message = "Invalid Login Credentials";
                return Ok(token);
            }
            authentication.LoginUser(username, user);

            if (user.UserName == "")
            {
                token.Message = "Invalid Login Credentials";
                return Ok(token);
            }
            if (!passwordHashing.VerifyPasswordHash(login.Password, user.PasswordHash, user.PaswordSalt))
            {
                token.Message = "Invalid Login Credentials";
                return Ok(token);
            }
            // Move an old HMAC-SHA512 hash to PBKDF2 now that we have the password (#253).
            if (passwordHashing.NeedsRehash(user.PasswordHash))
            {
                passwordHashing.CreatePasswordHash(login.Password, out byte[] newHash, out byte[] newSalt);
                authentication.UpdatePasswordHash(user.Id, newHash, newSalt);
            }

            var privateKey = _configuration.GetSection("AppSettings:Token").Value;
            string tokenString = tokenGenerator.CreateAccessToken(user, privateKey);
            token.Token = tokenString;
            token.Message = "Login successful";
            token.Success = true;
            token.User = user.Id;

            return Ok(token);
        }

        [HttpGet("validateToken/{userId}")]
        [Authorize]

        public async Task<ActionResult<BaseResponse>> validateToken(int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var claimAccepted = claimValidator.validateClaimUser(userId, token, authentication);

            var response = new BaseResponse();

            if (claimAccepted)
            {
                response.Success = true;
                response.Message = "token validated";
                return Ok(response);
            }
            else
            {
                response.Success = false;
                response.Message = "token invalid";
                return BadRequest(response);

            }
        }

        /// <summary>
        /// Permanently deletes the signed-in user's account and their data. The token must belong to userId.
        /// </summary>
        [HttpDelete("DeleteAccount/{userId}")]
        [Authorize]
        public async Task<ActionResult<BaseResponse>> DeleteAccount(int userId)
        {
            var token = HttpContext.Request.Headers["Authorization"].ToString().Replace("Bearer ", "");
            var response = new BaseResponse();

            if (!claimValidator.validateClaimUser(userId, token, authentication))
            {
                response.Success = false;
                response.Message = "Invalid User";
                return BadRequest(response);
            }

            if (authentication.DeleteUser(userId))
            {
                response.Success = true;
                response.Message = "Account deleted";
                return Ok(response);
            }

            response.Success = false;
            response.Message = "Account could not be deleted";
            return StatusCode(StatusCodes.Status500InternalServerError, response);
        }
    }
}
