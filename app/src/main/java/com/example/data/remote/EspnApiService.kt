package com.example.data.remote

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface EspnApiService {
  @GET("apis/site/v2/sports/{sport}/{league}/teams")
  suspend fun getTeams(
    @Path("sport") sport: String,
    @Path("league") league: String,
    @Query("limit") limit: Int = 500,
  ): EspnTeamsResponse

  @GET("apis/site/v2/sports/{sport}/{league}/teams/{teamId}")
  suspend fun getTeamDetail(
    @Path("sport") sport: String,
    @Path("league") league: String,
    @Path("teamId") teamId: String,
  ): EspnTeamDetailResponse = EspnTeamDetailResponse()

  @GET("apis/site/v2/sports/{sport}/{league}/teams/{teamId}/schedule")
  suspend fun getTeamSchedule(
    @Path("sport") sport: String,
    @Path("league") league: String,
    @Path("teamId") teamId: String,
    @Query("season") season: Int? = null,
    @Query("seasontype") seasonType: Int? = null,
  ): EspnTeamScheduleResponse = EspnTeamScheduleResponse()

  @GET("apis/site/v2/sports/{sport}/{league}/scoreboard")
  suspend fun getScoreboard(
    @Path("sport") sport: String,
    @Path("league") league: String,
  ): EspnScoreboardResponse

  @GET("apis/site/v2/sports/{sport}/{league}/summary")
  suspend fun getGameSummary(
    @Path("sport") sport: String,
    @Path("league") league: String,
    @Query("event") eventId: String,
  ): EspnGameSummaryResponse
}
