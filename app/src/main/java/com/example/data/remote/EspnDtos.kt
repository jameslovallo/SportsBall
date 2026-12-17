package com.example.data.remote

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class EspnTeamsResponse(
  val sports: List<EspnSportDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnSportDto(
  val id: String? = null,
  val name: String? = null,
  val leagues: List<EspnLeagueDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnLeagueDto(
  val id: String? = null,
  val name: String? = null,
  val abbreviation: String? = null,
  val teams: List<EspnTeamWrapperDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnTeamWrapperDto(
  val team: EspnTeamDto? = null,
)

@JsonClass(generateAdapter = true)
data class EspnTeamDto(
  val id: String? = null,
  val displayName: String? = null,
  val shortDisplayName: String? = null,
  val abbreviation: String? = null,
  val color: String? = null,
  val alternateColor: String? = null,
  val logo: String? = null,
  val logos: List<EspnLogoDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnLogoDto(
  val href: String? = null,
  val rel: List<String>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnTeamDetailResponse(
  val team: EspnTeamDetailDto? = null,
)

@JsonClass(generateAdapter = true)
data class EspnTeamDetailDto(
  val id: String? = null,
  val displayName: String? = null,
  val standingSummary: String? = null,
  val record: EspnTeamRecordDto? = null,
  val nextEvent: List<EspnEventDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnTeamRecordDto(
  val items: List<EspnRecordItemDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnRecordItemDto(
  val description: String? = null,
  val type: String? = null,
  val summary: String? = null,
  val stats: List<EspnRecordStatDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnRecordStatDto(
  val name: String? = null,
  val value: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnTeamScheduleResponse(
  val season: EspnScheduleSeasonDto? = null,
  val requestedSeason: EspnScheduleSeasonDto? = null,
  val team: EspnScheduleTeamDto? = null,
  val events: List<EspnEventDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnScheduleSeasonDto(
  val year: Int? = null,
  val type: Int? = null,
  val name: String? = null,
  val displayName: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnScheduleTeamDto(
  val id: String? = null,
  val displayName: String? = null,
  val recordSummary: String? = null,
  val standingSummary: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnScoreboardResponse(
  val events: List<EspnEventDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnEventDto(
  val id: String? = null,
  val name: String? = null,
  val shortName: String? = null,
  val date: String? = null,
  val season: EspnScheduleSeasonDto? = null,
  val links: List<EspnLinkDto>? = null,
  val competitions: List<EspnCompetitionDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnLinkDto(
  val rel: List<String>? = null,
  val href: String? = null,
  val text: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnCompetitionDto(
  val id: String? = null,
  val date: String? = null,
  val competitors: List<EspnCompetitorDto>? = null,
  val status: EspnStatusDto? = null,
  val broadcasts: List<EspnBroadcastDto>? = null,
  val geoBroadcasts: List<EspnGeoBroadcastDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnCompetitorDto(
  val id: String? = null,
  val homeAway: String? = null,
  val score: String? = null,
  val winner: Boolean? = null,
  val team: EspnTeamDto? = null,
  val records: List<EspnRecordItemDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnStatusDto(
  val clock: Double? = null,
  val displayClock: String? = null,
  val period: Int? = null,
  val type: EspnStatusTypeDto? = null,
)

@JsonClass(generateAdapter = true)
data class EspnStatusTypeDto(
  val id: String? = null,
  val name: String? = null,
  val state: String? = null,
  val completed: Boolean? = null,
  val description: String? = null,
  val detail: String? = null,
  val shortDetail: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnBroadcastDto(
  val market: String? = null,
  val names: List<String>? = null,
  val media: EspnBroadcastMediaDto? = null,
  val type: EspnBroadcastTypeDto? = null,
)

@JsonClass(generateAdapter = true)
data class EspnGeoBroadcastDto(
  val media: EspnBroadcastMediaDto? = null,
  val type: EspnBroadcastTypeDto? = null,
)

@JsonClass(generateAdapter = true)
data class EspnBroadcastMediaDto(
  val shortName: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnBroadcastTypeDto(
  val shortName: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnGameSummaryResponse(
  val header: EspnSummaryHeaderDto? = null,
  val winprobability: List<EspnWinProbabilityDto>? = null,
  val predictor: EspnPredictorDto? = null,
  val drives: EspnDrivesDto? = null,
  val plays: List<EspnPlayDto>? = null,
  val keyEvents: List<EspnSoccerKeyEventDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnSummaryHeaderDto(
  val competitions: List<EspnCompetitionDto>? = null,
  val links: List<EspnLinkDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnWinProbabilityDto(
  val tiePercentage: Double? = null,
  val homeWinPercentage: Double? = null,
  val playId: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnPredictorDto(
  val homeTeam: EspnPredictorTeamDto? = null,
  val awayTeam: EspnPredictorTeamDto? = null,
)

@JsonClass(generateAdapter = true)
data class EspnPredictorTeamDto(
  val gameProjection: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnDrivesDto(
  val current: EspnDriveDto? = null,
  val previous: List<EspnDriveDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnDriveDto(
  val id: String? = null,
  val description: String? = null,
  val plays: List<EspnPlayDto>? = null,
)

@JsonClass(generateAdapter = true)
data class EspnPlayDto(
  val id: String? = null,
  val text: String? = null,
  val scoringPlay: Boolean? = null,
  val awayScore: Int? = null,
  val homeScore: Int? = null,
  val clock: EspnClockDto? = null,
  val period: EspnPeriodDto? = null,
  val team: EspnPlayTeamRefDto? = null,
)

@JsonClass(generateAdapter = true)
data class EspnSoccerKeyEventDto(
  val id: String? = null,
  val text: String? = null,
  val scoringPlay: Boolean? = null,
  val clock: EspnClockDto? = null,
  val period: EspnPeriodDto? = null,
  val team: EspnPlayTeamRefDto? = null,
  val type: EspnKeyEventTypeDto? = null,
)

@JsonClass(generateAdapter = true)
data class EspnKeyEventTypeDto(
  val id: String? = null,
  val text: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnClockDto(
  val displayValue: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnPeriodDto(
  val number: Int? = null,
  val displayValue: String? = null,
)

@JsonClass(generateAdapter = true)
data class EspnPlayTeamRefDto(
  val id: String? = null,
)
