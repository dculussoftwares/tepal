package com.dculus.tepal.feature.search

import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.describe.DescribeState
import com.dculus.tepal.core.describe.DescribeState.On.Activity
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.core.models.PackState.Failed.Reason
import com.dculus.tepal.core.models.PackState.Getting.Wait
import com.dculus.tepal.core.ui.ConfirmSheet
import com.dculus.tepal.core.ui.HeroProgress
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.NoticeBar
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalDescribeSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import kotlin.math.roundToInt

private const val BYTES_PER_MB = 1_000_000.0

/** What the page about search by description shows besides its state. */
internal data class DescribeUi(
    val state: DescribeState,
    val onlyWhileCharging: Boolean = true,
    /** Null until counted. */
    val spaceUsed: Long? = null,
    /** Turning off could not delete everything. */
    val deleteFailed: Boolean = false,
    val partial: Boolean = false,
    val turningOff: Boolean = false,
)

internal class DescribeActions(
    val onBack: () -> Unit = {},
    val onTurnOn: () -> Unit = {},
    val onTurnOff: () -> Unit = {},
    val onConfirmDownload: () -> Unit = {},
    val onOnlyWhileCharging: (Boolean) -> Unit = {},
    val onNoticeSeen: () -> Unit = {},
)

/** One page for all of it: asks first, then the download, then the progress with the few settings there are. */
@Composable
internal fun DescribePage(model: DescribeViewModel, onBack: () -> Unit) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val checked = (ui.state as? DescribeState.On)?.checked
    LaunchedEffect(checked) { model.countSpace() }
    DescribeContent(
        ui,
        DescribeActions(
            onBack = onBack,
            onTurnOn = model::turnOn,
            onTurnOff = { model.turnOff(onBack) },
            onConfirmDownload = { activity?.let(model::confirmDownload) },
            onOnlyWhileCharging = model::setOnlyWhileCharging,
            onNoticeSeen = model::noticeSeen,
        ),
    )
}

@Composable
internal fun DescribeContent(ui: DescribeUi, actions: DescribeActions) {
    val state = ui.state
    if (state == DescribeState.Off && !ui.deleteFailed && !ui.turningOff) return Intro(actions.onTurnOn, actions.onBack)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding()) {
            Column(Modifier.fillMaxSize()) {
                SubPageHeader(title = stringResource(R.string.describe_title), onBack = actions.onBack)
                when (state) {
                    DescribeState.Unknown, DescribeState.Off -> LoadingPage()
                    is DescribeState.Getting -> when (val pack = state.pack) {
                        is PackState.Failed -> GetFailed(pack.reason, actions.onTurnOn)
                        is PackState.Getting -> Getting(pack, actions.onConfirmDownload)
                        PackState.Missing, PackState.Ready -> Getting(PackState.Getting(0, 0), actions.onConfirmDownload)
                    }
                    is DescribeState.On -> On(state, ui, actions)
                }
            }
            if (ui.deleteFailed) {
                NoticeBar(
                    text = stringResource(R.string.describe_off_failed),
                    onTimeout = actions.onNoticeSeen,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = TepalSizes.ContentMaxWidth)
                        .padding(horizontal = TepalSizes.Space16, vertical = TepalSizes.Space24),
                )
            }
        }
    }
}

/** Says what it is and asks before anything is read or downloaded. */
@Composable
private fun Intro(onTurnOn: () -> Unit, onBack: () -> Unit) {
    val palette = LocalTepalPalette.current
    Surface(Modifier.fillMaxSize(), color = palette.hero, contentColor = palette.onHero) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            val height = maxHeight
            // At least a screen tall, so the card sits at the foot when there is room.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = height),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(start = TepalSizes.Space8, top = TepalSizes.TitlePaddingTop)) {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.describe_back))
                        }
                    }
                    Pictures()
                    Example()
                    Text(
                        stringResource(R.string.describe_card_title),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = TepalDescribeSizes.IntroTitle,
                            lineHeight = TepalDescribeSizes.IntroTitleLineHeight,
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .padding(top = TepalSizes.Space16, start = TepalSizes.Space28, end = TepalSizes.Space28)
                            .semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.describe_intro_body),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(
                            top = TepalSizes.Space8,
                            start = TepalSizes.Space28,
                            end = TepalSizes.Space28,
                        ),
                    )
                }
                RowsCard(Modifier.padding(TepalSizes.ScreenPadding)) {
                    Point(R.drawable.ic_people_phone, R.string.describe_intro_stays, R.string.describe_intro_stays_hint)
                    RowLine()
                    Point(
                        R.drawable.ic_people_download,
                        R.string.describe_intro_download,
                        R.string.describe_intro_download_hint,
                    )
                    RowLine()
                    Point(
                        R.drawable.ic_describe_clock,
                        R.string.describe_intro_checks,
                        R.string.describe_intro_checks_hint,
                    )
                    PillButton(
                        stringResource(R.string.describe_turn_on),
                        onTurnOn,
                        Modifier.fillMaxWidth().padding(top = TepalSizes.Space8),
                    )
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth().heightIn(min = TepalSizes.MinTouchTarget),
                    ) {
                        Text(
                            stringResource(R.string.describe_not_now),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        }
    }
}

/** Three cards standing in for photos: none are looked at before the person agrees. */
@Composable
private fun Pictures() {
    val aside = TepalDescribeSizes.PictureAside
    val tilt = TepalDescribeSizes.PICTURE_TILT
    Row(
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.padding(top = TepalSizes.Space16).fillMaxWidth().clearAndSetSemantics {},
    ) {
        Picture(R.drawable.ic_theme_day, Modifier.offset(x = aside, y = TepalSizes.Space20).rotate(-tilt))
        Picture(R.drawable.ic_viewer_image, Modifier.zIndex(1f))
        Picture(R.drawable.ic_people_person, Modifier.offset(x = -aside, y = TepalSizes.Space20).rotate(tilt))
    }
}

@Composable
private fun Picture(@DrawableRes icon: Int, modifier: Modifier) {
    val shape = RoundedCornerShape(TepalRadii.IconBox)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(TepalDescribeSizes.PictureWidth, TepalDescribeSizes.PictureHeight)
            .background(MaterialTheme.colorScheme.secondaryContainer, shape)
            .border(TepalDescribeSizes.PictureEdge, MaterialTheme.colorScheme.surfaceContainer, shape),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(TepalDescribeSizes.PictureIcon),
        )
    }
}

/** Looks like the search box with words in it, and is only a picture of it. */
@Composable
private fun Example() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(top = TepalSizes.Space28, start = TepalSizes.Space28, end = TepalSizes.Space28)
            .widthIn(max = TepalDescribeSizes.ExampleWidth)
            .fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space10),
            modifier = Modifier
                .heightIn(min = TepalDescribeSizes.ExampleHeight)
                .padding(horizontal = TepalSizes.Space16, vertical = TepalSizes.Space8),
        ) {
            Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(TepalDescribeSizes.RowIcon))
            Text(stringResource(R.string.describe_intro_example), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun Getting(pack: PackState.Getting, onConfirm: () -> Unit) {
    val (title, body) = when (pack.wait) {
        Wait.None -> R.string.describe_getting to R.string.describe_getting_body
        Wait.Wifi -> R.string.describe_wait_wifi to R.string.describe_wait_wifi_body
        Wait.Confirmation -> R.string.describe_wait_confirm to R.string.describe_wait_confirm_body
    }
    MessagePage {
        val done = pack.downloadedBytes
        val total = pack.totalBytes
        HeroProgress(
            title = stringResource(title),
            number = stringResource(R.string.describe_getting_mb, (done / BYTES_PER_MB).roundToInt()),
            of = if (total > 0) stringResource(R.string.describe_getting_of, (total / BYTES_PER_MB).roundToInt()) else "",
            fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null,
        )
        Body(stringResource(body), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (pack.wait == Wait.Confirmation) {
            PillButton(stringResource(R.string.describe_confirm_download), onConfirm, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun GetFailed(reason: Reason, onRetry: () -> Unit) {
    val (title, body) = when (reason) {
        Reason.NoSpace -> R.string.describe_failed_space_title to R.string.describe_failed_space_body
        Reason.NoNetwork -> R.string.describe_failed_network_title to R.string.describe_failed_network_body
        Reason.NotFromPlay -> R.string.describe_failed_play_title to R.string.describe_failed_play_body
        Reason.Other -> R.string.describe_failed_other_title to R.string.describe_failed_other_body
    }
    MessagePage {
        MessageCard(R.drawable.ic_people_download, stringResource(title), stringResource(body)) {
            // Trying again cannot change where this copy came from.
            if (reason != Reason.NotFromPlay) {
                PillButton(stringResource(R.string.describe_try_again), onRetry, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun On(state: DescribeState.On, ui: DescribeUi, actions: DescribeActions) {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableStateOf(false) }
    MessagePage {
        HeroProgress(
            title = stringResource(
                when (state.activity) {
                    Activity.Running -> R.string.describe_running
                    Activity.WaitingForFaces -> R.string.describe_waiting_faces
                    Activity.WaitingForCharger -> R.string.describe_waiting_charger
                    Activity.WaitingForBattery -> R.string.describe_waiting_battery
                    Activity.Done -> R.string.describe_done
                },
            ),
            number = "%,d".format(LocalConfiguration.current.locales[0], state.checked),
            of = stringResource(R.string.describe_of, state.total),
            fraction = if (state.total == 0) 1f else state.checked.toFloat() / state.total,
        )
        Body(
            stringResource(
                when {
                    state.activity == Activity.Done -> R.string.describe_done_body
                    ui.onlyWhileCharging -> R.string.describe_leave_charging
                    else -> R.string.describe_leave_battery
                },
            ),
        )
        if (ui.partial) Body(stringResource(R.string.describe_partial))
        RowsCard {
            ChargingRow(ui.onlyWhileCharging, actions.onOnlyWhileCharging)
            RowLine()
            CardRow(
                stringResource(R.string.describe_space),
                ui.spaceUsed?.let { Formatter.formatShortFileSize(context, it) }.orEmpty(),
                Modifier.semantics(mergeDescendants = true) {},
            )
            RowLine()
            CardRow(
                stringResource(R.string.describe_off),
                stringResource(R.string.describe_off_hint),
                Modifier.clickable(role = Role.Button) { asking = true },
            )
        }
    }
    if (asking) {
        ConfirmSheet(
            title = stringResource(R.string.describe_off_title),
            message = stringResource(R.string.describe_off_body),
            confirm = stringResource(R.string.describe_off_confirm),
            cancel = stringResource(R.string.describe_cancel),
            onConfirm = {
                asking = false
                actions.onTurnOff()
            },
            onDismiss = { asking = false },
            destructive = true,
        )
    }
}

@Composable
private fun Body(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .widthIn(max = TepalSizes.ContentMaxWidth)
            .fillMaxWidth()
            .padding(horizontal = TepalSizes.Space4),
    )
}

@Composable
private fun RowsCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.widthIn(max = TepalSizes.ContentMaxWidth).fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = TepalSizes.Space20, vertical = TepalSizes.Space8)) { content() }
    }
}

@Composable
private fun RowLine() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun Point(@DrawableRes icon: Int, @StringRes title: Int, @StringRes hint: Int) {
    CardRow(
        stringResource(title),
        stringResource(hint),
        Modifier.semantics(mergeDescendants = true) {},
        start = { CircledIcon(icon, TepalDescribeSizes.RowCircle) },
    )
}

@Composable
private fun ChargingRow(checked: Boolean, onToggle: (Boolean) -> Unit) {
    val switchOff = LocalTepalPalette.current.switchOff
    CardRow(
        stringResource(R.string.describe_charging),
        stringResource(R.string.describe_charging_hint),
        Modifier.toggleable(checked, role = Role.Switch, onValueChange = onToggle),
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

@Composable
private fun CardRow(
    title: String,
    hint: String,
    modifier: Modifier,
    start: @Composable () -> Unit = {},
    end: @Composable () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = TepalDescribeSizes.RowHeight)
            .padding(vertical = TepalSizes.Space8),
    ) {
        start()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        end()
    }
}

/** Decoration beside words that say the same. */
@Composable
internal fun CircledIcon(@DrawableRes icon: Int, size: Dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(TepalDescribeSizes.RowIcon),
        )
    }
}
