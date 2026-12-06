package com.empowerswr.luksave.ui.survey

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.empowerswr.luksave.ui.whatsnew.Bilingual
import kotlinx.coroutines.launch

/**
 * What the survey screens show. Holds the visible list plus the local seen/done flags.
 * [scheme] and [teamIds] are used only to filter on the phone; they are never sent anywhere.
 */
@Stable
class SurveyUiState(private val appContext: Context) {
    var visible by mutableStateOf<List<SurveyItem>>(emptyList())
        private set
    var seen by mutableStateOf(SurveyStore.seen(appContext))
        private set
    var done by mutableStateOf(SurveyStore.done(appContext))
        private set
    var loading by mutableStateOf(true)
        private set
    var offline by mutableStateOf(false)
        private set

    suspend fun refresh(scheme: String?, teamIds: Set<Int>) {
        // Show the saved list straight away, then replace it with the fresh one.
        visible = SurveyLogic.visible(SurveyFeed.cached(appContext).items, scheme, teamIds, System.currentTimeMillis())
        loading = true
        val result = SurveyFeed.fetch(appContext)
        visible = SurveyLogic.visible(result.items, scheme, teamIds, System.currentTimeMillis())
        offline = result.offline
        seen = SurveyStore.seen(appContext)
        done = SurveyStore.done(appContext)
        loading = false
    }

    fun pending(): List<SurveyItem> = SurveyLogic.pending(visible, done)
    fun newCount(): Int = SurveyLogic.newCount(visible, seen, done)

    fun open(context: Context, item: SurveyItem) {
        SurveyStore.markSeen(appContext, item.id)
        seen = SurveyStore.seen(appContext)
        SurveyOpener.open(context, item.id, "bi")
    }

    fun markDone(item: SurveyItem) {
        SurveyStore.markDone(appContext, item.id)
        seen = SurveyStore.seen(appContext)
        done = SurveyStore.done(appContext)
    }
}

@Composable
fun rememberSurveyUiState(scheme: String?, teamIds: Set<Int>): SurveyUiState {
    val context = LocalContext.current.applicationContext
    val state = remember { SurveyUiState(context) }
    LaunchedEffect(scheme, teamIds) { state.refresh(scheme, teamIds) }
    return state
}

private fun Bilingual.both() = "$bi / $en"

@Composable
private fun NewBadge() {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.error) {
        Text(
            SurveyCopy.NEW_BADGE.both(),
            color = MaterialTheme.colorScheme.onError,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

/** One survey: title, blurb, anonymity note, and the buttons. Bislama first, English under it. */
@Composable
fun SurveyRow(item: SurveyItem, state: SurveyUiState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val isDone = item.id in state.done
    val isNew = SurveyLogic.isNew(item.id, state.seen, state.done)
    val opened = item.id in state.seen && !isDone
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.titleBi, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                if (item.titleEn != item.titleBi) {
                    Text(item.titleEn, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (isNew) {
                Spacer(Modifier.width(8.dp))
                NewBadge()
            }
            if (isDone) {
                Icon(Icons.Filled.CheckCircle, contentDescription = SurveyCopy.DONE_LABEL.both(), tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (item.blurbBi.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(item.blurbBi, style = MaterialTheme.typography.bodyMedium)
            if (item.blurbEn.isNotBlank() && item.blurbEn != item.blurbBi) {
                Text(item.blurbEn, style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(4.dp))
        val note = SurveyCopy.note(item)
        Text(note.bi, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        Text(note.en, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        if (isDone) {
            Text(SurveyCopy.DONE_LABEL.both(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = { state.open(context, item) }) { Text(SurveyCopy.OPEN_AGAIN.both()) }
        } else {
            // Buttons stacked full width: the bilingual labels are long and wrap badly side by side.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { state.open(context, item) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (opened) SurveyCopy.OPEN_AGAIN.both() else SurveyCopy.OPEN.both())
                }
                if (opened) {
                    OutlinedButton(onClick = { state.markDone(item) }, modifier = Modifier.fillMaxWidth()) {
                        Text(SurveyCopy.I_DONE.both())
                    }
                }
            }
        }
    }
}

/**
 * Home card: "Yu gat tingting? / Have your say". Shows nothing when there is nothing to do.
 * [scheme] is "palm", "rse" or null; [teamIds] may be empty. Both only filter the list on the phone.
 */
@Composable
fun HaveYourSayHomeCard(
    scheme: String?,
    teamIds: Set<Int>,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state = rememberSurveyUiState(scheme, teamIds)
    val pending = state.pending()
    if (pending.isEmpty()) return
    val shown = pending.take(3)
    Card(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(SurveyCopy.TITLE.bi, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                val n = state.newCount()
                if (n > 0) {
                    Spacer(Modifier.width(8.dp))
                    NewBadge()
                }
            }
            Text(SurveyCopy.TITLE.en, style = MaterialTheme.typography.bodyMedium)
            shown.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider()
                SurveyRow(item, state)
            }
            if (pending.size > shown.size) {
                TextButton(onClick = onSeeAll) { Text(SurveyCopy.SEE_ALL.both()) }
            }
        }
    }
}

/** Full list reached from Settings. Includes finished surveys (marked Done) and a refresh button. */
@Composable
fun SurveysScreen(scheme: String?, teamIds: Set<Int>, onBack: () -> Unit) {
    val state = rememberSurveyUiState(scheme, teamIds)
    val scope = rememberCoroutineScope()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(SurveyCopy.BACK.both()) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { scope.launch { state.refresh(scheme, teamIds) } }) { Text(SurveyCopy.REFRESH.both()) }
            }
            Text(SurveyCopy.SCREEN_TITLE.bi, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
            Text(SurveyCopy.SCREEN_TITLE.en, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            if (state.offline) {
                Text(SurveyCopy.OFFLINE.bi, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                Text(SurveyCopy.OFFLINE.en, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
            }
            if (state.loading && state.visible.isEmpty()) {
                CircularProgressIndicator()
            }
            if (!state.loading && state.visible.isEmpty()) {
                Text(SurveyCopy.EMPTY.bi, style = MaterialTheme.typography.bodyLarge)
                Text(SurveyCopy.EMPTY.en, style = MaterialTheme.typography.bodyMedium)
            }
        }
        items(state.visible, key = { it.id }) { item ->
            Card(Modifier.fillMaxWidth().padding(vertical = 6.dp), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                Column(Modifier.padding(16.dp)) { SurveyRow(item, state) }
            }
        }
    }
}

