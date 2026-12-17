package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.notifications.LiveActivityStyle
import com.example.notifications.NotificationSettingsState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsSheet(
  settings: NotificationSettingsState,
  hasNotificationPermission: Boolean,
  showPromotedSettingsPrompt: Boolean,
  onDismiss: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onOpenLiveUpdateSettings: () -> Unit,
  onToggleScoreAlerts: (Boolean) -> Unit,
  onToggleLiveActivity: (Boolean) -> Unit,
  onSelectLiveStyle: (LiveActivityStyle) -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp)
          .navigationBarsPadding()
          .testTag("notification_settings_sheet"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(
          imageVector = Icons.Rounded.NotificationsActive,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = stringResource(R.string.sheet_notifications_title),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      if (!hasNotificationPermission) {
        Spacer(modifier = Modifier.height(14.dp))
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier.fillMaxWidth().testTag("notification_permission_banner"),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Text(
              text = stringResource(R.string.sheet_permission_needed),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(modifier = Modifier.height(10.dp))
            FilledTonalButton(
              onClick = onRequestNotificationPermission,
              colors =
                ButtonDefaults.filledTonalButtonColors(
                  containerColor = MaterialTheme.colorScheme.error,
                  contentColor = MaterialTheme.colorScheme.onError,
                ),
              modifier = Modifier.testTag("grant_notification_permission_button"),
            ) {
              Text(text = stringResource(R.string.action_allow_notifications))
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      // Score change alerts toggle
      NotificationToggleRow(
        title = stringResource(R.string.sheet_score_alerts_title),
        subtitle = stringResource(R.string.sheet_score_alerts_subtitle),
        checked = settings.scoreAlertsEnabled,
        onCheckedChange = onToggleScoreAlerts,
        switchTestTag = "switch_score_alerts",
      )

      Spacer(modifier = Modifier.height(14.dp))

      // Live Activity toggle
      NotificationToggleRow(
        title = stringResource(R.string.sheet_live_activity_title),
        subtitle = stringResource(R.string.sheet_live_activity_subtitle),
        checked = settings.liveActivityEnabled,
        onCheckedChange = onToggleLiveActivity,
        switchTestTag = "switch_live_activity",
      )

      Spacer(modifier = Modifier.height(18.dp))

      // Live Activity style selector
      Text(
        text = stringResource(R.string.sheet_live_style_label),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(8.dp))

      val styles = LiveActivityStyle.entries
      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        styles.forEachIndexed { index, style ->
          val label =
            when (style) {
              LiveActivityStyle.FULL_GAME_CARD -> stringResource(R.string.sheet_live_style_full_card)
              LiveActivityStyle.PROMOTED_LIVE_UPDATE ->
                stringResource(R.string.sheet_live_style_status_chip)
            }
          SegmentedButton(
            selected = settings.liveActivityStyle == style,
            onClick = { onSelectLiveStyle(style) },
            shape = SegmentedButtonDefaults.itemShape(index = index, count = styles.size),
            modifier = Modifier.testTag("live_style_${style.name}"),
          ) {
            Text(text = label, maxLines = 1)
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text =
          when (settings.liveActivityStyle) {
            LiveActivityStyle.FULL_GAME_CARD ->
              stringResource(R.string.sheet_live_style_full_card_hint)
            LiveActivityStyle.PROMOTED_LIVE_UPDATE ->
              stringResource(R.string.sheet_live_style_chip_hint)
          },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (showPromotedSettingsPrompt && settings.liveActivityStyle == LiveActivityStyle.PROMOTED_LIVE_UPDATE) {
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.secondaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Text(
              text = stringResource(R.string.sheet_promoted_disabled),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(modifier = Modifier.height(8.dp))
            FilledTonalButton(onClick = onOpenLiveUpdateSettings) {
              Text(text = stringResource(R.string.action_enable_live_updates))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun NotificationToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  switchTestTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(switchTestTag),
    )
  }
}
