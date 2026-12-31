package com.dculus.tepal.feature.people

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.ui.ConfirmSheet
import com.dculus.tepal.core.ui.FaceImage
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalPeopleSizes
import com.dculus.tepal.core.ui.TepalSizes

@Composable
internal fun PeopleSettingsScreen(
    state: FacesState,
    index: FaceIndex,
    onlyWhileCharging: Boolean,
    spaceUsed: Long?,
    onBack: () -> Unit,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
    onOnlyWhileCharging: (Boolean) -> Unit,
    onHidden: () -> Unit,
    onProgress: () -> Unit,
) {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableStateOf(false) }
    val on = state != FacesState.Off
    Column(Modifier.fillMaxSize()) {
        SubPageHeader(title = stringResource(R.string.people_settings), onBack = onBack)
        if (state == FacesState.Unknown) {
            LoadingPage(text = stringResource(R.string.people_loading))
            return@Column
        }
        MessagePage {
            PeopleCard {
                Toggle(
                    stringResource(R.string.people_group_switch),
                    stringResource(if (on) R.string.people_group_on else R.string.people_group_off),
                    checked = on,
                ) { wanted -> if (wanted) onTurnOn() else asking = true }
                if (on) {
                    RowLine()
                    Toggle(
                        stringResource(R.string.people_charging_switch),
                        stringResource(R.string.people_charging_hint),
                        onlyWhileCharging,
                        onOnlyWhileCharging,
                    )
                    RowLine()
                    val hidden = index.hidden.size
                    PeopleRow(
                        title = stringResource(R.string.people_hidden),
                        hint = if (hidden == 0) {
                            stringResource(R.string.people_hidden_none)
                        } else {
                            pluralStringResource(R.plurals.people_hidden_count, hidden, hidden)
                        },
                        onClick = if (hidden == 0) null else onHidden,
                        end = if (hidden == 0) null else ({ Link(stringResource(R.string.people_hidden_see)) }),
                    )
                }
            }
            if (on) {
                SectionHeader(stringResource(R.string.people_on_phone), Modifier.padding(horizontal = TepalSizes.Space4))
                PeopleCard {
                    if (state is FacesState.On) {
                        PeopleRow(
                            title = stringResource(R.string.people_checked),
                            hint = stringResource(R.string.people_checked_value, state.checked, state.total),
                            onClick = onProgress.takeIf { state.activity != FacesState.On.Activity.Done },
                        )
                        RowLine()
                    }
                    PeopleRow(
                        title = stringResource(R.string.people_space),
                        hint = spaceUsed?.let { Formatter.formatShortFileSize(context, it) },
                    )
                }
            }
            Text(
                stringResource(R.string.people_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TepalSizes.Space4),
            )
        }
    }
    if (asking) {
        val names = index.named.size + index.hidden.count { it.name != null }
        ConfirmSheet(
            title = stringResource(R.string.people_off_title),
            message = if (names == 0) {
                stringResource(R.string.people_off_body_no_names)
            } else {
                pluralStringResource(R.plurals.people_off_body, names, names)
            },
            confirm = stringResource(R.string.people_off_confirm),
            cancel = stringResource(R.string.people_cancel),
            onConfirm = {
                asking = false
                onTurnOff()
            },
            onDismiss = { asking = false },
            destructive = true,
        )
    }
}

@Composable
private fun Link(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
}

@Composable
private fun Toggle(title: String, hint: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    val switchOff = LocalTepalPalette.current.switchOff
    PeopleRow(
        title = title,
        hint = hint,
        modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = onToggle),
        end = {
            // The row is the control, so the switch takes no clicks or focus of its own.
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = TepalColors.Surface,
                    checkedTrackColor = TepalColors.HeroGreen,
                    checkedBorderColor = TepalColors.HeroGreen,
                    uncheckedThumbColor = TepalColors.Surface,
                    uncheckedTrackColor = switchOff,
                    uncheckedBorderColor = switchOff,
                ),
            )
        },
    )
}

/** The people left out of the People page, each with a way back. */
@Composable
internal fun HiddenPeopleScreen(hidden: List<Person>, onBack: () -> Unit, onShow: (Person) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        SubPageHeader(title = stringResource(R.string.people_hidden), onBack = onBack)
        if (hidden.isEmpty()) {
            MessagePage {
                MessageCard(
                    R.drawable.ic_people_hide,
                    stringResource(R.string.people_hidden_none),
                    stringResource(R.string.people_hide_hint),
                )
            }
            return@Column
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space8),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(hidden, key = { it.id }) { person ->
                PeopleRow(
                    title = person.name ?: stringResource(R.string.people_no_name),
                    hint = photoCount(person.items.size),
                    start = { FaceImage(person.face, Modifier.size(TepalPeopleSizes.ListFace)) },
                    end = {
                        TextButton(onClick = { onShow(person) }) {
                            Link(stringResource(R.string.people_show_again))
                        }
                    },
                )
                RowLine()
            }
        }
    }
}
