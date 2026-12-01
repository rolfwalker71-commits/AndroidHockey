package ch.rolfwalker.hockey.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Mirrors the hockeyapp backend JSON (src/lib/domain/types.ts, src/lib/api/dto.ts) like Shared/Domain.swift on iOS.
// Enum-like values stay strings so unknown values never break decoding. Unknown values are null – never invented.

@Serializable
data class Meta(val source: String? = null, val fetchedAt: String? = null, val generatedAt: String? = null)

@Serializable
data class TeamRef(
    val id: String,
    val name: String,
    val abbreviation: String,
    val logo: String? = null,
    val color: String? = null,
)

@Serializable
data class Team(
    val id: String,
    val name: String,
    val shortName: String? = null,
    val abbreviation: String,
    val logo: String? = null,
    val website: String? = null,
    val arena: String? = null,
    val arenaAddress: String? = null,
    val arenaCapacity: Int? = null,
    val color: String? = null,
    val fetchedAt: String? = null,
)

object Status {
    const val SCHEDULED = "scheduled"
    const val PREGAME = "pregame"
    const val LIVE = "live"
    const val INTERMISSION = "intermission"
    const val FINISHED = "finished"
    const val POSTPONED = "postponed"
    const val CANCELLED = "cancelled"
    fun isLive(s: String) = s == LIVE || s == INTERMISSION
}

@Serializable
data class PeriodScore(val period: Int, val label: String, val home: Int, val away: Int)

@Serializable
data class Game(
    val id: String,
    val season: String? = null,
    val leagueId: String? = null,
    val phase: String? = null,
    val startAt: String? = null,
    val date: String,
    val time: String? = null,
    val homeTeamId: String,
    val awayTeamId: String,
    val arena: String? = null,
    val status: String = Status.SCHEDULED,
    val decision: String? = null,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val periodScores: List<PeriodScore> = emptyList(),
    val currentPeriod: Int? = null,
    val gameClock: String? = null,
    val homeShots: Int? = null,
    val awayShots: Int? = null,
    val spectators: Int? = null,
    val referees: List<String>? = null,
    val linesmen: List<String>? = null,
    val broadcaster: String? = null,
    val fetchedAt: String? = null,
    val home: TeamRef,
    val away: TeamRef,
    val result: String? = null,
) {
    val isLive get() = Status.isLive(status)
    fun isHome(teamId: String) = homeTeamId == teamId
    fun opponent(teamId: String) = if (homeTeamId == teamId) away else home
}

object EventType {
    const val GOAL = "goal"
    const val PENALTY = "penalty"
    const val VIDEO_REVIEW = "video_review"
    const val GOALIE_CHANGE = "goalie_change"
    const val TIMEOUT = "timeout"
    const val SHOOTOUT = "shootout_attempt"
    const val PERIOD_START = "period_start"
    const val PERIOD_END = "period_end"
    const val GAME_START = "game_start"
    const val GAME_END = "game_end"
}

@Serializable
data class GameEvent(
    val id: String,
    val gameId: String,
    val type: String = "other",
    val period: Int? = null,
    val time: String? = null,
    val timeSeconds: Int? = null,
    val teamId: String? = null,
    val player: String? = null,
    val assists: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val detail: String? = null,
    val penaltyMinutes: Int? = null,
    val scored: Boolean? = null,
    val ordinal: Int = 0,
)

@Serializable
data class StandingRow(
    val rank: Int,
    val teamId: String,
    val gamesPlayed: Int,
    val points: Int,
    val pointsPerGame: Double? = null,
    val wins: Int,
    val overtimeWins: Int,
    val shootoutWins: Int,
    val shootoutLosses: Int,
    val overtimeLosses: Int,
    val losses: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val goalDifference: Int,
    val streak: List<String> = emptyList(),
    val zoneBreakAfter: Boolean = false,
    val team: TeamRef,
)

@Serializable
data class StandingsPayload(val season: String? = null, val rows: List<StandingRow> = emptyList())

@Serializable
data class LineupPlayer(
    val number: Int? = null,
    val firstName: String? = null,
    val lastName: String,
    val group: String = "other",
    val captain: Boolean = false,
    val alternateCaptain: Boolean = false,
    val starterGoalie: Boolean = false,
    val topScorer: Boolean = false,
) {
    val displayName get() = listOfNotNull(firstName, lastName).joinToString(" ")
}

@Serializable
data class Lineup(val gameId: String, val home: List<LineupPlayer> = emptyList(), val away: List<LineupPlayer> = emptyList())

@Serializable
data class SkaterStats(
    val number: Int? = null,
    val name: String,
    val position: String = "",
    val goals: Int? = null,
    val assists: Int? = null,
    val points: Int? = null,
    val pim: Int? = null,
    val plusMinus: Int? = null,
    val shots: Int? = null,
    val faceoffPct: Double? = null,
    val toi: String? = null,
)

@Serializable
data class GoalieStats(
    val number: Int? = null,
    val name: String,
    val shotsAgainst: Int? = null,
    val saves: Int? = null,
    val savePct: Double? = null,
    val goalsAgainst: Int? = null,
    val minutesPlayed: String? = null,
)

@Serializable
data class SideStats(val skaters: List<SkaterStats> = emptyList(), val goalies: List<GoalieStats> = emptyList())

@Serializable
data class PlayerStats(val gameId: String, val home: SideStats, val away: SideStats)

@Serializable
data class TeamStatPair(val key: String, val home: String? = null, val away: String? = null)

@Serializable
data class TeamStats(val gameId: String, val stats: List<TeamStatPair> = emptyList()) {
    fun value(key: String) = stats.firstOrNull { it.key == key }
}

@Serializable
data class GameDetail(
    val game: Game,
    val events: List<GameEvent> = emptyList(),
    val lineup: Lineup? = null,
    val playerStats: PlayerStats? = null,
    val teamStats: TeamStats? = null,
)

@Serializable
data class TeamPlayer(
    val number: Int? = null,
    val name: String,
    val position: String? = null,
    val games: Int = 0,
    val goals: Int = 0,
    val assists: Int = 0,
    val points: Int = 0,
    val pim: Int = 0,
    val captain: Boolean = false,
    val alternateCaptain: Boolean = false,
)

@Serializable
data class DeviceInfo(
    val id: Int,
    val kind: String,
    val name: String,
    val label: String? = null,
    val lastSeenAt: String? = null,
    val current: Boolean = false,
)

// ---- Knowledge

@Serializable
data class Rule(
    val id: String,
    val title: String,
    val short: String,
    val illustration: String? = null,
    val details: List<String> = emptyList(),
    val example: String = "",
    val whistle: String? = null,
    val related: List<String> = emptyList(),
)

@Serializable
data class GlossaryTerm(
    val id: String,
    val term: String,
    val aka: List<String>? = null,
    val short: String,
    val related: List<String> = emptyList(),
    val rule: String? = null,
)

@Serializable
data class LinkRef(val label: String, val url: String)

@Serializable
data class LeagueFact(val id: String, val title: String, val text: List<String> = emptyList(), val confidence: String = "", val sources: List<LinkRef> = emptyList())

@Serializable
data class FormatStep(val id: String, val label: String, val detail: String = "", val teams: String = "")

@Serializable
data class LeagueInfo(
    val season: String,
    val source: String = "",
    val lastVerified: String = "",
    val note: String = "",
    val officialLinks: List<LinkRef> = emptyList(),
    val format: List<FormatStep> = emptyList(),
    val bottom: List<FormatStep> = emptyList(),
    val facts: List<LeagueFact> = emptyList(),
)

// ---- Statistik (/api/leaders, /api/playoffs, /api/season-stats, /api/h2h)

@Serializable
data class LeadersPayload(val season: String = "", val games: Int = 0, val leaders: List<Leader> = emptyList())

@Serializable
data class Leader(
    val teamId: String,
    val name: String,
    val number: Int? = null,
    val gp: Int = 0,
    val goals: Int = 0,
    val assists: Int = 0,
    val points: Int = 0,
    val plusMinus: Int = 0,
    val pim: Int = 0,
    val shots: Int = 0,
)

@Serializable
data class PlayoffsPayload(val season: String = "", val series: List<PlayoffSeries> = emptyList())

@Serializable
data class PlayoffSeries(
    val round: String,
    val a: String,
    val b: String,
    val winsA: Int = 0,
    val winsB: Int = 0,
    val winsNeeded: Int = 4,
    val winner: String? = null,
    val games: List<Game> = emptyList(),
)

@Serializable
data class SeasonStatsPayload(
    val season: String = "",
    val games: Int = 0,
    val home: Split,
    val away: Split,
    val periods: List<PeriodStat> = emptyList(),
    val shots: Shots? = null,
    val specialTeams: Special,
) {
    @Serializable
    data class Split(val games: Int = 0, val wins: Int = 0, val otWins: Int = 0, val otLosses: Int = 0, val losses: Int = 0, val points: Int = 0, val gf: Int = 0, val ga: Int = 0)

    @Serializable
    data class PeriodStat(val label: String, val gf: Int = 0, val ga: Int = 0, val diff: Int = 0)

    @Serializable
    data class Shots(val gamesWithShots: Int = 0, val forPerGame: Double = 0.0, val againstPerGame: Double = 0.0, val shootingPct: Double? = null, val savePct: Double? = null)

    @Serializable
    data class Special(val ppOpportunities: Int = 0, val ppGoals: Int = 0, val pkSituations: Int = 0, val pkGoalsAgainst: Int = 0, val games: Int = 0)
}

@Serializable
data class H2HPayload(val a: String, val b: String, val seasons: List<H2HSeason> = emptyList())

@Serializable
data class H2HSeason(val season: String, val games: List<Game> = emptyList())

// ---- Widget view model (WidgetVM v1, /api/widget/team/{id}/{type})

@Serializable
data class WTeam(val id: String, val abbr: String, val name: String, val logo: String? = null, val color: String? = null)

@Serializable
data class WSide(val id: String, val abbr: String, val name: String, val logo: String? = null, val color: String? = null, val score: Int? = null, val shots: Int? = null)

@Serializable
data class WEvent(
    val type: String,
    val team: String? = null,
    val player: String? = null,
    val time: String? = null,
    val period: String? = null,
    val score: String? = null,
    val tags: List<String> = emptyList(),
    val ageSec: Int? = null,
)

@Serializable
data class WGame(
    val id: String,
    val status: String,
    val home: WSide,
    val away: WSide,
    val isHome: Boolean = true,
    val date: String,
    val time: String? = null,
    val startAt: String? = null,
    val arena: String? = null,
    val period: String? = null,
    val periodShort: String? = null,
    val clock: String? = null,
    val decision: String? = null,
    val lastEvent: WEvent? = null,
    val lineupReady: Boolean? = null,
    val periods: List<List<Int>>? = null,
    val powerplay: String? = null,
)

@Serializable
data class WGameRow(
    val id: String,
    val date: String,
    val time: String? = null,
    val isHome: Boolean = true,
    val opp: WTeam,
    val score: String? = null,
    val result: String? = null,
    val status: String,
)

@Serializable
data class WStandingRow(
    @SerialName("id") val teamId: String,
    val rank: Int,
    val abbr: String,
    val gp: Int = 0,
    val pts: Int = 0,
    val gd: Int = 0,
    val fav: Boolean = false,
    val breakAfter: Boolean = false,
)

@Serializable
data class WidgetVM(
    val v: Int = 1,
    val type: String,
    val mode: String? = null,
    val demo: Boolean = false,
    val team: WTeam,
    val game: WGame? = null,
    val games: List<WGameRow> = emptyList(),
    val standings: List<WStandingRow> = emptyList(),
    val rank: Int? = null,
    val points: Int? = null,
    val gamesPlayed: Int? = null,
    val form: List<String> = emptyList(),
    val updatedAt: String = "",
    val generatedAt: String = "",
    val refresh: Int = 900,
)

// ---- Notifications (same keys as the backend's notification_preferences)

@Serializable
data class NotificationPrefs(
    val gameSoon: Boolean = false,
    val gameStart: Boolean = true,
    val goalFor: Boolean = true,
    val goalAgainst: Boolean = false,
    val periodEnd: Boolean = false,
    val gameEnd: Boolean = true,
    val lineup: Boolean = false,
    val liveActivity: Boolean = true,
)

@Serializable
data class TeamSubscription(val teamId: String, val prefs: NotificationPrefs = NotificationPrefs())
