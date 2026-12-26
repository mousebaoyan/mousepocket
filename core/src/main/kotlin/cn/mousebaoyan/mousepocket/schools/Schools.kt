package cn.mousebaoyan.mousepocket.schools

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.College
import cn.mousebaoyan.mousepocket.core.CollegePage
import cn.mousebaoyan.mousepocket.core.CollegeTag
import cn.mousebaoyan.mousepocket.core.ExpectedList
import cn.mousebaoyan.mousepocket.core.Follow
import cn.mousebaoyan.mousepocket.core.FollowCollege
import cn.mousebaoyan.mousepocket.core.FollowSchool
import cn.mousebaoyan.mousepocket.core.Follows
import cn.mousebaoyan.mousepocket.core.InclusionRequest
import cn.mousebaoyan.mousepocket.core.InclusionRequests
import cn.mousebaoyan.mousepocket.core.Place
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.ProgramDetail
import cn.mousebaoyan.mousepocket.core.ProgramTable
import cn.mousebaoyan.mousepocket.core.ProgramVersions
import cn.mousebaoyan.mousepocket.core.School
import cn.mousebaoyan.mousepocket.core.SchoolList
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.Snapshot
import cn.mousebaoyan.mousepocket.core.asProgram
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.core.places
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.data.switch
import cn.mousebaoyan.mousepocket.login.Account
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

private const val DAY = 86_400L

class Schools(
    private val store: Store,
    private val clock: Site,
    private val account: Account,
    private val sync: Sync,
) {
    val places: StateFlow<List<Place>> by store.held(
        combine(store.watch(Keys.schools), store.watch(Keys.tags)) { schools, tags ->
            places(schools?.value.orEmpty(), tags?.value.orEmpty())
        }.flowOn(Dispatchers.Default),
    )

    val follows: StateFlow<List<Follow>> by store.held(store.watch(Keys.follows).map { it?.value.orEmpty() })

    /** They change every few days at most. */
    suspend fun refreshSchools() {
        if (!store.isFresh(Keys.schools, DAY)) store.put(Keys.schools, clock.get<SchoolList>("/colleges").schools)
    }

    /** The whole cohort, which isn't sent again while nothing in it has changed. */
    suspend fun refreshPrograms(cohort: Int) {
        val key = Keys.programs(cohort)
        val answer = clock.getUnlessSame("/programs", store.get(key)?.takeIf(store::isWhole)?.tag, "cohort" to cohort)
        if (answer == null) store.confirm(key)
        else store.put(key, clock.read(ProgramTable.serializer(), answer.first).programs, tag = answer.second)
    }

    suspend fun refreshExpected(cohort: Int) =
        store.put(Keys.expected(cohort), clock.get<ExpectedList>("/programs/expected", "cohort" to cohort).expected)

    suspend fun refreshExpectedAt(cohort: Int, school: Int) = store.put(
        Keys.expectedAt(cohort, school),
        clock.get<ExpectedList>("/programs/expected", "cohort" to cohort, "school" to school).expected,
    )

    suspend fun openProgram(id: Int) = coroutineScope {
        val detail = async { clock.get<ProgramDetail>("/programs/$id") }
        val versions = async { clock.get<ProgramVersions>("/programs/$id/versions").versions }
        store.put(Keys.program(id), detail.await())
        store.put(Keys.versions(id), versions.await())
        store.trim("program:", 200)
        store.trim("versions:", 200)
    }

    /** One program as the table has it, or as the site says; null when it can't be asked. */
    suspend fun program(id: Int): Program? {
        store.get(Keys.programs(currentCohort(now())))?.value?.find { it.id == id }?.let { return it }
        return try {
            openProgram(id)
            store.get(Keys.program(id))?.value?.asProgram()
        } catch (_: IOException) {
            null
        } catch (_: ApiException) {
            null
        }
    }

    suspend fun openCollege(id: Int) = store.put(Keys.college(id), clock.get<CollegePage>("/colleges/$id"))

    /** The programs in a notice shared from another app; none when 鼠钟 hasn't taken it in. */
    suspend fun byNotice(url: String): List<Program> = clock.get<ProgramTable>("/programs/by-notice", "url" to url).programs

    /** Puts a tag on a college, or takes one's own off. */
    suspend fun tag(collegeId: Int, tag: CollegeTag, on: Boolean) = sync.act {
        update(Keys.college(collegeId)) { page -> page.copy(tag_counts = page.tag_counts.map { if (it.id == tag.id) it.copy(mine = on, count = it.count + if (on) 1 else -1) else it }) }
        send(switch("/colleges/$collegeId/tags/${tag.id}", on, toClock = true), Keys.college(collegeId))
    }

    suspend fun snapshot(id: Int): Snapshot = account.onClock { clock.get<Snapshot>("/snapshots/$id") }

    /** Says that something about a program isn't right: [field] is what, null for all of it. */
    suspend fun report(programId: Int, field: String?, reason: String, basis: String) {
        val body = json("kind" to "problem", "field" to field, "reason" to reason, "basis" to basis.ifEmpty { null })
        account.onClock { clock.write("POST", "/programs/$programId/feedback", body) }
    }

    /** The colleges asked for and not watched yet, those most asked for first. */
    suspend fun requests(): List<InclusionRequest> = account.onClock { clock.get<InclusionRequests>("/inclusion-requests").items }

    /** Asks for a college by the names it has, or by its ID where 鼠钟 has it on its list; [site] is the college's own, where its notices are looked for. */
    suspend fun request(school: String, college: String, site: String?) {
        val known = store.get(Keys.schools)?.value.orEmpty().find { it.name == school }
        val listed = known?.colleges?.find { it.name == college }
        val which = when {
            listed != null -> arrayOf("college_id" to listed.id)
            known != null -> arrayOf("school_id" to known.id, "college_name" to college)
            else -> arrayOf("school_name" to school, "college_name" to college)
        }
        account.onClock { clock.write("POST", "/inclusion-requests", json(*which, "url_hint" to site)) }
    }

    /** Asks for one that others did, or no more. */
    suspend fun vote(request: InclusionRequest, on: Boolean) = account.onClock { clock.write(if (on) "PUT" else "DELETE", "/inclusion-requests/${request.id}/vote") }

    suspend fun refreshFollows() =
        sync.fetch(true, Keys.follows, ask = { account.onClock { clock.get<Follows>("/me/follows", "cohort" to currentCohort(now())) } }) { put(Keys.follows, it.follows) }

    /** Follows the colleges of [names] that suit [directions], but for schools where some are followed already. */
    suspend fun follow(names: Set<String>, directions: Set<String>) {
        refreshFollows()
        val already = store.get(Keys.follows)?.value.orEmpty().mapTo(HashSet()) { it.school.name }
        val new = store.get(Keys.schools)?.value.orEmpty().filter { it.name in names && it.name !in already }
        follow(new, new.flatMap { it.suiting(directions) }.associate { it.id to true })
    }

    /** Which colleges of [schools] someone follows from now on, by their IDs, and which no longer. */
    suspend fun follow(schools: List<School>, changes: Map<Int, Boolean>) = sync.act {
        val (on, off) = changes.keys.partition(changes::getValue)
        update(Keys.follows, emptyList()) { follows ->
            follows.filter { it.college.id !in changes } + schools.flatMap { school ->
                school.colleges.filter { it.id in on }.map { Follow(FollowCollege(it.id, it.name), FollowSchool(school.id, school.name, school.logo)) }
            }
        }
        // In one with those that wait: 鼠钟 takes thirty writes a minute, and picking a few schools comes to more colleges than that.
        val before = waiting.find { it.write.slot == FOLLOWS }?.let { ApiJson.decodeFromJsonElement<FollowChanges>(it.write.body!!) }
        val all = FollowChanges(before?.follow.orEmpty() - off + on, before?.unfollow.orEmpty() - on + off)
        send(Write(toClock = true, "PATCH", FOLLOWS, ApiJson.encodeToJsonElement(all), slot = FOLLOWS), Keys.follows)
    }
}

private const val FOLLOWS = "/me/follows"

/** What 鼠钟 has yet to hear of the colleges someone follows. */
@Serializable
private data class FollowChanges(val follow: Set<Int>, val unfollow: Set<Int>)

/** The colleges of someone's own directions, and the one that speaks for the whole school. */
fun School.suiting(directions: Set<String>): List<College> =
    colleges.filter { directions.isEmpty() || it.kind == "graduate_school" || it.directions.any(directions::contains) }
