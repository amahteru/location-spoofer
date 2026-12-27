package io.github.amahteru.locationspoofer.ui.screen

import android.content.Context
import android.util.Log
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import com.amap.api.services.core.PoiItem
import com.amap.api.services.poisearch.PoiResult
import com.amap.api.services.poisearch.PoiSearch
import com.baidu.mapapi.search.core.SearchResult
import com.baidu.mapapi.search.poi.OnGetPoiSearchResultListener
import com.baidu.mapapi.search.poi.PoiCitySearchOption
import com.baidu.mapapi.search.poi.PoiDetailResult
import com.baidu.mapapi.search.poi.PoiDetailSearchResult
import com.baidu.mapapi.search.poi.PoiIndoorResult
import com.baidu.mapapi.search.poi.PoiResult as BaiduPoiResult
import com.baidu.mapapi.search.poi.PoiSearch as BaiduPoiSearch
import com.google.android.gms.maps.model.LatLng as GoogleLatLng
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.model.RectangularBounds
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.android.libraries.places.api.net.PlacesClient
import io.github.amahteru.locationspoofer.data.model.MapEngine
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppIconButton
import io.github.amahteru.locationspoofer.ui.components.ClearTextButton
import io.github.amahteru.locationspoofer.ui.components.EmptyState
import io.github.amahteru.locationspoofer.ui.components.ShapeBadge
import io.github.amahteru.locationspoofer.ui.components.mapPanelItemColors
import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlaceSearchBar(
    mapEngine: MapEngine,
    onResultClick: (AppPoiItem) -> Unit,
    onLayersClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val searchBarState = rememberContainedSearchBarState()
    val textFieldState = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    var outcome by remember { mutableStateOf<SearchOutcome?>(null) }
    val collapse: () -> Unit = { scope.launch { searchBarState.animateToCollapsed() } }

    LaunchedEffect(textFieldState, mapEngine) {
        snapshotFlow { textFieldState.text.toString() }
            .collectLatest { query ->
                if (query.isBlank()) {
                    outcome = null
                } else {
                    delay(300)
                    outcome = searchPlaces(context, mapEngine, query.trim())
                }
            }
    }

    val colors = SearchBarDefaults.containedColors(searchBarState)
    val inputField =
        @Composable {
            val keyboard = LocalSoftwareKeyboardController.current
            SearchBarDefaults.InputField(
                textFieldState = textFieldState,
                searchBarState = searchBarState,
                onSearch = { keyboard?.hide() },
                colors = colors.inputFieldColors,
                placeholder = {
                    Text(stringResource(R.string.search_place_building_coord_hint), maxLines = 1)
                },
                leadingIcon = {
                    if (searchBarState.targetValue == SearchBarValue.Expanded) {
                        AppIconButton(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            stringResource(R.string.back),
                            collapse,
                        )
                    } else {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    }
                },
                trailingIcon = {
                    Row {
                        if (textFieldState.text.isNotEmpty()) {
                            ClearTextButton { textFieldState.clearText() }
                        }
                        if (searchBarState.targetValue == SearchBarValue.Collapsed) {
                            AppIconButton(
                                Icons.Rounded.Layers,
                                stringResource(R.string.map_layers),
                                onLayersClick,
                            )
                        }
                    }
                },
            )
        }

    SearchBar(
        state = searchBarState,
        inputField = inputField,
        modifier = modifier,
        colors = colors,
    )
    ExpandedFullScreenContainedSearchBar(
        state = searchBarState,
        inputField = inputField,
        colors = colors,
    ) {
        AnimatedContent(
            targetState = SearchPage(outcome, textFieldState.text.isNotBlank()),
            transitionSpec = AppMotion.crossfade(),
            contentKey = { it.content },
        ) { page ->
            val places = page.outcome?.places.orEmpty()
            when (page.content) {
                SearchContent.Searching ->
                    Box(
                        Modifier.fillMaxWidth().padding(AppSpacing.xxl),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator()
                    }

                SearchContent.Nothing -> {
                    val failure = page.outcome?.failure
                    EmptyState(
                        icon =
                            if (failure == null) Icons.Rounded.SearchOff
                            else Icons.Rounded.ErrorOutline,
                        title = failure ?: stringResource(R.string.no_search_results),
                    )
                }

                SearchContent.Places ->
                    LazyColumn(
                        contentPadding = PaddingValues(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                    ) {
                        itemsIndexed(places) { index, poi ->
                            SegmentedListItem(
                                onClick = {
                                    onResultClick(poi)
                                    collapse()
                                },
                                shapes = ListItemDefaults.segmentedShapes(index, places.size),
                                leadingContent = { ShapeBadge(Icons.Rounded.Place) },
                                supportingContent =
                                    poi.snippet.takeIf { it.isNotBlank() }?.let { { Text(it) } },
                                colors = mapPanelItemColors(),
                            ) {
                                Text(poi.title)
                            }
                        }
                    }

                null -> Spacer(Modifier.fillMaxWidth())
            }
        }
    }
}

private enum class SearchContent {
    Searching,
    Nothing,
    Places,
}

private data class SearchPage(val outcome: SearchOutcome?, val hasQuery: Boolean) {
    val content =
        when {
            outcome == null -> if (hasQuery) SearchContent.Searching else null
            outcome.places.isEmpty() -> SearchContent.Nothing
            else -> SearchContent.Places
        }
}

private data class SearchOutcome(val places: List<AppPoiItem>, val failure: String? = null)

private class PlaceSearchException(message: String) : Exception(message)

private suspend fun searchPlaces(
    context: Context,
    mapEngine: MapEngine,
    keyword: String,
): SearchOutcome =
    try {
        SearchOutcome(
            coordinatePlaces(context, keyword).ifEmpty {
                when (mapEngine) {
                    MapEngine.BAIDU -> searchBaidu(keyword)
                    MapEngine.GOOGLE -> searchGoogle(context, keyword)
                    else -> searchAMap(context, keyword)
                }
            }
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: PlaceSearchException) {
        SearchOutcome(emptyList(), e.message)
    } catch (e: Exception) {
        Log.w("LocationSpoofer", "Place search failed", e)
        SearchOutcome(emptyList(), context.getString(R.string.search_failed))
    }

private fun coordinatePlaces(context: Context, keyword: String): List<AppPoiItem> {
    val (first, second) =
        keyword.split(',', '，', ' ').filter { it.isNotBlank() }.takeIf { it.size == 2 }
            ?: return emptyList()
    return listOf(first to second, second to first)
        .distinct()
        .filter { (lng, lat) -> lng.isValidLongitude() && lat.isValidLatitude() }
        .map { (lng, lat) ->
            val longitude = context.getString(R.string.longitude)
            val latitude = context.getString(R.string.latitude)
            AppPoiItem("$longitude $lng, $latitude $lat", "", lat.toDouble(), lng.toDouble())
        }
}

private suspend fun searchBaidu(keyword: String): List<AppPoiItem> =
    suspendCancellableCoroutine { continuation ->
        val search = BaiduPoiSearch.newInstance()
        continuation.invokeOnCancellation { search.destroy() }
        search.setOnGetPoiSearchResultListener(
            object : OnGetPoiSearchResultListener {
                override fun onGetPoiResult(result: BaiduPoiResult?) {
                    if (!continuation.isActive) return
                    when (result?.error) {
                        SearchResult.ERRORNO.NO_ERROR ->
                            continuation.resume(
                                result.allPoi.orEmpty().mapNotNull { poi ->
                                    poi.location?.let {
                                        AppPoiItem(
                                            poi.name.orEmpty(),
                                            poi.address.orEmpty(),
                                            it.latitude,
                                            it.longitude,
                                        )
                                    }
                                }
                            )
                        SearchResult.ERRORNO.RESULT_NOT_FOUND -> continuation.resume(emptyList())
                        else ->
                            continuation.resumeWithException(
                                IOException("Baidu search ${result?.error}")
                            )
                    }
                    search.destroy()
                }

                @Deprecated("Deprecated in Java")
                override fun onGetPoiDetailResult(result: PoiDetailResult?) {}

                override fun onGetPoiDetailResult(result: PoiDetailSearchResult?) {}

                override fun onGetPoiIndoorResult(result: PoiIndoorResult?) {}
            }
        )
        val option = PoiCitySearchOption().city("全国").keyword(keyword).pageNum(0).pageCapacity(20)
        if (!search.searchInCity(option) && continuation.isActive) {
            continuation.resumeWithException(IOException("Baidu search rejected"))
            search.destroy()
        }
    }

private var cachedPlacesClient: PlacesClient? = null

private suspend fun searchGoogle(context: Context, keyword: String): List<AppPoiItem> {
    val key =
        context
            .getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            .getString("google_api_key", "")
    if (key.isNullOrBlank())
        throw PlaceSearchException(context.getString(R.string.google_key_required_hint))
    if (!Places.isInitialized())
        Places.initializeWithNewPlacesApiEnabled(context.applicationContext, key)
    val client =
        cachedPlacesClient
            ?: Places.createClient(context.applicationContext).also { cachedPlacesClient = it }
    val request =
        FindAutocompletePredictionsRequest.builder()
            .setQuery(keyword)
            .setLocationBias(
                RectangularBounds.newInstance(
                    GoogleLatLng(-90.0, -180.0),
                    GoogleLatLng(90.0, 180.0),
                )
            )
            .setSessionToken(AutocompleteSessionToken.newInstance())
            .build()
    val fields =
        listOf(
            Place.Field.ID,
            Place.Field.DISPLAY_NAME,
            Place.Field.LOCATION,
            Place.Field.FORMATTED_ADDRESS,
        )
    val predictions =
        client.findAutocompletePredictions(request).await().autocompletePredictions.take(5)
    val fetches = predictions.map {
        client.fetchPlace(FetchPlaceRequest.newInstance(it.placeId, fields))
    }
    Tasks.whenAllComplete(fetches).await()
    if (fetches.isNotEmpty() && fetches.none { it.isSuccessful }) throw fetches.first().exception!!
    return predictions.zip(fetches).mapNotNull { (prediction, fetch) ->
        val place = if (fetch.isSuccessful) fetch.result.place else return@mapNotNull null
        place.location?.let {
            AppPoiItem(
                place.displayName ?: prediction.getPrimaryText(null).toString(),
                place.formattedAddress ?: prediction.getSecondaryText(null).toString(),
                it.latitude,
                it.longitude,
            )
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
}

private suspend fun searchAMap(context: Context, keyword: String): List<AppPoiItem> =
    suspendCancellableCoroutine { continuation ->
        val query = PoiSearch.Query(keyword, "", "")
        query.pageSize = 10
        query.pageNum = 0
        val search = PoiSearch(context, query)
        search.setOnPoiSearchListener(
            object : PoiSearch.OnPoiSearchListener {
                override fun onPoiSearched(result: PoiResult?, code: Int) {
                    if (!continuation.isActive) return
                    if (code == AMAP_SUCCESS) {
                        continuation.resume(
                            result?.pois.orEmpty().mapNotNull { poi ->
                                poi.latLonPoint?.let {
                                    AppPoiItem(
                                        poi.title.orEmpty(),
                                        poi.snippet.orEmpty(),
                                        it.latitude,
                                        it.longitude,
                                    )
                                }
                            }
                        )
                    } else {
                        val message =
                            if (code in AMAP_QUOTA_ERRORS)
                                context.getString(R.string.amap_search_failed_quota)
                            else context.getString(R.string.amap_search_failed_code_format, code)
                        continuation.resumeWithException(PlaceSearchException(message))
                    }
                }

                override fun onPoiItemSearched(item: PoiItem?, code: Int) {}
            }
        )
        search.searchPOIAsyn()
    }

private const val AMAP_SUCCESS = 1000
private val AMAP_QUOTA_ERRORS = setOf(10003, 10012, 10013, 10014, 1800, 18000)
