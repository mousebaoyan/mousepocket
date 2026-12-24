package cn.mousebaoyan.mousepocket.schools

import cn.mousebaoyan.mousepocket.core.asProgram
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.College
import cn.mousebaoyan.mousepocket.core.CollegePage
import cn.mousebaoyan.mousepocket.core.ExpectedList
import cn.mousebaoyan.mousepocket.core.Follow
import cn.mousebaoyan.mousepocket.core.FollowCollege
import cn.mousebaoyan.mousepocket.core.FollowSchool
import cn.mousebaoyan.mousepocket.core.Follows
import cn.mousebaoyan.mousepocket.core.HomeContent
import cn.mousebaoyan.mousepocket.core.Place
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.ProgramDetail
import cn.mousebaoyan.mousepocket.core.ProgramTable
import cn.mousebaoyan.mousepocket.core.ProgramVersions
import cn.mousebaoyan.mousepocket.core.School
import cn.mousebaoyan.mousepocket.core.SchoolList
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.places
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.data.Key
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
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

private const val DAY = 86_400L

class Schools(
    private val store: Store,
    private val clock: Site,
    private val home: Site,
    private val account: Account,
    private val sync: Sync,
) {
    val places: StateFlow<List<Place>> by store.held(
        combine(store.watch(Keys.schools), store.watch(Keys.tags)) { schools, tags ->
            places(schools?.value.orEmpty(), tags?.value.orEmpty())
        }.flowOn(Dispatchers.Default),
    )

    val follows: StateFlow<List<Follow>> by store.held(store.watch(Keys.follows).map { it?.value.orEmpty() })

    val content: StateFlow<HomeContent> by store.held(store.watch(Keys.home).map { it?.value ?: HomeContent() })

    /** Schools and the main site's lists change every few days at most. */
    suspend fun refreshDaily() = together(
        { if (stale(Keys.schools)) store.put(Keys.schools, clock.get<SchoolList>("/colleges").schools) },
        { if (stale(Keys.home)) store.put(Keys.home, ApiJson.decodeFromString<HomeContent>(home.getText(home.url("/app.json")))) },
    )

    private suspend fun stale(key: Key<*>) = (store.get(key)?.at ?: 0) < now() - DAY

    /** The whole cohort, which isn't sent again while nothing in it has changed. */
    suspend fun refreshPrograms(cohort: Int) {
        val key = Keys.programs(cohort)
        val answer = clock.getUnlessSame("/programs", store.get(key)?.tag, "cohort" to cohort)
        if (answer == null) store.confirm(key)
        else store.put(key, ApiJson.decodeFromString<ProgramTable>(answer.first).programs, tag = answer.second)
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

    suspend fun refreshFollows() =
        sync.fetch(true, Keys.follows, ask = { account.onClock { clock.get<Follows>("/me/follows", "cohort" to currentCohort(now())) } }) { put(Keys.follows, it.follows) }

    /** Follows the colleges of [names] that suit [directions], but for schools where some are followed already. */
    suspend fun follow(names: Set<String>, directions: Set<String>) {
        refreshFollows()
        val already = store.get(Keys.follows)?.value.orEmpty().mapTo(HashSet()) { it.school.name }
        for (school in store.get(Keys.schools)?.value.orEmpty()) if (school.name in names && school.name !in already) {
            for (college in school.suiting(directions)) follow(school, college.id, true)
        }
    }

    suspend fun follow(school: School, collegeId: Int, on: Boolean) = sync.act {
        update(Keys.follows, emptyList()) { follows ->
            val rest = follows.filter { it.college.id != collegeId }
            val college = school.colleges.find { it.id == collegeId }
            if (!on || college == null) rest
            else rest + Follow(FollowCollege(college.id, college.name), FollowSchool(school.id, school.name, school.logo))
        }
        send(switch("/colleges/$collegeId/follow", on, toClock = true), Keys.follows)
    }
}

/** The colleges of someone's own directions, and the one that speaks for the whole school. */
fun School.suiting(directions: Set<String>): List<College> =
    colleges.filter { directions.isEmpty() || it.kind == "graduate_school" || it.directions.any(directions::contains) }
