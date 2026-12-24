@file:Suppress("PropertyName")

package cn.mousebaoyan.mousepocket.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// 鼠钟's API, as its OpenAPI document lists it: only the fields the app uses, under their own names.

@Serializable
data class School(
    val id: Int,
    val name: String,
    val short_names: List<String> = emptyList(),
    val tier: String? = null,
    val logo: String? = null,
    val colleges: List<College> = emptyList(),
)

@Serializable
data class CollegeTagCount(val name: String, val color: String, val count: Int)

@Serializable
data class College(
    val id: Int,
    val name: String,
    val kind: String = "college",
    val region: String = "",
    val directions: List<String> = emptyList(),
    val tags: List<CollegeTagCount> = emptyList(),
)

@Serializable
data class SchoolList(val schools: List<School>)

/** A time as far as the notice states it: to the minute, the day, the third of a month or the month. */
@Serializable
data class TimeValue(
    val date: String? = null,
    val time: String? = null,
    val mark: String? = null,
    val month: String? = null,
    val part: String? = null,
)

@Serializable
data class Apply(val start: TimeValue? = null, val end: TimeValue? = null, val rolling: Boolean = false)

@Serializable
data class ProgramSchool(
    val name: String,
    val short_names: List<String> = emptyList(),
    val tier: String? = null,
    val logo: String? = null,
)

@Serializable
data class ProgramCollege(
    val id: Int,
    val name: String,
    val region: String = "",
    val directions: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
)

@Serializable
data class NoticeRef(val url: String, val title: String = "", val published_on: String? = null, val removed: Boolean = false)

@Serializable
data class Program(
    val id: Int,
    val school: ProgramSchool,
    val college: ProgramCollege,
    val kind: String,
    val name: String,
    val apply: Apply? = null,
    val apply_start: Long? = null,
    val apply_deadline: Long? = null,
    val closes_at: Long,
    val subscribers: Int = 0,
    val disputed: Boolean = false,
    val notice: NoticeRef,
)

@Serializable
data class ProgramTable(val programs: List<Program>)

@Serializable
data class Evidence(val quote: String)

@Serializable
data class FieldVersion(val number: Int, val snapshot_id: Int)

@Serializable
data class ProgramField(
    val field: String,
    val label: String,
    val value: JsonElement,
    val evidence: List<Evidence> = emptyList(),
    val version: FieldVersion? = null,
) {
    /** A list as its items; one text as itself. */
    val texts: List<String>
        get() = when (value) {
            is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            is JsonPrimitive -> listOfNotNull(value.contentOrNull)
            is JsonObject -> emptyList()
        }

    /** When it is, for the fields that are times: a moment has only a start or an end. */
    val window: Window?
        get() {
            val value = value as? JsonObject ?: return null
            val time = value.takeIf { "date" in it || "month" in it }?.let { ApiJson.decodeFromJsonElement(TimeValue.serializer(), it) }
            return when {
                time == null -> ApiJson.decodeFromJsonElement(Window.serializer(), value)
                this.field.endsWith(":start") -> Window(start = time)
                else -> Window(end = time)
            }
        }
}

@Serializable
data class Window(val start: TimeValue? = null, val end: TimeValue? = null)

@Serializable
data class ProgramDetail(
    val id: Int,
    val school: ProgramSchool,
    val college: ProgramCollege,
    val cohort: Int,
    val kind: String,
    val name: String,
    val apply_start: Long? = null,
    val apply_deadline: Long? = null,
    val closes_at: Long,
    val subscribers: Int = 0,
    val disputed: Boolean = false,
    val notice: NoticeRef,
    val fields: List<ProgramField> = emptyList(),
) {
    fun field(key: String) = fields.find { it.field == key }
    val applyUrl: String? get() = field("apply_url")?.texts?.firstOrNull()
}

@Serializable
data class Attachment(
    val position: Int,
    val name: String,
    val content_type: String = "",
    val size: Long? = null,
)

@Serializable
data class SnapshotRef(val id: Int)

@Serializable
data class Replaced(val field: String, val before: JsonElement, val after: JsonElement)

@Serializable
data class ProgramVersion(
    val number: Int,
    val role: String,
    val changes: List<String> = emptyList(),
    val replaced: List<Replaced> = emptyList(),
    val notice: NoticeRef,
    val snapshot: SnapshotRef,
    val attachments: List<Attachment> = emptyList(),
)

@Serializable
data class ProgramVersions(val versions: List<ProgramVersion>)

@Serializable
data class ExpectedSchool(val name: String, val logo: String? = null)

@Serializable
data class ExpectedCollege(val id: Int, val name: String, val school: ExpectedSchool)

/** 预计什么时候发通知: a program not out yet, a year on from the cohort before's. */
@Serializable
data class Expected(
    val college: ExpectedCollege,
    val kind: String,
    val published: TimeValue,
    val deadline: TimeValue? = null,
)

@Serializable
data class ExpectedList(val expected: List<Expected>)

@Serializable
data class Application(val program: Program, val stage: String, val note: String = "", val updated_at: Long = 0)

@Serializable
data class Applications(val applications: List<Application>)

@Serializable
data class Subscriptions(val limit: Int, val programs: List<Program>)

@Serializable
data class FollowCollege(val id: Int, val name: String)

@Serializable
data class FollowSchool(val id: Int, val name: String, val logo: String? = null)

@Serializable
data class Follow(
    val college: FollowCollege,
    val school: FollowSchool,
    val latest_notice: String? = null,
    val crawled: Boolean = true,
)

@Serializable
data class Follows(val follows: List<Follow>)

@Serializable
data class CollegeCohort(val cohort: Int, val programs: List<CollegeProgram>)

@Serializable
data class CollegeProgram(
    val id: Int,
    val kind: String,
    val name: String,
    val apply: Apply? = null,
    val apply_start: Long? = null,
    val apply_deadline: Long? = null,
    val closes_at: Long,
)

/** What members can say of a college with a tap: how many do, and whether one does oneself. */
@Serializable
data class CollegeTag(val id: Int, val name: String, val description: String = "", val count: Int = 0, val mine: Boolean = false)

@Serializable
data class CollegePage(
    val id: Int,
    val name: String,
    val followers: Int = 0,
    /** All there are to choose from. */
    val tag_counts: List<CollegeTag> = emptyList(),
    val programs: List<CollegeCohort> = emptyList(),
)

/** A notice as 鼠钟 found it. */
@Serializable
data class Snapshot(val id: Int, val fetched_at: Long, val notice: NoticeRef, val html: String, val attachments: List<Attachment> = emptyList())

@Serializable
data class Asked(val id: Int? = null, val name: String)

/** 求收录: a college members would like 鼠钟 to watch. [votes] counts whoever asked for it. */
@Serializable
data class InclusionRequest(
    val id: Int,
    val school: Asked,
    val college: Asked,
    val status: String,
    val reason: String? = null,
    val votes: Int = 0,
    val mine: Boolean = false,
)

@Serializable
data class InclusionRequests(val items: List<InclusionRequest>)

@Serializable
data class ClockMessage(
    val id: Int,
    val kind: String,
    val title: String,
    val body: String = "",
    val link: String,
    val programs: List<Int> = emptyList(),
    val created_at: Long,
    val seen: Boolean,
)

@Serializable
data class ClockMessages(val items: List<ClockMessage>, val total: Int)

@Serializable
data class EmailKind(val kind: String, val label: String, val enabled: Boolean)

@Serializable
data class EmailSettings(val kinds: List<EmailKind>)

@Serializable
data class ClockCan(val edit: Boolean = false, val admin: Boolean = false)

@Serializable
data class ClockMe(val id: Int, val display_name: String, val frozen: Boolean = false, val can: ClockCan = ClockCan())

val KINDS = mapOf(
    "winter_camp" to "冬令营",
    "summer_camp" to "夏令营",
    "pre_recommendation" to "预推免",
    "september_round" to "九推",
)

val TIERS = mapOf("c9" to "C9", "985" to "985", "211" to "211", "double_first_class" to "双一流")

/** A detail as the table has programs, for what only takes one of those. */
fun ProgramDetail.asProgram() = Program(
    id, school, college, kind, name,
    Apply(field("apply:start")?.window?.start, field("apply:end")?.window?.end, field("apply:rolling") != null),
    apply_start, apply_deadline, closes_at, subscribers, disputed, notice,
)
