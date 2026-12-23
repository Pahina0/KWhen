package ap.panini.kwhen.en

import ap.panini.kwhen.TimeParser
import ap.panini.kwhen.TimeUnit
import ap.panini.kwhen.testing.Stages
import ap.panini.kwhen.testing.assertNone
import ap.panini.kwhen.testing.en
import ap.panini.kwhen.testing.fixedClock
import ap.panini.kwhen.testing.parserAt
import ap.panini.kwhen.util.copy
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.time.measureTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

/** Whole sentences, as people write them. */
@OptIn(ExperimentalTime::class)
class SentenceTest : ENTestBase() {

    @Test
    fun testProcessSentence() {
        parserAt(anchor, en(use24 = true)).parse("Go to Vermont 30 minutes after 6").let {
            assertEquals("30 minutes after 6", it[0].text)
            assertEquals(
                dateTime.startTime.run { copy(hour = 6, minute = 30) },
                it[0].start
            )
        }
        parserFinal.parse("Jul 9 is going to be crazy").let {
            assertEquals(1, it.size)
            assertEquals("Jul 9", it[0].text)
            assertEquals(1, it[0].occurrences.size)
            assertEquals(
                dateTime.startTime.run { copy(monthNumber = 7, dayOfMonth = 9) },
                it[0].start
            )
            assertEquals(setOf(TimeUnit.MONTH, TimeUnit.DAY), it[0].specifiedStart)
        }

        parserFinal.parse("Today I will go swim").let {
            assertEquals("Today", it[0].text)
            assertEquals(setOf(TimeUnit.DAY), it[0].specifiedStart)
        }

        parserFinal.parse("At 9 there is special food").let {
            assertEquals("At 9", it[0].text)
            assertContains(it[0].specifiedStart, TimeUnit.HOUR)
            assertContains(it[0].specifiedStart, TimeUnit.MINUTE)
        }


        parserFinal.parse("There is an event in 24 hrs").let {
            assertEquals("in 24 hrs", it[0].text)
            assertEquals(setOf(TimeUnit.HOUR), it[0].specifiedStart)
        }

        // 31 February doesn't exist: no date, and "31st" isn't read on its own either
        parserFinal.assertNone("on feb 31st 2025")

        parserFinal.parse("Im going to swim at 9:18").let {
            assertEquals("at 9:18", it[0].text)
            assertContains(it[0].specifiedStart, TimeUnit.HOUR)
            assertContains(it[0].specifiedStart, TimeUnit.MINUTE)
            assertEquals(18, it[0].start.minute)
        }
    }

    @Test
    fun testRealisticConversationalSentences() {
        // 1. Scheduling call tomorrow afternoon
        parserFinal.parse("Can we schedule a call tomorrow at 2:30pm?").let {
            assertEquals(1, it.size)
            assertEquals("tomorrow at 2:30pm", it[0].text)
            assertEquals(14, it[0].start.hour)
            assertEquals(30, it[0].start.minute)
            assertEquals(
                dateTime.startTime.date.plus(1, DateTimeUnit.DAY),
                it[0].start.date
            )
            assertContains(it[0].specifiedStart, TimeUnit.HOUR)
            assertContains(it[0].specifiedStart, TimeUnit.MINUTE)
        }

        // 2. Lunch on Friday at noon
        parserFinal.parse("Let's grab lunch on Friday at noon").let {
            assertEquals(1, it.size)
            assertEquals("on Friday at noon", it[0].text)
            assertEquals(12, it[0].start.hour)
            assertEquals(DayOfWeek.FRIDAY, it[0].start.dayOfWeek)
        }

        // 3. Repeating team sync every Monday at 10am
        parserFinal.parse("Team sync every Monday at 10am in the main room").let {
            assertEquals(1, it.size)
            assertEquals("every Monday at 10am", it[0].text)
            assertEquals(10, it[0].start.hour)
            assertEquals(0, it[0].start.minute)
            assertEquals(1, it[0].recurrence?.interval)
            assertEquals(TimeUnit.WEEK, it[0].recurrence?.unit)
            assertEquals(DayOfWeek.MONDAY, it[0].start.dayOfWeek)
        }

        // 4. Recurring meeting every other Tuesday at 3:15pm
        parserFinal.parse("Sprint planning is every other Tuesday at 3:15pm").let {
            assertEquals(1, it.size)
            assertEquals("every other Tuesday at 3:15pm", it[0].text)
            assertEquals(15, it[0].start.hour)
            assertEquals(15, it[0].start.minute)
            assertEquals(2, it[0].recurrence?.interval)
            assertEquals(TimeUnit.WEEK, it[0].recurrence?.unit)
            assertEquals(DayOfWeek.TUESDAY, it[0].start.dayOfWeek)
        }

        // 5. Taxes reminder
        parserFinal.parse("Reminder to submit the taxes by April 15th").let {
            assertEquals(1, it.size)
            assertEquals("April 15th", it[0].text)
            assertEquals(4, it[0].start.month.number)
            assertEquals(15, it[0].start.day)
        }

        // 6. Deadline tomorrow night at 11:59pm
        parserFinal.parse("Project deadline is tomorrow night at 11:59pm").let {
            assertEquals(1, it.size)
            assertEquals(23, it[0].start.hour)
            assertEquals(59, it[0].start.minute)
        }

        // 7. Text chat shorthand: free tn at 8pm
        parserFinal.parse("Hey are you free tn at 8pm?").let {
            assertEquals(1, it.size)
            assertEquals("tn at 8pm", it[0].text)
            assertEquals(20, it[0].start.hour)
            assertEquals(0, it[0].start.minute)
        }

        // 8. Text chat shorthand: 2moro morning at 9am
        parserFinal.parse("Let's meet up 2moro morning at 9am").let {
            assertEquals(1, it.size)
            assertEquals(9, it[0].start.hour)
            assertEquals(0, it[0].start.minute)
        }

        // 9. Quick relative interval: in 45 mins
        parserFinal.parse("Heading to the gym in 45 mins").let {
            assertEquals(1, it.size)
            assertEquals("in 45 mins", it[0].text)
            assertEquals(setOf(TimeUnit.MINUTE), it[0].specifiedStart)
        }

        // 10. Flight departure next Friday at 6:45pm
        parserFinal.parse("Flight departs next Friday at 6:45pm").let {
            assertEquals(1, it.size)
            assertEquals(18, it[0].start.hour)
            assertEquals(45, it[0].start.minute)
            assertEquals(DayOfWeek.FRIDAY, it[0].start.dayOfWeek)
        }

        // 11. Doctor appointment date with time
        parserFinal.parse("Doctor appointment on 09/25 at 10:30am").let {
            assertEquals(1, it.size)
            assertEquals(9, it[0].start.month.number)
            assertEquals(25, it[0].start.day)
            assertEquals(10, it[0].start.hour)
            assertEquals(30, it[0].start.minute)
        }

        // 12. Party range on Saturday
        parserFinal.parse("Birthday party this Saturday from 7pm to 11pm").let {
            assertEquals(1, it.size)
            assertEquals(19, it[0].start.hour)
            assertEquals(23, it[0].end!!.hour)
            assertEquals(DayOfWeek.SATURDAY, it[0].start.dayOfWeek)
        }

        // 13. Daily standup
        parserFinal.parse("Standup daily at 9:00am").let {
            assertEquals(1, it.size)
            assertEquals(9, it[0].start.hour)
            assertEquals(0, it[0].start.minute)
            assertEquals(1, it[0].recurrence?.interval)
            assertEquals(TimeUnit.DAY, it[0].recurrence?.unit)
        }

        // 14. Pay bill every month on the 1st
        parserFinal.parse("Pay electricity bill every month on the 1st").let {
            assertEquals(1, it.size)
            assertEquals(1, it[0].start.day)
            assertEquals(1, it[0].recurrence?.interval)
            assertEquals(TimeUnit.MONTH, it[0].recurrence?.unit)
        }

        // 15. Hospital follow-up in 2 weeks
        parserFinal.parse("Hospital follow-up in 2 weeks").let {
            assertEquals(1, it.size)
            assertEquals("in 2 weeks", it[0].text)
            assertEquals(setOf(TimeUnit.WEEK), it[0].specifiedStart)
        }

        // 16. Multi-day date range
        parserFinal.parse("The conference runs from 10/12 to 10/15").let {
            assertEquals(1, it.size)
            assertEquals(10, it[0].start.month.number)
            assertEquals(12, it[0].start.day)
            assertEquals(10, it[0].end!!.month.number)
            assertEquals(15, it[0].end!!.day)
        }
    }
}
