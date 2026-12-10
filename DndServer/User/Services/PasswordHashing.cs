using System.Buffers.Binary;
using System.Security.Cryptography;

namespace DndServer.User.Services
{
    /// <summary>
    /// Password hashing (#253). New passwords use PBKDF2-HMAC-SHA256 with a 16-byte random salt. The stored hash is
    /// [format byte 1][iterations, 4 bytes big-endian][32-byte derived key], so the iteration count can be raised later
    /// without breaking existing hashes. Accounts created before #253 have a 64-byte HMAC-SHA512 hash (the salt was the
    /// HMAC key); those still verify, and the caller replaces them with a PBKDF2 hash on the next successful sign-in.
    /// </summary>
    public class PasswordHashing
    {
        /// <summary>OWASP's recommended minimum for PBKDF2-HMAC-SHA256.</summary>
        public const int Iterations = 600_000;
        private const byte FormatPbkdf2Sha256 = 1;
        private const int SaltBytes = 16;
        private const int KeyBytes = 32;
        private const int HeaderBytes = 5;
        private const int LegacyHashBytes = 64;

        public void CreatePasswordHash(string password, out byte[] passwordHash, out byte[] passwordSalt)
        {
            passwordSalt = RandomNumberGenerator.GetBytes(SaltBytes);
            var key = Rfc2898DeriveBytes.Pbkdf2(password, passwordSalt, Iterations, HashAlgorithmName.SHA256, KeyBytes);
            passwordHash = new byte[HeaderBytes + KeyBytes];
            passwordHash[0] = FormatPbkdf2Sha256;
            BinaryPrimitives.WriteInt32BigEndian(passwordHash.AsSpan(1, 4), Iterations);
            key.CopyTo(passwordHash, HeaderBytes);
        }

        public bool VerifyPasswordHash(string password, byte[]? passwordHash, byte[]? passwordSalt)
        {
            if (password == null || passwordHash == null || passwordSalt == null) return false;

            if (passwordHash.Length == HeaderBytes + KeyBytes && passwordHash[0] == FormatPbkdf2Sha256)
            {
                var iterations = BinaryPrimitives.ReadInt32BigEndian(passwordHash.AsSpan(1, 4));
                if (iterations <= 0) return false;
                var key = Rfc2898DeriveBytes.Pbkdf2(password, passwordSalt, iterations, HashAlgorithmName.SHA256, KeyBytes);
                return CryptographicOperations.FixedTimeEquals(key, passwordHash.AsSpan(HeaderBytes));
            }

            if (passwordHash.Length == LegacyHashBytes)
            {
                using var hmac = new HMACSHA512(passwordSalt);
                var computed = hmac.ComputeHash(System.Text.Encoding.UTF8.GetBytes(password));
                return CryptographicOperations.FixedTimeEquals(computed, passwordHash);
            }

            return false;
        }

        /// <summary>
        /// True when a hash that just verified should be replaced: an old HMAC-SHA512 hash, or PBKDF2 with fewer
        /// iterations than <see cref="Iterations"/>.
        /// </summary>
        public bool NeedsRehash(byte[] passwordHash) =>
            passwordHash.Length != HeaderBytes + KeyBytes
            || passwordHash[0] != FormatPbkdf2Sha256
            || BinaryPrimitives.ReadInt32BigEndian(passwordHash.AsSpan(1, 4)) < Iterations;
    }
}
