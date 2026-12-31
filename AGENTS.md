# AGENTS.md — Developer & AI Agent Guide for KWhen

Welcome to **KWhen**. This document serves as the authoritative, in-depth architectural and operational guide for autonomous agents, AI coding assistants, and human contributors working within this repository.

---

## 1. Project Overview & Mission

**KWhen** is a natural language processing (NLP) library written for **Kotlin Multiplatform (KMP)** that detects, extracts, and normalizes date, time, and recurring temporal expressions from raw textual strings into strongly typed data models (`Parsed`).

### Core Capabilities
* **Single Moment Parsing**: Specific dates, times, relative terms (e.g., `"today"`, `"yesterday"`, `"tomorrow"`, `"in the afternoon"`, `"at 4pm"`, `"midnight"`, `"3:15am"`).
* **Ranges & Intervals**: Expressions with start and end boundaries (e.g., `"from 8am to 4pm"`, `"starting Monday until Friday"`, `"for 3 days"`).
* **Recurring Expressions**: Periodic schedules and frequencies (e.g., `"every other Tuesday"`, `"daily"`, `"biweekly"`, `"every July 4th"`).
* **Relative Calculations**: Relative expressions resolve against the moment of each `parse` call (an injectable `kotlin.time.Clock`, or an explicit `now`), in an explicit time zone (`TimeZoneContext.System.get(...)`).
* **Configurable Ambiguity Resolution**: Configurable hour thresholds for ambiguous timeframes (`morning`, `afternoon`, `evening`, `night`, 12-hour vs 24-hour mode).

### Platform Targets & Compatibility
Configured via Kotlin Multiplatform in [`kwhen/build.gradle.kts`](file:///Users/pahina/Documents/kwhen/kwhen/build.gradle.kts):
* **JVM**: Desktop, Server, Backend runtimes.
* **Android**: Single-variant library via `com.android.kotlin.multiplatform.library`, `minSdk = 24`, `compileSdk = 37`.
* **iOS / Apple**: `iosX64`, `iosArm64`, `iosSimulatorArm64`.
* **Linux**: `linuxX64`.
* **Windows**: `mingwX64`.

> [!IMPORTANT]
> **Strict KMP Constraint**: Never import `java.time.*`, `java.util.*`, `java.text.*`, or any platform-specific date/time APIs into `commonMain`. All temporal operations must use `kotlinx.datetime` and `kotlin.time`.

---

## 2. Architecture & Processing Pipeline

KWhen processes text through an extensible, 3-stage pipeline orchestrated by a `Controller`:

```mermaid
flowchart TD
    A["Raw Input String"] --> B["Controller.parse()"]
    B --> B1["Execute Parsers (Regex Matching)"]
    B1 --> B2["Construct raw DateTime tokens"]
    B2 --> B3["mergeRange (overlap & index deduplication)"]
    
    B3 --> C["Controller.merge()"]
    C --> C1["Iterative Merger Execution"]
    C1 --> C2["Prefix, Between, & Suffix Merging (ENBegin, ENEnd, ENRepeat, etc.)"]
    C2 --> C3["Semantic DateTime arithmetic & tag accumulation"]
    
    C3 --> D["Controller.finalize()"]
    D --> D1["Filter unmerged low-priority tokens"]
    D1 --> D2["Resolve DayOfWeek to actual LocalDateTime"]
    D2 --> D3["Propagate tags and calculate repeat periods"]
    D3 --> E["List&lt;Parsed&gt; (Final Result)"]
```

### Stage 1: Token Parsing (`Controller.parse`)
* Converts the input string to lowercase.
* Executes each configured [`Parser`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/Parser.kt) sequentially against the string.
* Parsers match regex patterns and emit raw [`DateTime`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/DateTime.kt) tokens containing:
  * Matched text and range (`IntRange`).
  * Relative or absolute initial `startTime` / `endTime`.
  * Category tags (`tagsTimeStart`, `tagsTimeEnd`, `tagsDayOfWeek`).
  * General numeric values and units (`generalNumber`, `generalTimeTag`) for unassociated digits or units.
  * Score points for disambiguation.
* Tokens are sorted by precedence (`points`, start index, length) and overlapping matches are filtered via `mergeRange()`.

### Stage 2: Token Merging (`Controller.merge`)
* Mergers inherit from [`Merger`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/Merger.kt) or [`MergerWhitespaceTrimmed`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/mergers/MergerWhitespaceTrimmed.kt).
* Iterates through all tokens using a sliding window looking at `left`, `right`, and text between them (`prefix`, `between`).
* Three merge strategies (`BetweenMergeOption`):
  * `NO_MERGE`: Leaves boundaries as-is.
  * `FULL_MERGE`: Merges both left and right tokens and updates the list recursively (e.g., combining a date with an adjacent time).
  * `PREFIX_MERGE`: Absorbs connector words into the left token range.
* Special semantic mergers:
  * `MergerGeneralTags`: Combines standalone quantities (e.g., `"3"`) with units (e.g., `"hours"`).
  * `ENBegin`: Processes preposition prefixes (`"starting from"`, `"at"`, `"on"`, `"next"`).
  * `ENOfMonth`: Puts a day into a relative month (`"the 3rd"` + `"of"` + `"next month"`), or a date into a year (`"june 5"` + `"of"` + `"next year"`).
  * `ENEnd`: Handles range bounds (`"to"`, `"until"`, `"ends"`, `"for"`).
  * `ENRepeat`: Resolves recurrence indicators (`"every"`, `"every other"`).
  * `MergerConsecutive`: Unifies consecutive non-conflicting temporal markers (e.g., `"tomorrow"` + `"at 5pm"`).
  * `ENList`: Handles conjunctions in lists (`"and"`, `","`, `"&"`).

### Stage 3: Finalization (`Controller.finalize`)
* Drops orphaned numeric tokens that have no time units, tags, or recurrence markers (`points == 0` or empty tags).
* Maps relative days of the week (`tagsDayOfWeek`) forward to the nearest corresponding date from reference time.
* Normalizes recurring interval calculations (`TimeUnit.unPartial(...)`).
* With `config.preferFuture`, moves starts that have passed to their next occurrence (`ParsedDraft.preferringFuture`). Tokens whose date is relative to now must set `DateTime.pinned` so that they stay put. "this week/month/year" sets `DateTime.within` instead: the start may move, but not out of that unit.
* Assembles `ParsedDraft`s and converts them to the immutable public [`Parsed`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/Parsed.kt) models and sorts them by text position.

---

## 3. Core Data Structures & Models

### Public API

| Class | Location | Description |
|---|---|---|
| [`TimeParser`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/TimeParser.kt) | `ap.panini.kwhen` | Main entry point. `TimeParser(config, clock)`; `.parse(input, now = clock.now()): List<Parsed>`. Immutable and thread-safe. |
| [`Parsed`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/Parsed.kt) | `ap.panini.kwhen` | One extracted expression: `text`, `range`, `occurrences`, `start`/`end` (first occurrence), `specifiedStart`, `specifiedEnd`, `recurrence`. |
| [`Occurrence`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/Occurrence.kt) | `ap.panini.kwhen` | One concrete span: `start: LocalDateTime`, `end: LocalDateTime?`. Occurrences are sorted earliest first. |
| [`Recurrence`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/Recurrence.kt) | `ap.panini.kwhen` | Repetition: `unit: TimeUnit`, `interval: Int`, `dateTimeUnit` for kotlinx-datetime arithmetic. |
| [`Config`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/configs/Config.kt) | `ap.panini.kwhen.configs` | Sealed base config holding `timeZone` and `preferFuture`. Internally carries the per-call reference time (`withReference`) and creates the `Controller` (`instance()`). |
| [`ENConfig`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/configs/ENConfig.kt) | `ap.panini.kwhen.configs` | English settings: `morning = 9`, `afternoon = 15`, `evening = 18`, `night = 20`, `use24 = false`, `useEuropeanDate = false`, `timeZone`, `preferFuture = false` (move what has passed to its next occurrence). A plain class, not a data class. |
| [`TimeUnit`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/Tag.kt) | `ap.panini.kwhen` | Enum: `SECOND`, `MINUTE`, `HOUR`, `DAY`, `WEEK`, `MONTH`, `YEAR`. Used for specified fields (`WEEK` = a weekday was named) and recurrence units. |

Result and config classes have internal constructors (except `ENConfig`) and hand-written `equals`/`hashCode`/`toString`, so adding a field is not a binary break. Weekdays use `kotlinx.datetime.DayOfWeek`.

### Internal Components

| Class | Location | Role |
|---|---|---|
| [`DateTime`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/DateTime.kt) | `ap.panini.kwhen` | Internal mutable representation with scoring, tag sets, and `.merge()` logic. Implements `Comparable<DateTime>`. |
| [`ParsedDraft`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/ParsedDraft.kt) | `ap.panini.kwhen.common` | The finalizer's output (one shared end time); `toParsed()` builds the public `Parsed`, giving each start its own end. |
| [`Controller`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/Controller.kt) | `ap.panini.kwhen.common` | Abstract pipeline driver holding `parsers` and `mergers`. |
| [`ENController`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/en/ENController.kt) | `ap.panini.kwhen.en` | English controller registering all English parsers and mergers in prioritized order. |
| [`ParserByWord`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/parsers/ParserByWord.kt) | `ap.panini.kwhen.common.parsers` | Base parser adding regex word boundaries `\b(?:...)\b`. |
| [`ParserGenericNumbers`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/parsers/ParserGenericNumbers.kt) | `ap.panini.kwhen.common.parsers` | Matches raw digits (`\d+`) with 0 points. |
| [`MergerWhitespaceTrimmed`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/mergers/MergerWhitespaceTrimmed.kt) | `ap.panini.kwhen.common.mergers` | Base merger wrapping prefix and between regexes with boundary and whitespace tolerance. |
| [`Util.kt`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/util/Util.kt) | `ap.panini.kwhen.util` | Time manipulation utilities (`LocalDateTime.copy`, `mergeTime`, `getDateTimeWithGeneral`, `getRepeatTime`). |

---

## 4. Codebase Directory Structure

```text
kwhen/
├── .github/
│   └── workflows/
│       ├── gradle.yml             # CI build & multiplatform test verification matrix
│       └── deploy.yml             # Release deployment workflow to Maven Central
├── gradle/
│   ├── libs.versions.toml         # Version catalog (Kotlin 2.5.0, AGP 9.5.3, datetime 0.9.1)
│   └── wrapper/                   # Gradle 9.9.4 wrapper binaries
├── kwhen/                         # Core library module
│   ├── build.gradle.kts           # Multiplatform targets, dependencies, dokka, publishing
│   ├── api/                       # Checked-in public ABI dumps (updateKotlinAbi / checkKotlinAbi)
│   └── src/
│       ├── commonMain/kotlin/ap/panini/kwhen/
│       │   ├── TimeParser.kt      # Main public API
│       │   ├── Parsed.kt          # Public result model
│       │   ├── Occurrence.kt      # Public: one start/end span
│       │   ├── Recurrence.kt      # Public: unit + interval
│       │   ├── Tag.kt             # TimeUnit (public), Partials (internal)
│       │   ├── DateTime.kt        # Internal working model & merge arithmetic
│       │   ├── configs/
│       │   │   ├── Config.kt      # Base configuration abstraction
│       │   │   └── ENConfig.kt    # English language config
│       │   ├── common/            # Locale-agnostic base abstractions
│       │   │   ├── Controller.kt  # Pipeline orchestrator (parse, merge, finalize)
│       │   │   ├── Parser.kt      # Abstract parser interface
│       │   │   ├── Merger.kt      # Abstract merger interface
│       │   │   ├── parsers/       # ParserByWord, ParserGenericNumbers, ParserIsoDate
│       │   │   └── mergers/       # MergerGeneralTags, MergerConsecutive, MergerList, etc.
│       │   ├── en/                # English-specific implementations
│       │   │   ├── Constants.kt   # English dictionaries (months, weekdays, amounts, ordinals)
│       │   │   ├── ENController.kt# English pipeline wiring
│       │   │   ├── parsers/       # ENBasicDate, ENBasicTime, ENDayOfWeek, ENMonthDayYear, ...
│       │   │   └── mergers/       # ENBegin, ENOfMonth, ENEnd, ENRepeat, ENList
│       │   └── util/
│       │       └── Util.kt        # LocalDateTime copy/merge/general math utilities
│       └── commonTest/kotlin/
│           ├── support/           # Shared helpers: fixed anchors, en(), parserAt(), Stages, assertion DSL,
│           │                      #   invariant checker, FailureCollector, input generators
│           ├── en/                # Feature tests by area (BasicDate, ClockTime, CalendarDate, Range, ...),
│           │                      #   FixedBugsTest (one test per fixed bug), ReferenceMomentTest
│           ├── property/          # Generative suites: oracle sweeps, round trips, metamorphic, fuzz, stages
│           ├── PatternKeyTest.kt     # Every parser and merger has its own pattern cache key
│           └── RegexBoundedLookbehindTest.kt
├── build.gradle.kts               # Root Gradle project configuration
├── settings.gradle.kts            # Project include & repo settings
└── gradle.properties              # Memory, caching, Dokka, and Android properties
```

---

## 5. Development & Verification Workflows

### Essential Gradle Commands

| Task | Command | Purpose | When to Use |
|---|---|---|---|
| **JVM Tests (Fast)** | `./gradlew jvmTest` | Compiles and executes tests on JVM in ~1 second. | **Primary inner loop**: Run after every code modification. |
| **All Platform Tests** | `./gradlew allTests` | Runs tests across all configured desktop/simulator targets. | Before opening a PR or finalizing larger changes. |
| **Android Unit Tests** | `./gradlew testAndroidHostTest` | Runs Android host-side (unit) tests. | Verifying Android-specific target behaviors. |
| **Linux Tests** | `./gradlew linuxX64Test` | Runs Native tests on Linux. | CI environment verification. |
| **iOS Tests** | `./gradlew iosSimulatorArm64Test` | Runs Native tests on macOS for iOS Simulator. | macOS environment verification. |
| **Full Build & Check** | `./gradlew check` | Runs all verification tasks and linting. | Comprehensive pre-flight check. |
| **Generate Docs** | `./gradlew dokkaGenerate` | Builds HTML API documentation via Dokka. | Verifying KDoc documentation changes. |

### Configuration Cache & Build Speed Tips
* The project has `org.gradle.configuration-cache=true` and `org.gradle.caching=true` enabled in `gradle.properties`.
* Tests run exceptionally fast on JVM. When testing regex tweaks or new parser rules, always lean on `./gradlew jvmTest`.

---

## 6. How to Extend KWhen

### Adding a New Parser (e.g. for English)
1. **Choose Base Class**:
   * For word-bounded tokens, extend [`ParserByWord(config)`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/parsers/ParserByWord.kt).
   * For numeric tokens, extend [`ParserGenericNumbers(config)`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/parsers/ParserGenericNumbers.kt).
   * Otherwise extend [`Parser(config)`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/Parser.kt).
2. **Define `matchPattern`**: Provide the Regex pattern. Use non-capturing groups `(?:...)` when grouping without capture.
   * Give it a unique `patternKey` (the class name as a string literal, never `this::class`): compiled patterns are cached under it, and R8 merges classes in minified apps. `PatternKeyTest` checks that keys differ.
3. **Implement `onMatch(match: MatchResult): DateTime?`**:
   * Obtain a base token with `config.getDateTime(...)`.
   * Set appropriate tags (`tagsTimeStart = setOf(TimeUnit.HOUR)` etc.).
   * Set points (default is 1; use 0 for words that must be merged to be meaningful, like `"a"` or bare digits).
   * Return `null` if the match is semantically invalid (e.g., hour >= 24, day > 31).
4. **Register in Controller**: Add your parser to `ENController.parsers` in [`kwhen/src/commonMain/kotlin/ap/panini/kwhen/en/ENController.kt`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/en/ENController.kt).
   > [!NOTE]
   > Parser ordering matters: more specific patterns (e.g., `ENMonthDayYear`, `ENDayMonthYear`) should generally precede more generic parsers (`ENGeneralAmount`, `ParserGenericNumbers`).

### Adding a New Merger
1. **Extend [`MergerWhitespaceTrimmed(config)`](file:///Users/pahina/Documents/kwhen/kwhen/src/commonMain/kotlin/ap/panini/kwhen/common/mergers/MergerWhitespaceTrimmed.kt)**.
2. Specify `prefixMatchPattern` and/or `betweenMatchPattern`.
   * Give it a unique `patternKey` (the class name as a string literal, never `this::class`): compiled patterns are cached under it, and R8 merges classes in minified apps. `PatternKeyTest` checks that keys differ.
3. Set `mergePrefixWithLeft` and `mergeRightWithLeft` (`FULL_MERGE`, `PREFIX_MERGE`, or `NO_MERGE`).
4. Implement `onMatch(left: DateTime?, right: DateTime?, prefix: MatchResult?, between: MatchResult?): DateTime?`.
   * Check nullability and operand validity.
   * Combine date components using `left.merge(right, config = config)` or `Util.mergeTime(...)`.
5. Register in `ENController.mergers`.

### Adding a New Language (Localization Architecture)
KWhen is explicitly structured for internationalization:
1. Create a `Config` subclass (e.g., `ESConfig.kt`, `FRConfig.kt` extending `Config`).
2. Create constants maps (months, weekdays, ordinals, amounts, units) in a language-specific package.
3. Create language-specific `Controller` (e.g., `ESController`), registering the respective parsers and mergers.
4. Pass `ESConfig()` into `TimeParser(config = ESConfig())`.

---

## 7. Critical Invariants & Rules for Agents

### 1. Zero Platform-Specific APIs
* **FORBIDDEN**: `java.time.*`, `java.util.Date`, `java.text.*`, `android.util.*`.
* **MANDATORY**: `kotlinx.datetime.*` (`LocalDateTime`, `LocalDate`, `TimeZone`, `Instant`), `kotlin.time.*` (`Duration`).

### 2. Timezone & Reference Anchors
* Never call `Clock.System.now()` directly inside parser or merger logic.
* Always access reference time via `config.now()` or `config.nowZeroed()`. `TimeParser.parse` sets it once per call with `config.withReference(now)`, so every parser and merger in one parse sees the same moment, and tests can pin it with a fixed `Clock`.

### 3. AM / PM & Hour Disambiguation Logic
* KWhen uses context to determine if a bare hour (e.g., `"at 5"`) refers to morning or evening:
  * If `config.use24` is true, numbers are taken verbatim.
  * If 12-hour clock, times earlier than current hour automatically advance (e.g., at 10 AM, `"at 3"` rolls over to 3 PM; at 4 PM, `"at 3"` rolls to 3 AM the next day).
* When modifying hour resolution, preserve these rollover heuristics unless explicitly addressing an hour-wrap bug.

### 4. Visibility Modifiers
* Internal types must stay internal: `DateTime`, `ParsedDraft`, `Controller`, `Parser`, `Merger`, `ENController`, and all parser/merger subclasses are `internal`.
* Only `TimeParser`, `Parsed`, `Occurrence`, `Recurrence`, `TimeUnit`, `Config` and `ENConfig` are public.
* The module uses `explicitApi()`, so every public declaration needs an explicit `public`.
* ABI validation is on. After an intentional API change, run `./gradlew updateKotlinAbi` and commit `kwhen/api/`. CI runs `checkKotlinAbi`.

### 5. Non-Destructive Merging
* When merging tokens, never discard `tagsTimeStart` or `tagsTimeEnd` unintentionally. Tags tell the finalizer which temporal fields were explicitly matched by the user vs which were defaulted to reference values.

---

## 8. Testing Conventions

* **Everything is pinned.** No test uses the wall clock or the machine's time zone. Build parsers with
  `parserAt(anchor, en(...))` and stage harnesses with `Stages(en(...), now)` from `support/`; `en()` defaults
  to UTC. Feature tests extend `ENTestBase` (anchor: Wednesday 11 June 2025, 08:00 UTC).
* **Feature tests** live in `en/`, one file per area. Write new cases with the DSL in `support/ParsedAssertions.kt`:
  ```kotlin
  parser.assertSingle("busy from 1 to 11") {
      text("from 1 to 11"); range(5..16)
      start(LocalDateTime(2025, 6, 11, 13, 0)); end(LocalDateTime(2025, 6, 11, 23, 0))
      specifiedStart(HOUR, MINUTE); specifiedEnd(HOUR, MINUTE); noRecurrence()
  }
  ```
  Also `assertNone`, `assertTexts` and `expectAt`. `Stages.parse` / `parseAndMerge` test the inner stages.
* **Property suites** live in `property/`:
  * `OracleCalendarSweepTest`, `OracleClockSweepTest` and `OracleRelativeOffsetTest` compare against values
    worked out independently with kotlinx-datetime, over every month/day, hour/minute and offset.
  * `RoundTripTest` turns random dates into text and parses them back.
  * `MetamorphicTest` checks relations such as embedding, synonyms, shifting the anchor, fixed-offset zones and
    concatenation.
  * `FuzzTest` runs every input through `invariantViolations` (ranges, ordering, no contained or duplicate
    results, no end before its start) and has performance guards.
  * `PipelineStageTest` checks each stage.
  Use `collectFailures { case(label) { check(...) } }` so one run reports every failing case. Keep seeds fixed
  and iteration counts modest, since native targets run these too.
* When fixing a bug, **add a test to `en/FixedBugsTest.kt`** (or the matching feature file) that checks text,
  range, start/end or occurrences, `specifiedStart`/`specifiedEnd`, and recurrence. Then add a CHANGELOG entry.
* Always check that nothing regressed:
  ```bash
  ./gradlew jvmTest
  ```
