package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.SportsBallTheme

@Composable
fun SportsBallHeader(
  isSearchActive: Boolean,
  searchQuery: String,
  notificationsActive: Boolean = false,
  onOpenNotifications: () -> Unit = {},
  onOpenSearch: () -> Unit,
  onCloseSearch: () -> Unit,
  onQueryChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    modifier = modifier.fillMaxWidth().statusBarsPadding(),
  ) {
    AnimatedContent(
      targetState = isSearchActive,
      transitionSpec = {
        (fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMedium)) +
          scaleIn(initialScale = 0.96f, animationSpec = spring(stiffness = Spring.StiffnessMedium)))
          .togetherWith(fadeOut(animationSpec = spring(stiffness = Spring.StiffnessHigh)))
      },
      label = "header_search_transition",
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    ) { searchMode ->
      if (!searchMode) {
        Row(
          modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.header_my_teams),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).testTag("header_title"),
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            IconButton(
              onClick = onOpenNotifications,
              modifier = Modifier.testTag("notification_settings_button"),
            ) {
              Icon(
                imageVector =
                  if (notificationsActive) {
                    Icons.Rounded.NotificationsActive
                  } else {
                    Icons.Outlined.Notifications
                  },
                contentDescription = stringResource(R.string.cd_notification_settings),
                tint =
                  if (notificationsActive) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  },
                modifier = Modifier.size(24.dp),
              )
            }
            FilledTonalIconButton(
              onClick = onOpenSearch,
              colors =
                IconButtonDefaults.filledTonalIconButtonColors(
                  containerColor = MaterialTheme.colorScheme.primaryContainer,
                  contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
              modifier = Modifier.testTag("add_team_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.cd_add_team),
                modifier = Modifier.size(24.dp),
              )
            }
          }
        }
      } else {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
          runCatching { focusRequester.requestFocus() }
        }
        Surface(
          shape = MaterialTheme.shapes.extraLarge,
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("search_bar_container"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(22.dp),
            )
            BasicTextField(
              value = searchQuery,
              onValueChange = onQueryChange,
              singleLine = true,
              textStyle =
                MaterialTheme.typography.bodyLarge.copy(
                  color = MaterialTheme.colorScheme.onSurface
                ),
              cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions = KeyboardActions(onSearch = {}),
              decorationBox = { innerTextField ->
                if (searchQuery.isEmpty()) {
                  Text(
                    text = stringResource(R.string.search_hint_find_team),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                innerTextField()
              },
              modifier =
                Modifier.weight(1f)
                  .padding(horizontal = 12.dp, vertical = 14.dp)
                  .focusRequester(focusRequester)
                  .testTag("search_team_input"),
            )
            IconButton(
              onClick = onCloseSearch,
              modifier = Modifier.testTag("close_search_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.cd_close_search),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun HeaderDefaultPreview() {
  SportsBallTheme {
    SportsBallHeader(
      isSearchActive = false,
      searchQuery = "",
      onOpenSearch = {},
      onCloseSearch = {},
      onQueryChange = {},
    )
  }
}

@Preview(showBackground = true)
@Composable
private fun HeaderSearchPreview() {
  SportsBallTheme {
    SportsBallHeader(
      isSearchActive = true,
      searchQuery = "",
      onOpenSearch = {},
      onCloseSearch = {},
      onQueryChange = {},
    )
  }
}
