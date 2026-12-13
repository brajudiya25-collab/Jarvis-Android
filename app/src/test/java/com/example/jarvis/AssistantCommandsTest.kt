package com.example.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantCommandsTest {
    @Test
    fun wakeAndCompletionRepliesUseConfiguredNameAndLanguage() {
        assertEquals("Hello, Alex. I'm listening.", wakeGreeting("Alex", "en-IN"))
        assertEquals("Haan, Amit. Main sun raha hoon.", wakeGreeting("Amit", "hi-IN"))
        assertEquals("Done, Alex. The time is 9:00 AM.", commandCompletion("The time is 9:00 AM.", "Alex", "en-IN"))
        assertEquals("Ho gaya, Amit. Alarm set.", commandCompletion("Alarm set.", "Amit", "hi-IN"))
    }

    @Test
    fun timerCommandIsNotMistakenForTimeQuery() {
        assertEquals(
            AssistantAction.SetTimer(300),
            parseAssistantCommand("set a timer for 5 minutes").action,
        )
    }

    @Test
    fun hindiTimerAndAlarmCommandsAreParsed() {
        assertEquals(
            AssistantAction.SetTimer(300),
            parseAssistantCommand("5 मिनट का टाइमर लगाओ").action,
        )
        assertEquals(
            AssistantAction.SetAlarm(7, 0),
            parseAssistantCommand("अलार्म लगाओ 7 बजे").action,
        )
        assertEquals(
            AssistantAction.SetAlarm(7, 0),
            parseAssistantCommand("7 बजे का अलार्म लगाओ").action,
        )
    }

    @Test
    fun alarmConvertsTwelveHourTime() {
        assertEquals(
            AssistantAction.SetAlarm(0, 30),
            parseAssistantCommand("set an alarm for 12:30 AM").action,
        )
    }

    @Test
    fun callsAndMessagesRequireNumberAndOpenReviewableActions() {
        assertEquals(
            AssistantAction.DialNumber("+14155550123"),
            parseAssistantCommand("call +1 (415) 555-0123").action,
        )
        assertEquals(
            AssistantAction.ComposeSms("1234567890", "hello there"),
            parseAssistantCommand("text 1234567890 saying hello there").action,
        )
        assertTrue(parseAssistantCommand("call mom").reply!!.contains("phone number"))
    }

    @Test
    fun calculatorHonorsPrecedenceAndRejectsDivisionByZero() {
        assertEquals("The answer is 14.", parseAssistantCommand("calculate 2 + 3 * 4").reply)
        assertTrue(parseAssistantCommand("calculate 8 / 0").reply!!.contains("AI service"))
    }
}
