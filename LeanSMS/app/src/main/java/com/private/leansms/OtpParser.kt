package com.private.leansms

object OtpParser {
    private val keywordRegex = Regex(
        """\b(otp|code|verification|verify|pin|passcode|2fa|auth|login|security)\b""",
        RegexOption.IGNORE_CASE
    )
    private val digitsRegex = Regex("""\b(\d{4,8})\b""")

    fun extractOtp(body: String): String? {
        if (!keywordRegex.containsMatchIn(body)) return null
        return digitsRegex.find(body)?.groupValues?.get(1)
    }
}