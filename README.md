# KWhen

**KWhen** is a lightweight natural language processing (NLP) library for **Kotlin Multiplatform (KMP)** that detects, extracts, and normalizes date, time, duration, and recurring temporal expressions from English sentences into strongly typed models. Its only dependency is [kotlinx-datetime](https://github.com/Kotlin/kotlinx-datetime), whose types it returns.

[![GitHub Release](https://img.shields.io/github/v/release/pahina0/kwhen)](https://github.com/pahina0/kwhen/releases)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.pahinaa.kwhen/kwhen)](https://central.sonatype.com/artifact/io.github.pahinaa.kwhen/kwhen)
[![License](https://img.shields.io/github/license/pahina0/kwhen)](LICENSE)

---

## Supported Platforms

* **JVM**: Desktop, Server, Backend runtimes (Java 11+)
* **Android**: API 24+ (single release AAR)
* **Apple / iOS**: `iosArm64`, `iosSimulatorArm64`, `iosX64`
* **Linux**: `linuxX64`
* **Windows**: `mingwX64`

---

## Installation

Add the dependency to your `build.gradle.kts`:

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    implementation("io.github.pahinaa.kwhen:kwhen:<version>")
}
```

Or download artifacts directly from [Maven Central](https://repo1.maven.org/maven2/io/github/pahinaa/kwhen/kwhen/).

---

## Features

* **Specific & Relative Dates**: `"today"`, `"tomorrow"`, `"yesterday"`, `"tmrw"`, `"2moro"`, `"on July 4th"`, `"on 22nd May 2026"`, `"on the 3rd of March, 2027"`, `"09/25/2025"`, `"2027-01-05"`, `"in 2027"`, `"June 5 of next year"`.
* **European (`DD/MM/YYYY`) & US (`MM/DD/YYYY`) Formats**: Configurable day/month precedence via `useEuropeanDate`.
* **Times & Time-of-Day Disambiguation**: 12-hour and 24-hour clock formats (`"at 9am"`, `"at 3:15pm"`, `"at 9:00 a.m."`, `"at 14:30"`, `"at noon"`, `"midnight"`, `"in the morning"`, `"at 8am in the morning"`, `"at 7 in the evening"`).
* **Ranges & Intervals**:
  * Clock ranges: `"from 8am to 4pm"`, `"between 7pm and 11pm"`, overnight `"10pm to 2am"`.
  * Weekday intervals: `"from Monday to Friday"`, `"starting Monday until Friday"`.
  * Durations (natural & inverted): `"tomorrow at 3pm for 2 hours"`, `"for 3 days starting June 3rd"`.
* **Recurring Schedules**: `"daily at 9am"`, `"every other Tuesday"`, `"biweekly"`, `"every month on the 1st"`, `"every July 4th"`, `"every quarter year"`.
* **Relative Calculations**: `"in 45 mins"`, `"in 2 weeks"`, `"3 days from Monday"`, `"15 minutes after 4pm"`.
* **Spelled-Out Numbers**: Words like `"three hours"`, `"twenty-five minutes"`, `"half an hour"`, `"quarter of a day"`.
* **Distractor Resilience**: Filters non-temporal numbers (e.g. `"room 401"`, `"table for 2"`) and indefinite articles (`"a"` / `"an"`).

---

## Quick Start

Create one `TimeParser` and pass any text to `.parse()`. The parser is immutable and safe to share: relative words such as "tomorrow" are resolved against the moment of each call.

```kotlin
import ap.panini.kwhen.TimeParser

val tp = TimeParser()
val results = tp.parse("I will go to the gym tomorrow at 6pm")

println(results.first().start) // e.g. 2025-06-12T18:00 when run on 11 June 2025
```

---

## Configuration

Customize the time zone, time-of-day hours and date conventions with `ENConfig`:

```kotlin
import ap.panini.kwhen.TimeParser
import ap.panini.kwhen.configs.ENConfig
import kotlinx.datetime.TimeZoneContext

val config = ENConfig(
    // Hours used for vague periods
    morning = 9,
    afternoon = 15,
    evening = 18,
    night = 20,

    // Clock mode: false = 12-hour rollover heuristics, true = strict 24-hour mode
    use24 = false,

    // Interpret ambiguous numeric dates as DD/MM/YYYY (default is false: MM/DD/YYYY)
    useEuropeanDate = true,

    // Move dates and times that have already passed to their next occurrence (default is false)
    preferFuture = true,

    // Time zone results are expressed in (defaults to the system time zone)
    timeZone = TimeZoneContext.System.get("Europe/London"),
)

val parser = TimeParser(config)
val parsed = parser.parse("Conference runs on 05/08 at 14:00") // Interpreted as August 5th
```

### Past or future

A date without a year, or a time without a date, can be read as the current one or the next one. `preferFuture` chooses. For text parsed on 23 December 2026 at 12:00:

| Text | `preferFuture = false` (default) | `preferFuture = true` |
|---|---|---|
| `"in june"` | June 2026 | June 2027 |
| `"june 5"` | 5 June 2026 | 5 June 2027 |
| `"on the 3rd"` | 3 December 2026 | 3 January 2027 |
| `"wednesday at 7am"` (said on a Wednesday) | today at 07:00 | 30 December at 07:00 |
| `"at 7am"` | today at 07:00 | tomorrow at 07:00 |

Only what has already passed moves: `"in december"` stays in December 2026 either way. Relative words (`"yesterday"`, `"this morning"`) and dates with a year are never moved.

### Reference time

By default "now" comes from `Clock.System` on every call. To resolve against a different moment, pass it per call or give the parser your own `kotlin.time.Clock` (useful in tests):

```kotlin
import kotlin.time.Clock
import kotlin.time.Instant

val anchor = Instant.parse("2025-06-11T08:00:00Z")

parser.parse("see you tomorrow", now = anchor)

val fixed = object : Clock { override fun now() = anchor }
val testParser = TimeParser(config, clock = fixed)
```

---

## Parsed Output Model

Each expression found returns a `Parsed`:

```kotlin
// parsed on Wed 11 June 2025, 08:00 UTC
val match = parser.parse("Workshop on monday and wednesday from 9am to 5pm").first()

match.text            // "on monday and wednesday from 9am to 5pm"
match.range           // 9..47: input.substring(range) == text
match.occurrences     // earliest first, each with its own end:
                      //   Occurrence(start=2025-06-11T09:00, end=2025-06-11T17:00)
                      //   Occurrence(start=2025-06-16T09:00, end=2025-06-16T17:00)
match.start           // 2025-06-11T09:00: shortcut for occurrences.first().start
match.end             // 2025-06-11T17:00: shortcut for occurrences.first().end
match.specifiedStart  // [WEEK, HOUR, MINUTE]: fields written in the text (WEEK = a weekday was named)
match.specifiedEnd    // [HOUR, MINUTE]
match.recurrence      // null: this expression does not repeat
```

All date-times are `kotlinx.datetime.LocalDateTime` wall-clock values in the config's time zone. Fields not listed in `specifiedStart`/`specifiedEnd` were filled in from the reference time.

### Recurrence Example

```kotlin
val item = parser.parse("Sprint planning is every other Tuesday at 10am").first()

item.recurrence?.unit          // TimeUnit.WEEK
item.recurrence?.interval      // 2 (every 2 weeks)
item.recurrence?.dateTimeUnit  // DateTimeUnit.WEEK * 2, for kotlinx-datetime arithmetic:

// the moment two weeks after the first occurrence
val zone = parser.config.timeZone
val next = item.start.toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE)
    .plus(1, item.recurrence!!.dateTimeUnit, zone)
```

---

## Quality & Verification

KWhen is verified across platforms with comprehensive multiplatform test suites in `commonTest`:
* **Combinatorial Grammar Suite**: Evaluates over 2,200 valid English combinations of dates, times, prepositions, ranges, and distractors.
* **Metamorphic & Sweep Suite**: Verifies relational invariants across all 24 anchor hours, leap-year boundaries, month rollovers, Daylight Saving Time (DST) transitions, and casing/padding transformations.
* **Seeded Fuzz & Boundary Suite**: Fuzzes adversarial numeric, boundary, and Unicode text to ensure zero crashes and strict substring/range invariants.
