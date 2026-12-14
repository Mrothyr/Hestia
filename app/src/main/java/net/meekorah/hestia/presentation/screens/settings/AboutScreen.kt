package net.meekorah.hestia.presentation.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.meekorah.hestia.R
import net.meekorah.forma.component.FormaMenuTopAppBar
import net.meekorah.hestia.util.getAppVersion
import net.meekorah.forma.component.FormaExpressiveGroup
import net.meekorah.forma.component.FormaListItem
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

private const val GITHUB_URL = "https://github.com/Mrothyr/Hestia"
private const val RELEASES_URL = "$GITHUB_URL/releases"

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun AboutScreen(
    navigator: DestinationsNavigator
) {
    val context = LocalContext.current
    val appInfo = remember { getAppVersion(context) }
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            FormaMenuTopAppBar(
                text = stringResource(R.string.about_title),
                onBackClick = { navigator.navigateUp() }
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // ── App Header ──────────────────────────────────────────────
            item {
                Column(
                    modifier = Modifier
                        .fillParentMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(R.mipmap.ic_launcher_foreground),
                        contentDescription = stringResource(R.string.about_logo_content_desc),
                        modifier = Modifier.size(96.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.about_app_display_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "v${appInfo.first} (${appInfo.second})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.about_copyright),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ── About the App ───────────────────────────────────────────
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.about_app_card_title),
                    icon = Icons.Outlined.Info
                ) {
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.about_app_display_name),
                            supporting = stringResource(R.string.about_app_card_body)
                        )
                    }
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.onboarding_foss_title),
                            supporting = stringResource(R.string.onboarding_foss_body)
                        )
                    }
                }
            }

            // ── Links ───────────────────────────────────────────────────
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.about_source_code),
                    icon = Icons.Outlined.Code
                ) {
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.about_source_code),
                            supporting = stringResource(R.string.about_source_code_supporting),
                            leadingIcon = Icons.Outlined.Code,
                            onClick = {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL))
                                )
                            }
                        )
                    }
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.about_check_updates),
                            supporting = stringResource(R.string.about_current_version, appInfo.first),
                            leadingIcon = Icons.Outlined.NewReleases,
                            onClick = {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_URL))
                                )
                            }
                        )
                    }
                }
            }

            // ── Credits ─────────────────────────────────────────────────
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.contributors_title),
                    icon = Icons.Outlined.People
                ) {
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.contributors_title),
                            supporting = stringResource(R.string.about_contributors_supporting),
                            leadingIcon = Icons.Outlined.Groups
                        )
                    }
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.about_third_party_licenses),
                            supporting = stringResource(R.string.about_third_party_licenses_supporting),
                            leadingIcon = Icons.Outlined.Description
                        )
                    }
                }
            }
        }
    }
}
