package io.github.amahteru.locationspoofer.ui.screen

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceSearchBar(
    mapEngine: MapEngine,
    onResultClick: (AppPoiItem) -> Unit,
    onLayersClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val searchBarState = rememberSearchBarState()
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

    val inputField =
        @Composable {
            SearchBarDefaults.InputField(
                textFieldState = textFieldState,
                searchBarState = searchBarState,
                onSearch = {},
                placeholder = {
                    Text(stringResource(R.string.search_place_building_coord_hint), maxLines = 1)
                },
                leadingIcon = {
                    if (searchBarState.targetValue == SearchBarValue.Expanded) {
                        IconButton(onClick = collapse) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                    } else {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    }
                },
                trailingIcon = {
                    Row {
                        if (textFieldState.text.isNotEmpty()) {
                            IconButton(onClick = { textFieldState.clearText() }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.clear_text),
                                )
                            }
                        }
                        if (searchBarState.targetValue == SearchBarValue.Collapsed) {
                            IconButton(onClick = onLayersClick) {
                                Icon(
                                    Icons.Rounded.Layers,
                                    contentDescription = stringResource(R.string.map_layers),
                                )
                            }
                        }
                    }
                },
            )
        }

    SearchBar(state = searchBarState, inputField = inputField, modifier = modifier)
    ExpandedFullScreenSearchBar(state = searchBarState, inputField = inputField) {
        LazyColumn {
            if (outcome?.places?.isEmpty() == true) {
                item {
                    ListItem(colors = AppDefaults.listItemColors()) {
                        Text(outcome?.failure ?: stringResource(R.string.no_search_results))
                    }
                }
            }
            items(outcome?.places.orEmpty()) { poi ->
                ListItem(
                    onClick = {
                        onResultClick(poi)
                        collapse()
                    },
                    supportingContent =
                        if (poi.snippet.isNotBlank()) {
                            { Text(poi.snippet) }
                        } else null,
                    leadingContent = { Icon(Icons.Rounded.Place, contentDescription = null) },
                    colors = AppDefaults.listItemColors(),
                ) {
                    Text(poi.title)
                }
            }
        }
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
        val option =
            PoiCitySearchOption().city("全国").keyword(keyword).pageNum(0).pageCapacity(20)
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
    val fetches =
        predictions.map { client.fetchPlace(FetchPlaceRequest.newInstance(it.placeId, fields)) }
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
