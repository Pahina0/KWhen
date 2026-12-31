# Changelog

All notable changes to KWhen are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/). While KWhen is below 1.0, a minor bump (0.x.0) may contain
breaking changes; a patch bump (0.x.y) never does.

## [Unreleased]

### Added

- Dates written year first: "2027-01-05" and "2027-1-5", in every date format setting. They used to be misread as an
  end time today. Dates that don't exist ("2027-02-30") give nothing.
- A year after "in": "in 2027" and "june 5 in 2027". On its own it keeps the current day and month, as "next year" does.
  Only 1900 to 2099 count, and not before a unit ("in 2000 hours").

### Fixed

- "june 5 of next year" and "june of next year" are one result instead of two.

## [0.2.2] - 2026-12-31

Fixes parsing in minified Android apps. If your app uses 0.2.0 or 0.2.1 and is minified with R8, update.

### Fixed

- Most expressions ("today", "on sunday", "jan 5 2027") gave no result in Android apps minified with R8. Compiled
  patterns were cached by class, and R8 merges the parser classes into one, so every parser used the first one's
  pattern. Patterns now have explicit keys, and no keep rules are needed. Affects 0.2.0 and 0.2.1; builds that aren't
  minified were fine.

## [0.2.1] - 2026-12-23

Adds an option to prefer future dates and fixes how ranges end. Kotlin code needs no changes, and anything compiled
against 0.2.0 keeps running. Java source that calls the `ENConfig` constructor has to pass the new last argument.

### Added

- `ENConfig(preferFuture = true)` moves a date or time that has already passed to its next occurrence. In December
  2026, "in june" is June 2027 instead of June 2026; "the 3rd" moves to next month, "monday at 7am" to next Monday
  and "7am" to tomorrow. Ranges and recurrences move with their start. Relative words ("yesterday", "this morning")
  and dates with a year stay as written. "the 31st" in a 30-day month is the next month's instead of no result.
  "friday the 13th" is the next date that is both, and "from the 3rd to the 31st" goes to the first month that has both days.
  "this week", "this month" and "this year" limit a move: "every day at 7am this week" begins tomorrow, if that is this week.
  It is off by default, so results don't change unless you turn it on. Also readable as `Config.preferFuture`.

### Fixed

- A recurring day that the current month lacks keeps its day when other words come first: "7am every 31st" and "monthly
  on the 31st" said in June start on 31 July, not 1 July.
- An end many months before its start moves all the way to it: "december 20 until the 5th" said in January ends on
  5 January of the next year, not eleven months before it starts.
- A clock end that falls after midnight stays with its start: "june 20 from 3pm to 3:30" said at 16:00 ends on 21 June,
  not 12 July.
- An end on a day that a month lacks skips that month: "from june 3 to the 31st" said in May ends on 31 July, not 30 June.
- A duration after a list applies to every start: in "wednesday and friday at 7am for 3 days" both last 3 days, and in
  "at 9am and 2pm for 1 hour" both last an hour. Before, all of them shared the end of the last one named.
- "the 3rd of this month" and "the 3rd of next month" are one result on that day, not "the 3rd" and "next month"
  separately. "the 31st of this month" said in June gives no result.
- "morning", "afternoon", "evening", "night" and "tonight" start on the hour: "tomorrow morning" said at 10:17 is 09:00,
  not 09:17. `specifiedStart` still has only `HOUR`. With `preferFuture`, "in the morning" said at 09:17 is therefore
  tomorrow's.

## [0.2.0] - 2026-12-23

This release reworks the public API and breaks source and binary compatibility with 0.1.x.
See [Migrating from 0.1.x](#migrating-from-01x) below.

### Added

- `TimeParser(config, clock)` accepts a `kotlin.time.Clock`, and `parse(input, now = clock.now())` accepts the
  reference moment per call.
- `Parsed.occurrences`: a list of `Occurrence(start, end)`, earliest first, where each start has its own end.
  `Parsed.start` and `Parsed.end` are shortcuts for the first occurrence.
- `Parsed.recurrence`: a `Recurrence(unit, interval)`, with `dateTimeUnit` (e.g. `DateTimeUnit.WEEK * 2`) for
  kotlinx-datetime arithmetic.
- `Config.timeZone` is now public.
- The public API is checked against a dump in `kwhen/api/` (Kotlin ABI validation), so later releases cannot
  change it by accident.

### Changed

- **Breaking:** relative words ("tomorrow", "in 2 hours", "next Monday") are resolved against the moment of each
  `parse` call. Before, they were resolved against the moment the `ENConfig` was created, so a long-lived parser
  drifted.
- **Breaking:** `Parsed` fields are renamed and regrouped:

  | 0.1.x | 0.2.0 |
  |---|---|
  | `startTime: List<LocalDateTime>` | `occurrences.map { it.start }`, or `start` for the first |
  | `endTime: LocalDateTime?` | `occurrences[i].end`, or `end` for the first |
  | `tagsTimeStart` | `specifiedStart` |
  | `tagsTimeEnd` | `specifiedEnd` |
  | `repeatTag` | `recurrence?.unit` |
  | `repeatOften` | `recurrence?.interval` |

- **Breaking:** `Parsed`, `ENConfig`, `Occurrence` and `Recurrence` are plain classes, not data classes, so
  `copy()` and `componentN()` are gone. `equals`, `hashCode` and `toString` still compare and print every field.
  Result classes have internal constructors.
- **Breaking:** `ENConfig` parameters are now ordered `morning, afternoon, evening, night` (was
  `evening, morning, afternoon, night`). Code that passed them by position now sets different hours without a
  compile error: pass them by name.
- **Breaking:** `Parsed.text` and `Parsed.range` no longer include the whitespace around the match
  (`"on monday at 5pm"`, not `" on monday at 5pm"`). `input.substring(range) == text` still holds.
- **Breaking:** occurrences are sorted earliest first, and duplicate start times are removed. The old `startTime`
  list was not sorted.
- **Breaking:** KWhen now depends on kotlinx-datetime 0.9.1 (was 0.8.0), which reaches your project through KWhen's
  `api` dependency. 0.9 turns `LocalDateTime.dayOfMonth` and `monthNumber` into errors: use `day` and `month.number`.
- **Breaking:** on Android only a single release variant is published. Debug builds of your app use it too.
- Built with Kotlin 2.5.0, Android Gradle Plugin 9.5.3 and Gradle 9.9.4. The Android library uses the
  `com.android.kotlin.multiplatform.library` plugin, with `minSdk` 24 and `compileSdk` 37.
- `kotlin.time.Instant` and `Clock` are stable, so no `@OptIn(ExperimentalTime::class)` is needed.
- A bare-hour end is the first such time after the start: "from 1 to 11" said in the morning is 13:00 to 23:00,
  and "from 2 to 1" just after midnight is 02:00 to 13:00 (before: 11:00 or 01:00 the next day).
- "noon" and "midnight" are exact: their minute is 0, not the reference minute, and `specifiedStart` includes
  `MINUTE`.
- A space no longer separates hours from minutes: "5 10pm" is not 5:10pm, so "january 5 10pm" is the 5th at
  22:00. Use a colon ("5:10pm").

### Removed

- **Breaking:** `ENConfig.relativeTo` and `Config.relativeTo`. Pass `now` to `parse`, or a `Clock` to `TimeParser`.
- **Breaking:** `ap.panini.kwhen.DayOfWeek`. KWhen uses `kotlinx.datetime.DayOfWeek`.
- **Breaking:** internals that were public by accident: `Controller`, `Config.instance()`, `Partials`, and
  `TimeUnit.partial` / `TimeUnit.unPartial`.

### Fixed

- Ranges with several starts ended at the wrong time. In "monday and wednesday from 9am to 5pm", the single
  `endTime` was 5pm on one day, before at least one of the starts. Each occurrence now ends on its own day,
  overnight ranges ("10pm to 2am") end the next day, and a weekday end ("until Friday") moves to the next such day
  after each start.
- A clock range on a weekday ended on the wrong date. On a Wednesday, "on tuesday from 9am to 5pm" started next
  Tuesday but ended that Wednesday at 17:00. The end now moves with the start, so it ends Tuesday at 17:00, and
  "on friday from 10pm to 2am" ends early Saturday. This also fixes recurring ranges such as
  "every tuesday from 9am to 5pm".
- Dates that don't exist are rejected instead of rolling into the next month: "feb 30", "31 june",
  "04/31/2025" and "feb 29 2025" give no result (before: 2 March, 1 July, 1 May, 1 March). "the 31st" in a
  30-day month gives no result unless a month comes with it ("july the 31st") or it recurs ("every 31st").
- Hour 0 is midnight: "at 0" and "00:30" no longer resolve to noon and 12:30. "12:15" said just after midnight
  is 00:15.
- An end no longer comes before its start. "until 3" said at 20:30 ends at 03:00 the next day, "until morning"
  said at noon ends the next morning, "until jan" said in June ends next January, and a clock end or duration
  follows a date that moves the start ("to 11pm on july 4th", "from 3pm to 5pm tomorrow"). Ends that name their
  year are kept as written.
- Overlapping readings of ambiguous text are deduplicated: "5 may 6 may 7 may 8 may" gives one result, not 13,
  and parse time no longer doubles with each overlapping date (24 of them took minutes; now milliseconds).
  Partly overlapping alternatives ("2 jul 4th" as "2 jul" or "jul 4th") are still returned.
- A rejected match no longer hides the text after it: "12/06 11:33 AM" now keeps its time.
- A year after a month no longer swallows the hour of a clock time: "the 1st of july 10:13 a.m." is not 2010.
- "until friday" no longer takes its time of day from a time in the next sentence.
- Patterns are compiled once per config instead of again for every match, which makes parsing much faster on
  Kotlin/Native (iOS, Linux, Windows).

### Migrating from 0.1.x

**Reference time**

```kotlin
// 0.1.x
val parser = TimeParser(ENConfig(relativeTo = epochMillis))
parser.parse("tomorrow at 5pm")

// 0.2.0
val parser = TimeParser(ENConfig())
parser.parse("tomorrow at 5pm", now = Instant.fromEpochMilliseconds(epochMillis))

// or fix the clock, e.g. in tests
val parser = TimeParser(ENConfig(), clock = object : Clock {
    override fun now() = Instant.fromEpochMilliseconds(epochMillis)
})
```

`TimeParser()` with no arguments now always resolves against the current time, so a parser can be created
once and shared.

**Reading a result**

```kotlin
// 0.1.x
val p = parser.parse("every other tuesday from 9am to 5pm").first()
p.startTime.first()   // LocalDateTime
p.endTime             // LocalDateTime?
p.tagsTimeStart       // Set<TimeUnit>
p.repeatTag           // TimeUnit.WEEK
p.repeatOften         // 2

// 0.2.0
p.start               // LocalDateTime: the first occurrence
p.end                 // LocalDateTime?
p.specifiedStart      // Set<TimeUnit>
p.recurrence?.unit    // TimeUnit.WEEK
p.recurrence?.interval // 2

for (o in p.occurrences) println("${o.start} to ${o.end}")
```

**Configuration**

```kotlin
// 0.1.x: positional arguments meant evening, morning, afternoon, night
ENConfig(19, 8)

// 0.2.0: always use names
ENConfig(evening = 19, morning = 8)
```

**Weekdays and dates**

Replace `ap.panini.kwhen.DayOfWeek` with `kotlinx.datetime.DayOfWeek`, and `dayOfMonth` / `monthNumber` with
`day` / `month.number`.

## [0.1.4] - 2026-10-24

### Fixed

- Regex look-behinds are bounded, so parsing no longer crashes on Android, whose ICU regex engine rejects
  unbounded look-behinds. A test now checks every parser and merger pattern.

## [0.1.3] - 2026-10-24

### Added

- `useEuropeanDate` config for `DD/MM/YYYY` and `DD/MM` dates (`ENConfig(useEuropeanDate = true)`).
- Duration ranges in both word orders (`tomorrow at 3pm for 2 hours`, `for 3 days from June 3rd`).
- Weekday ranges (`from Monday to Friday`, `starting Monday until Friday`).
- Clock times merged with a vague time of day (`at 8am in the morning`, `at 7 in the evening`).
- Written numbers from 11 to 60 (`twenty-five minutes`, `forty-five seconds`).
- Standalone `this` and `starting` prefixes (`this Saturday`, `starting 5pm`).
- kotlinx-datetime is exported as an `api` dependency, so you don't need to add it yourself.

### Fixed

- `TimeUnit.DAY.partial` used 60 instead of 24 hours (`half a day` is now 12 hours).
- The missing `nd` ordinal suffix (`22nd May`).
- Numeric months are limited to 1..12, and hyphenated numbers (`10 - 12`) are no longer parsed as dates.
- 12h/24h validation: `>12pm` is rejected, `00:30` is accepted, and dotted `a.m.` / `p.m.` are kept.
- Distractor numbers (`room 401`, `table for 2`) and articles (`a` / `an`) no longer corrupt nearby matches.
- Month and year rollovers for `tomorrow` and `yesterday` across month ends and leap years.
- Day arithmetic uses calendar days, so times no longer drift by an hour across DST changes.
- Unicode lowercasing no longer shifts ranges, and very large numbers no longer overflow.
- `second` is told apart as a time unit or an ordinal.
- Sorting of overlapping matches.

### Changed

- Kotlin 2.4.21, kotlinx-datetime 0.8.0, AGP 8.13.2, Dokka 2.2.0, maven-publish 0.37.0.
- More than 5,000 new tests: combinatorial grammar, metamorphic property sweeps and seeded fuzzing.

## [0.1.2] - 2026-08-31

### Fixed

- More edge cases, with tests.

## [0.1.1] - 2025-09-13

### Fixed

- Android support ([#7](https://github.com/Pahina0/KWhen/pull/7)).

### Changed

- Uses the Kotlin standard library's `kotlin.time` types.

## [0.1.0] - 2025-06-24

### Added

- Relative times and time zones ([#5](https://github.com/Pahina0/KWhen/pull/5)).
- Weekday lists with a time, such as `every mon, tues, thurs at 6`.

[Unreleased]: https://github.com/Pahina0/KWhen/compare/v0.2.2...HEAD
[0.2.2]: https://github.com/Pahina0/KWhen/compare/v0.2.1...v0.2.2
[0.2.1]: https://github.com/Pahina0/KWhen/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/Pahina0/KWhen/compare/v0.1.4...v0.2.0
[0.1.4]: https://github.com/Pahina0/KWhen/compare/v0.1.3...v0.1.4
[0.1.3]: https://github.com/Pahina0/KWhen/compare/v0.1.2...v0.1.3
[0.1.2]: https://github.com/Pahina0/KWhen/compare/v0.1.1...v0.1.2
[0.1.1]: https://github.com/Pahina0/KWhen/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/Pahina0/KWhen/compare/v0.0.5...v0.1.0
