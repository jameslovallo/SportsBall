package com.example.data.repository

import com.example.domain.model.FollowedTeam
import com.example.domain.model.SearchCategoryGroup
import com.example.domain.model.TeamDashboardItem
import com.example.domain.model.TeamSearchResult
import kotlinx.coroutines.flow.Flow

interface SportsRepository {
  val followedTeams: Flow<List<FollowedTeam>>

  suspend fun followTeam(team: TeamSearchResult)

  suspend fun unfollowTeam(teamId: String)

  fun searchTeams(query: String, followedIds: Set<String>): Flow<List<SearchCategoryGroup>>

  suspend fun fetchDashboard(
    teams: List<FollowedTeam>,
    cachedItems: List<TeamDashboardItem> = emptyList(),
  ): List<TeamDashboardItem>
}
