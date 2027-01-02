package com.dculus.tepal.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings.ACTION_REQUEST_MANAGE_MEDIA
import android.text.format.Formatter
import android.widget.Toast
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.data.Settings
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.describe.DescribeState
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.stats.ConsentChoices
import com.dculus.tepal.core.stats.PRIVACY_POLICY_URL
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.core.ui.ConfirmSheet
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.openAppSettings
import com.dculus.tepal.core.ui.ThemeSheet
import com.dculus.tepal.core.ui.label
import com.dculus.tepal.core.ui.rememberAccessRequest

private const val SOURCE_URL = "https://github.com/dculussoftwares/tepal"

/** What the screen shows. [managesMedia] is null where Android has no such setting. */
internal data class SettingsUi(
    val settings: Settings,
    val access: PhotoAccess,
    val managesMedia: Boolean?,
    val version: String,
    val choices: ConsentChoices = ConsentChoices(),
    val faces: FacesLine = FacesLine(),
    /** The space the download for text in photos takes, 0 without one. */
    val textBytes: Long = 0,
    val describe: DescribeState = DescribeState.Unknown,
)

internal data class SettingsActions(
    val onBack: () -> Unit = {},
    val onChangeAccess: () -> Unit = {},
    val onWhatsApp: (Boolean) -> Unit = {},
    val onOpenBin: () -> Unit = {},
    val onManageMedia: () -> Unit = {},
    val onTheme: (ThemeChoice) -> Unit = {},
    val onStatistics: (Boolean) -> Unit = {},
    val onCrashReports: (Boolean) -> Unit = {},
    val onSource: () -> Unit = {},
    val onPrivacy: () -> Unit = {},
    val onLicences: () -> Unit = {},
    val onFaces: () -> Unit = {},
    val onHidden: () -> Unit = {},
    val onRemoveText: () -> Unit = {},
    val onDescribe: () -> Unit = {},
)

@Composable
internal fun SettingsScreen(
    onBack: () -> Unit,
    onOpenBin: () -> Unit,
    onLicences: () -> Unit,
    /** The introduction to face groups. */
    onOpenPeople: () -> Unit,
    onOpenPeopleSettings: () -> Unit,
    onOpenHidden: () -> Unit,
    onDescribe: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val choices by viewModel.choices.collectAsStateWithLifecycle()
    val access by viewModel.access.collectAsStateWithLifecycle()
    val faces by viewModel.faces.collectAsStateWithLifecycle()
    val textBytes by viewModel.textBytes.collectAsStateWithLifecycle()
    val describe by viewModel.describe.collectAsStateWithLifecycle()
    var managesMedia by remember { mutableStateOf(context.managesMedia()) }
    val request = rememberAccessRequest(viewModel::onAccessMayHaveChanged, context::openAppSettings)
    LifecycleResumeEffect(viewModel) {
        // Both may have been changed in Android's settings while we were away.
        viewModel.onAccessMayHaveChanged()
        viewModel.lookForTextModels()
        managesMedia = context.managesMedia()
        onPauseOrDispose {}
    }
    val version = remember(context) { context.versionName() }
    SettingsContent(
        ui = SettingsUi(settings ?: return, access, managesMedia, version, choices, faces, textBytes, describe),
        actions = SettingsActions(
            onBack = onBack,
            // With full access Android's dialog has nothing to offer; only its settings can reduce it.
            onChangeAccess = if (access == PhotoAccess.All) context::openAppSettings else request.ask,
            onWhatsApp = viewModel::setWhatsAppInPhotos,
            onOpenBin = onOpenBin,
            onManageMedia = context::openManageMedia,
            onTheme = viewModel::setTheme,
            onStatistics = viewModel::setUsageStatistics,
            onCrashReports = viewModel::setCrashReports,
            onSource = { context.openWeb(SOURCE_URL) },
            onPrivacy = { context.openWeb(PRIVACY_POLICY_URL) },
            onLicences = onLicences,
            onFaces = if (faces.state is FacesState.On) onOpenPeopleSettings else onOpenPeople,
            onHidden = onOpenHidden,
            onRemoveText = {
                viewModel.removeTextModels {
                    Toast.makeText(context, R.string.phototext_remove_failed, Toast.LENGTH_SHORT).show()
                }
            },
            onDescribe = onDescribe,
        ),
    )
}

@Composable
internal fun SettingsContent(
    ui: SettingsUi,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    var removingText by rememberSaveable { mutableStateOf(false) }
    var choosingTheme by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxSize()) {
        SubPageHeader(stringResource(R.string.settings_title), actions.onBack)
        Column(
            verticalArrangement = Arrangement.Top,
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = TepalSizes.Space28),
        ) {
            SettingsCard {
                SettingsRow(
                    stringResource(R.string.settings_access),
                    stringResource(ui.access.label),
                    stringResource(R.string.settings_change),
                    actions.onChangeAccess,
                )
                RowDivider()
                SwitchRow(
                    stringResource(R.string.settings_whatsapp),
                    stringResource(R.string.settings_whatsapp_hint),
                    ui.settings.whatsAppInPhotos,
                    actions.onWhatsApp,
                )
                RowDivider()
                SettingsRow(
                    stringResource(R.string.settings_bin),
                    stringResource(R.string.settings_bin_hint),
                    stringResource(R.string.settings_open),
                    actions.onOpenBin,
                )
                ui.managesMedia?.let { allowed ->
                    RowDivider()
                    SwitchRow(
                        stringResource(R.string.settings_manage_media),
                        stringResource(R.string.settings_manage_media_hint),
                        allowed,
                    ) { actions.onManageMedia() }
                }
            }
            SectionTitle(stringResource(R.string.settings_people))
            SettingsCard {
                SettingsRow(
                    stringResource(R.string.settings_faces),
                    facesText(ui.faces),
                    stringResource(R.string.settings_open),
                    actions.onFaces,
                )
            }
            SectionTitle(stringResource(R.string.tab_search))
            SettingsCard {
                SettingsRow(
                    stringResource(R.string.describe_title),
                    describeText(ui.describe),
                    stringResource(R.string.settings_open),
                    actions.onDescribe,
                )
            }
            SectionTitle(stringResource(R.string.settings_app))
            SettingsCard {
                SettingsRow(
                    stringResource(R.string.theme_title),
                    stringResource(ui.settings.theme.label),
                    stringResource(R.string.settings_change),
                ) { choosingTheme = true }
                RowDivider()
                SettingsRow(
                    stringResource(R.string.memories_hidden),
                    action = stringResource(R.string.settings_open),
                    onClick = actions.onHidden,
                )
                if (ui.textBytes > 0) {
                    RowDivider()
                    SettingsRow(
                        stringResource(R.string.phototext_settings),
                        stringResource(
                            R.string.phototext_settings_space,
                            Formatter.formatShortFileSize(LocalContext.current, ui.textBytes),
                        ),
                        stringResource(R.string.phototext_remove),
                    ) { removingText = true }
                }
            }
            SectionTitle(stringResource(R.string.settings_sent))
            SettingsCard {
                SwitchRow(
                    stringResource(R.string.consent_statistics),
                    stringResource(R.string.consent_statistics_detail),
                    ui.choices.usageStatistics,
                    actions.onStatistics,
                )
                RowDivider()
                SwitchRow(
                    stringResource(R.string.consent_crashes),
                    stringResource(R.string.consent_crashes_detail),
                    ui.choices.crashReports,
                    actions.onCrashReports,
                )
            }
            SectionTitle(stringResource(R.string.settings_about))
            SettingsCard {
                SettingsRow(stringResource(R.string.settings_version), ui.version)
                RowDivider()
                SettingsRow(
                    stringResource(R.string.settings_source),
                    stringResource(R.string.settings_source_hint),
                    stringResource(R.string.settings_open),
                    actions.onSource,
                )
                RowDivider()
                SettingsRow(
                    stringResource(R.string.settings_privacy),
                    stringResource(R.string.settings_privacy_hint),
                    stringResource(R.string.settings_open),
                    actions.onPrivacy,
                )
                RowDivider()
                SettingsRow(
                    stringResource(R.string.settings_licence),
                    stringResource(R.string.settings_licence_value),
                )
                RowDivider()
                SettingsRow(
                    stringResource(R.string.settings_licences),
                    stringResource(R.string.settings_licences_hint),
                    stringResource(R.string.settings_see),
                    actions.onLicences,
                )
            }
        }
    }
    if (removingText) {
        ConfirmSheet(
            title = stringResource(R.string.phototext_remove_title),
            message = stringResource(R.string.phototext_remove_body),
            confirm = stringResource(R.string.phototext_remove),
            cancel = stringResource(R.string.phototext_cancel),
            onConfirm = {
                removingText = false
                actions.onRemoveText()
            },
            onDismiss = { removingText = false },
        )
    }
    if (choosingTheme) {
        ThemeSheet(
            selected = ui.settings.theme,
            onSelect = {
                choosingTheme = false
                actions.onTheme(it)
            },
            onDismiss = { choosingTheme = false },
        )
    }
}

/** Null, so no line at all, until the settings behind it have been read. */
@Composable
private fun facesText(faces: FacesLine): String? = when (faces.state) {
    FacesState.Unknown -> null
    FacesState.Off -> stringResource(R.string.settings_faces_off)
    is FacesState.Getting -> stringResource(R.string.settings_faces_getting)
    is FacesState.GetFailed -> stringResource(R.string.settings_faces_failed)
    is FacesState.On -> when (faces.named) {
        null -> stringResource(R.string.settings_faces_on)
        0 -> stringResource(R.string.settings_faces_none_named)
        else -> pluralStringResource(R.plurals.settings_faces_named, faces.named, faces.named)
    }
}

@Composable
private fun describeText(state: DescribeState): String? = when (state) {
    DescribeState.Unknown -> null
    DescribeState.Off -> stringResource(R.string.describe_settings_off)
    is DescribeState.Getting -> stringResource(
        if (state.pack is PackState.Failed) R.string.describe_settings_failed else R.string.describe_getting,
    )
    is DescribeState.On ->
        if (state.activity == DescribeState.On.Activity.Done) stringResource(R.string.describe_settings_on)
        else pluralStringResource(R.plurals.describe_checked_of, state.total, state.checked, state.total)
}

private val PhotoAccess.label: Int
    get() = when (this) {
        PhotoAccess.All -> R.string.settings_access_all
        PhotoAccess.Partial -> R.string.settings_access_some
        PhotoAccess.None -> R.string.settings_access_none
    }

private fun Context.managesMedia(): Boolean? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaStore.canManageMedia(this) else null

private fun Context.openManageMedia() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    open(Intent(ACTION_REQUEST_MANAGE_MEDIA, Uri.fromParts("package", packageName, null)), R.string.settings_no_screen)
}

private fun Context.openWeb(url: String) =
    open(Intent(Intent.ACTION_VIEW, url.toUri()), R.string.settings_no_browser)

private fun Context.open(intent: Intent, failure: Int) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, failure, Toast.LENGTH_SHORT).show()
    }
}

private fun Context.versionName(): String = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
