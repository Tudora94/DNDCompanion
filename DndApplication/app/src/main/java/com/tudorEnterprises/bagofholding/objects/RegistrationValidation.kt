package com.tudorEnterprises.bagofholding.objects

/**
 * The create-account form's rules (#248). They match the server's RegistrationRules.cs, which is the real guard;
 * checking here lets people fix the form before it's sent.
 */
object RegistrationValidation {
    const val USERNAME_MIN_LENGTH = 3
    const val USERNAME_MAX_LENGTH = 32

    // ASCII only, like the server: the username column is varchar, and look-alike letters from other
    // alphabets would let one account pass for another.
    private val usernamePattern = Regex("^[A-Za-z0-9_.-]+$")

    /** Usernames are sent, stored and signed in without surrounding spaces. */
    fun normalizeUsername(username: String): String = username.trim()

    /** A message for the first problem with the form, or null if it can be sent. */
    fun problem(username: String, email: String, password: String, confirmPassword: String): String? {
        val name = normalizeUsername(username)
        return when {
            name.isEmpty() -> "Choose a username."
            name.length !in USERNAME_MIN_LENGTH..USERNAME_MAX_LENGTH ->
                "Usernames are $USERNAME_MIN_LENGTH to $USERNAME_MAX_LENGTH characters long."
            !usernamePattern.matches(name) -> "Usernames can only use letters, numbers, dots, dashes and underscores."
            email.isBlank() -> "Enter your email address."
            password.isBlank() -> "Choose a password."
            password != confirmPassword -> "Passwords do not match"
            else -> null
        }
    }
}
