package com.example.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

interface TheSportsDbApiService {
  @GET("api/v1/json/3/searchteams.php")
  suspend fun searchTeams(@Query("t") query: String): TheSportsDbSearchTeamsResponse

  @GET("api/v1/json/3/eventsnext.php")
  suspend fun getNextEvents(@Query("id") teamId: String): TheSportsDbEventsResponse =
    TheSportsDbEventsResponse()
}
