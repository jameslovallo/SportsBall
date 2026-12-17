package com.example.data.remote

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class TheSportsDbSearchTeamsResponse(
  val teams: List<TheSportsDbTeamDto>? = null,
)

@JsonClass(generateAdapter = true)
data class TheSportsDbTeamDto(
  val idTeam: String? = null,
  val strTeam: String? = null,
  val strTeamAlternate: String? = null,
  val strTeamShort: String? = null,
  val strSport: String? = null,
  val strLeague: String? = null,
  val idLeague: String? = null,
  val strBadge: String? = null,
  val strLogo: String? = null,
  val strColour1: String? = null,
  val strColour2: String? = null,
)

@JsonClass(generateAdapter = true)
data class TheSportsDbEventsResponse(
  val events: List<TheSportsDbEventDto>? = null,
)

@JsonClass(generateAdapter = true)
data class TheSportsDbEventDto(
  val idEvent: String? = null,
  val strEvent: String? = null,
  val strHomeTeam: String? = null,
  val strAwayTeam: String? = null,
  val dateEvent: String? = null,
  val strTime: String? = null,
  val strTimestamp: String? = null,
)
