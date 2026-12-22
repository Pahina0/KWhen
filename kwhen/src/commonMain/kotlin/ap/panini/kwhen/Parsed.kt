package ap.panini.kwhen

import kotlinx.datetime.LocalDateTime

public data class Parsed(
   public val text: String,
   public val range: IntRange,

   public val startTime: List<LocalDateTime>,

   public val endTime: LocalDateTime? = null,

   public val tagsTimeStart: Set<TimeUnit> = mutableSetOf(),
   public val tagsTimeEnd: Set<TimeUnit> = mutableSetOf(),

   public val repeatTag: TimeUnit? = null,
   public val repeatOften: Int? = null
)