package com.dculus.tepal.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun LicencesScreen(onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val licences by produceState<Result<List<Licence>>?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { context.readLicences() } }
    }
    LicencesContent(licences, onBack)
}

@Composable
internal fun LicencesContent(licences: Result<List<Licence>>?, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        SubPageHeader(stringResource(R.string.licences_title), onBack)
        if (licences?.isFailure == true) {
            Text(
                stringResource(R.string.licences_failed),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(TepalSizes.ScreenPadding),
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(
                start = TepalSizes.ScreenPadding,
                end = TepalSizes.ScreenPadding,
                bottom = TepalSizes.Space28,
            ),
            verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
        ) {
            items(licences?.getOrNull().orEmpty(), key = { it.id }) { LicenceCard(it) }
        }
    }
}

@Composable
private fun LicenceCard(licence: Licence) {
    var open by rememberSaveable { mutableStateOf(false) }
    val resources = LocalResources.current
    val action = stringResource(if (open) R.string.licences_hide else R.string.licences_show)
    Surface(
        shape = RoundedCornerShape(TepalRadii.LargeTile),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier
                .clickable(onClickLabel = action, role = Role.Button) { open = !open }
                .heightIn(min = TepalSizes.MinTouchTarget)
                .padding(horizontal = TepalSizes.Space20, vertical = TepalSizes.Space10),
        ) {
            Text(licence.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                licence.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (open) {
                val none = stringResource(R.string.licences_no_text)
                val text by produceState("", licence.licenceText) {
                    value = licence.licenceText?.let { id ->
                        withContext(Dispatchers.IO) {
                            resources.openRawResource(id).bufferedReader().use { it.readText() }
                        }
                    } ?: none
                }
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = TepalSizes.Space12),
                )
            }
        }
    }
}
