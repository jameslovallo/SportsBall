package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.DataSource
import com.example.domain.model.FollowedTeam

@Entity(tableName = "followed_teams")
data class FollowedTeamEntity(
  @PrimaryKey val id: String,
  val source: String,
  val externalTeamId: String,
  val sportSlug: String,
  val leagueSlug: String,
  val sportDisplayName: String,
  val leagueDisplayName: String,
  val name: String,
  val shortName: String,
  val abbreviation: String,
  val primaryColorHex: String?,
  val alternateColorHex: String?,
  val logoUrl: String?,
  val addedAtMillis: Long,
) {
  fun toDomain(): FollowedTeam =
    FollowedTeam(
      id = id,
      source = runCatching { DataSource.valueOf(source) }.getOrDefault(DataSource.ESPN),
      externalTeamId = externalTeamId,
      sportSlug = sportSlug,
      leagueSlug = leagueSlug,
      sportDisplayName = sportDisplayName,
      leagueDisplayName = leagueDisplayName,
      name = name,
      shortName = shortName,
      abbreviation = abbreviation,
      primaryColorHex = primaryColorHex,
      alternateColorHex = alternateColorHex,
      logoUrl = logoUrl,
      addedAtMillis = addedAtMillis,
    )

  companion object {
    fun fromDomain(team: FollowedTeam): FollowedTeamEntity =
      FollowedTeamEntity(
        id = team.id,
        source = team.source.name,
        externalTeamId = team.externalTeamId,
        sportSlug = team.sportSlug,
        leagueSlug = team.leagueSlug,
        sportDisplayName = team.sportDisplayName,
        leagueDisplayName = team.leagueDisplayName,
        name = team.name,
        shortName = team.shortName,
        abbreviation = team.abbreviation,
        primaryColorHex = team.primaryColorHex,
        alternateColorHex = team.alternateColorHex,
        logoUrl = team.logoUrl,
        addedAtMillis = team.addedAtMillis,
      )
  }
}
