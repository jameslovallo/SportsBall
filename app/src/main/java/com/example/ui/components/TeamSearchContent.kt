package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.SearchCategoryGroup
import com.example.domain.model.TeamSearchResult
import com.example.ui.theme.TeamColorUtils

@Composable
fun TeamSearchContent(
  searchQuery: String,
  isSearching: Boolean,
  results: List<SearchCategoryGroup>,
  onToggleTeamFollow: (TeamSearchResult) -> Unit,
  modifier: Modifier = Modifier,
) {
  val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  Column(modifier = modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    if (isSearching) {
      LinearProgressIndicator(
        modifier = Modifier.fillMaxWidth().testTag("search_loading_indicator"),
      )
    }

    val trimmed = searchQuery.trim()
    when {
      trimmed.length < 2 -> {
        // Never show a list of all sports, leagues, and teams when nothing is searched for
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
          modifier =
            Modifier.fillMaxSize()
              .widthIn(max = 480.dp)
              .padding(32.dp)
              .testTag("search_empty_prompt"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp),
          )
          Spacer(modifier = Modifier.height(16.dp))
          Text(
            text = stringResource(R.string.search_prompt_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = stringResource(R.string.search_prompt_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      }

      !isSearching && results.isEmpty() -> {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
          modifier = Modifier.fillMaxSize().padding(32.dp).testTag("search_no_results"),
        ) {
          Text(
            text = stringResource(R.string.search_no_results, trimmed),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      }

      else -> {
        LazyColumn(
          contentPadding =
            PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 12.dp + bottomInset),
          verticalArrangement = Arrangement.spacedBy(16.dp),
          modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("search_results_list"),
        ) {
          results.forEach { sportGroup ->
            item(key = "sport_${sportGroup.sportName}") {
              Text(
                text = sportGroup.sportName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
              )
            }
            sportGroup.leagues.forEach { leagueGroup ->
              item(key = "league_${sportGroup.sportName}_${leagueGroup.leagueName}") {
                Surface(
                  shape = MaterialTheme.shapes.medium,
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                      text = leagueGroup.leagueName,
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    leagueGroup.teams.forEachIndexed { index, team ->
                      SearchTeamRow(
                        team = team,
                        onClick = { onToggleTeamFollow(team) },
                      )
                      if (index < leagueGroup.teams.lastIndex) {
                        HorizontalDivider(
                          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                          modifier = Modifier.padding(horizontal = 16.dp),
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SearchTeamRow(
  team: TeamSearchResult,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent =
    TeamColorUtils.parseTeamColor(
      hex = team.primaryColorHex,
      fallback = MaterialTheme.colorScheme.primary,
    )

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .testTag("search_team_row_${team.id}"),
  ) {
    TeamLogoBadge(
      logoUrl = team.logoUrl,
      teamName = team.name,
      accentColor = accent,
      size = 38.dp,
      primaryHex = team.primaryColorHex,
      alternateHex = team.alternateColorHex,
      parentSurfaceColor = MaterialTheme.colorScheme.surfaceContainerLow,
    )
    Spacer(modifier = Modifier.width(14.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = team.name,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = "${team.abbreviation} • ${team.leagueDisplayName}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Icon(
      imageVector = if (team.isFollowed) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
      contentDescription =
        if (team.isFollowed) {
          stringResource(R.string.cd_remove_team, team.name)
        } else {
          stringResource(R.string.cd_add_team)
        },
      tint =
        if (team.isFollowed) {
          MaterialTheme.colorScheme.primary
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
      modifier = Modifier.size(26.dp),
    )
  }
}
