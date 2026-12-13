package com.example.jarvis

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal sealed interface AssistantAction {
    data class OpenUrl(val url: String, val label: String) : AssistantAction
    data class SearchWeb(val query: String) : AssistantAction
    data class OpenApp(val name: String) : AssistantAction
    data class SetAlarm(val hour: Int, val minute: Int) : AssistantAction
    data class SetTimer(val seconds: Int) : AssistantAction
    data class DialNumber(val number: String) : AssistantAction
    data class ComposeSms(val number: String, val message: String) : AssistantAction
    data class Navigate(val destination: String) : AssistantAction
    data class CreateEvent(val title: String) : AssistantAction
    data object OpenCamera : AssistantAction
    data object OpenSettings : AssistantAction
    data object OpenCalculator : AssistantAction
}

private fun normalizeDigits(value: String): String = buildString(value.length) {
    value.forEach { character ->
        append(
            when (character) {
                in '०'..'९' -> '0' + (character - '०')
                else -> character
            },
        )
    }
}

internal data class ParsedCommand(
    val reply: String? = null,
    val action: AssistantAction? = null,
)

internal fun wakeGreeting(name: String, languageTag: String): String =
    if (languageTag == "hi-IN") "Haan, $name. Main sun raha hoon."
    else "Hello, $name. I'm listening."

internal fun commandCompletion(reply: String, name: String, languageTag: String): String =
    if (languageTag == "hi-IN") "Ho gaya, $name. $reply"
    else "Done, $name. $reply"

internal fun parseAssistantCommand(rawCommand: String): ParsedCommand {
    val command = rawCommand.trim()
    val normalized = normalizeDigits(command.lowercase(Locale.ROOT))

    fun action(action: AssistantAction) = ParsedCommand(action = action)

    if (normalized.isEmpty()) return ParsedCommand()

    if (Regex("""\btime\b""").containsMatchIn(normalized) || normalized.contains("samay") ||
        normalized.contains("समय") || normalized.contains("kitne baje") || normalized.contains("कितने बजे")
    ) {
        return ParsedCommand(
            reply = "The time is ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())}.",
        )
    }

    if (normalized.contains("date") || normalized.contains("tareekh") || normalized.contains("तारीख") ||
        normalized.contains("today") || normalized.contains("आज")
    ) {
        return ParsedCommand(
            reply = "Today is ${SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())}.",
        )
    }

    if (normalized in setOf("hello", "hi", "hey", "namaste", "नमस्ते", "नमस्कार") ||
        normalized.startsWith("hello ") || normalized.startsWith("hi ") || normalized.startsWith("hey ")
    ) {
        return ParsedCommand(reply = "Hello! I'm Jarvis, ready to help.")
    }

    if (normalized == "help" || normalized == "commands" || normalized.contains("what can you do") ||
        normalized.contains("kya kar") || normalized.contains("मदद")
    ) {
        return ParsedCommand(
            reply = "Try: time, date, calculate 12 * 4, set an alarm for 7:30 AM, timer for 5 minutes, " +
                "call 1234567890, text 1234567890 saying hello, directions to Delhi, weather in Mumbai, " +
                "open camera, open settings, or open an app by name. Calls and messages open for your confirmation.",
        )
    }

    parseAlarm(normalized)?.let { return action(it) }
    parseTimer(normalized)?.let { return action(it) }

    val smsMatch = Regex(
        """^(?:text|sms|message)\s+(?:to\s+)?(\+?[\d][\d -]{4,})\s+(?:saying|that|:)\s+(.+)$""",
    ).matchEntire(command)
    if (smsMatch != null) {
        val number = smsMatch.groupValues[1].filter { it.isDigit() || it == '+' }
        val message = smsMatch.groupValues[2].trim()
        if (number.count(Char::isDigit) >= 5 && message.isNotEmpty()) {
            return action(AssistantAction.ComposeSms(number, message))
        }
    }

    val dialMatch = Regex("""^(?:call|dial)\s+(\+?[\d][\d ()-]{4,})$""").matchEntire(command)
    if (dialMatch != null) {
        val number = dialMatch.groupValues[1].filter { it.isDigit() || it == '+' }
        if (number.count(Char::isDigit) >= 5) return action(AssistantAction.DialNumber(number))
    }
    if (normalized.startsWith("call ") || normalized.startsWith("dial ")) {
        return ParsedCommand(reply = "Say \"call\" followed by a phone number. I'll open the dialer without placing the call.")
    }
    if (normalized.startsWith("text ") || normalized.startsWith("sms ") || normalized.startsWith("message ")) {
        return ParsedCommand(reply = "Give a phone number and message, for example: text 1234567890 saying hello.")
    }

    matchRemainder(normalized, listOf("directions to ", "navigate to ", "take me to ", "map to ", "रास्ता बताओ "))?.let {
        return action(AssistantAction.Navigate(it))
    }

    val weatherLocation = matchRemainder(normalized, listOf("weather in ", "weather for ", "मौसम ")) 
    if (weatherLocation != null) {
        return action(AssistantAction.SearchWeb("weather in $weatherLocation"))
    }
    if (normalized == "weather" || normalized == "मौसम") {
        return action(AssistantAction.SearchWeb("weather"))
    }

    matchRemainder(normalized, listOf("search for ", "search ", "find ", "google ", "खोजो "))?.let {
        return if (it.isBlank()) ParsedCommand(reply = "What would you like me to search for?")
        else action(AssistantAction.SearchWeb(it))
    }

    if (normalized.startsWith("open youtube") || normalized.contains("youtube kholo") ||
        normalized.contains("यूट्यूब खोल")
    ) {
        return action(AssistantAction.OpenUrl("https://www.youtube.com", "YouTube"))
    }
    if (normalized.startsWith("open google") || normalized.contains("google kholo") ||
        normalized.contains("गूगल खोल")
    ) {
        return action(AssistantAction.OpenUrl("https://www.google.com", "Google"))
    }
    if (normalized.contains("open camera") || normalized.contains("camera kholo") ||
        normalized.contains("कैमरा खोल")
    ) {
        return action(AssistantAction.OpenCamera)
    }
    if (normalized.contains("open settings") || normalized.contains("settings kholo") ||
        normalized.contains("सेटिंग खोल")
    ) {
        return action(AssistantAction.OpenSettings)
    }
    if (normalized.contains("open calculator") || normalized.contains("calculator kholo") ||
        normalized.contains("कैलकुलेटर खोल")
    ) {
        return action(AssistantAction.OpenCalculator)
    }

    val expression = normalized
        .removePrefix("calculate ")
        .removePrefix("compute ")
        .removePrefix("what is ")
        .removePrefix("what's ")
        .replace("×", "*")
        .replace("÷", "/")
        .replace('x', '*')
        .trim()
    if (expression != normalized || expression.any(Char::isDigit)) {
        evaluateExpression(expression)?.let { return ParsedCommand(reply = "The answer is $it.") }
    }

    if (normalized.startsWith("add event ") || normalized.startsWith("calendar event ") ||
        normalized.startsWith("remind me to ")
    ) {
        val title = when {
            normalized.startsWith("add event ") -> command.drop(10).trim()
            normalized.startsWith("calendar event ") -> command.drop(15).trim()
            else -> command.drop(13).trim()
        }
        if (title.isNotBlank()) return action(AssistantAction.CreateEvent(title))
    }

    val appName = matchRemainder(normalized, listOf("open app ", "launch app ", "open ", "खोलो "))
    if (appName != null && appName.isNotBlank()) {
        return action(AssistantAction.OpenApp(appName))
    }

    return ParsedCommand(
        reply = "I don't have an AI service connected, so I can't answer that freely yet. " +
            "I can help with device actions and common commands. Say \"help\" to see examples.",
    )
}

private fun parseAlarm(normalized: String): AssistantAction.SetAlarm? {
    val englishMatch = Regex(
        """^(?:set(?: an)? alarm(?: for)?|wake me up at|alarm at)\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?$""",
    ).matchEntire(normalized)
    val hindiMatch = Regex(
        """^(?:(?:अलार्म|alarm)\s*(?:लगाओ|जगाओ|सेट करो)?\s*)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?(?:\s*बजे)?(?:\s*(?:का\s*)?(?:अलार्म|alarm)(?:\s*(?:लगाओ|जगाओ|सेट करो))?)?$""",
    ).matchEntire(normalized)?.takeIf {
        normalized.contains("अलार्म") || normalized.contains("alarm") || normalized.contains("जगाओ")
    }
    val match = englishMatch ?: hindiMatch ?: return null
    var hour = match.groupValues[1].toIntOrNull() ?: return null
    val minute = match.groupValues[2].ifEmpty { "0" }.toIntOrNull() ?: return null
    val meridiem = match.groupValues[3]
    if (minute !in 0..59) return null
    if (meridiem.isNotEmpty()) {
        if (hour !in 1..12) return null
        if (meridiem == "am" && hour == 12) hour = 0
        if (meridiem == "pm" && hour != 12) hour += 12
    } else if (hour !in 0..23) {
        return null
    }
    return AssistantAction.SetAlarm(hour, minute)
}

private fun parseTimer(normalized: String): AssistantAction.SetTimer? {
    val translated = normalized
        .replace("टाइमर", "timer")
        .replace("मिनट", "minutes")
        .replace("सेकंड", "seconds")
        .replace("घंटे", "hours")
        .replace("घंटा", "hours")
        .replace("लगाओ", "")
        .replace("सेट करो", "")
        .replace("शुरू करो", "")
        .replace("के लिए", "for")
        .replace(" का ", " ")
        .trim()
    val match = Regex(
        """^(?:set\s+)?(?:a\s+)?timer(?:\s+for)?\s+(\d{1,4})\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)$""",
    ).matchEntire(translated) ?: Regex(
        """^(\d{1,4})\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)\s+timer$""",
    ).matchEntire(translated) ?: return null
    val amount = match.groupValues[1].toIntOrNull() ?: return null
    val unit = match.groupValues[2]
    val multiplier = when {
        unit.startsWith("h") -> 3600
        unit.startsWith("m") -> 60
        else -> 1
    }
    val seconds = amount.toLong() * multiplier
    if (seconds !in 1..86400) return null
    return AssistantAction.SetTimer(seconds.toInt())
}

private fun matchRemainder(command: String, prefixes: List<String>): String? {
    val prefix = prefixes.firstOrNull(command::startsWith) ?: return null
    return command.removePrefix(prefix).trim()
}

private fun evaluateExpression(expression: String): String? {
    if (expression.isBlank() || expression.length > 100 || !expression.all {
            it.isDigit() || it in ".+-*/() "
        }
    ) {
        return null
    }
    return try {
        val result = ArithmeticParser(expression).parse()
        if (!result.isFinite()) null
        else if (result == result.toLong().toDouble()) result.toLong().toString()
        else "%.6f".format(Locale.ROOT, result).trimEnd('0').trimEnd('.')
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: ArithmeticException) {
        null
    }
}

private class ArithmeticParser(private val source: String) {
    private var position = 0

    fun parse(): Double {
        val result = expression()
        skipSpaces()
        require(position == source.length)
        return result
    }

    private fun expression(): Double {
        var value = term()
        while (true) {
            skipSpaces()
            value = when {
                take('+') -> value + term()
                take('-') -> value - term()
                else -> return value
            }
        }
    }

    private fun term(): Double {
        var value = factor()
        while (true) {
            skipSpaces()
            value = when {
                take('*') -> value * factor()
                take('/') -> {
                    val divisor = factor()
                    require(divisor != 0.0) { "Division by zero" }
                    value / divisor
                }
                else -> return value
            }
        }
    }

    private fun factor(): Double {
        skipSpaces()
        if (take('+')) return factor()
        if (take('-')) return -factor()
        if (take('(')) {
            val value = expression()
            skipSpaces()
            require(take(')'))
            return value
        }
        val start = position
        while (position < source.length && (source[position].isDigit() || source[position] == '.')) {
            position++
        }
        require(position > start)
        return source.substring(start, position).toDouble()
    }

    private fun take(character: Char): Boolean {
        if (position < source.length && source[position] == character) {
            position++
            return true
        }
        return false
    }

    private fun skipSpaces() {
        while (position < source.length && source[position].isWhitespace()) position++
    }
}
