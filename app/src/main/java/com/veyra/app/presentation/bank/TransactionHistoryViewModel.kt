package com.veyra.app.presentation.bank

import androidx.lifecycle.ViewModel
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.veyra.app.core.SessionStore
import com.veyra.app.data.local.WalletCache
import com.veyra.app.data.remote.AccountDeviceService
import com.veyra.app.data.remote.TransactionRow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class TransactionFilters(
    val type: String? = null,
    val currency: String? = null,
    val accountId: Long? = null,
    val from: String? = null,
    val to: String? = null,
    val search: String? = null,
)

class HistoryFeed(val pages: Flow<PagingData<TransactionRow>>, val cachedAt: StateFlow<Long?>)

@HiltViewModel
class TransactionHistoryViewModel
@Inject
constructor(
    private val service: AccountDeviceService,
    private val session: SessionStore,
    private val cache: WalletCache,
) : ViewModel() {
    private val revision = MutableStateFlow(0L)
    val refreshVersion: StateFlow<Long> = revision

    fun refresh() {
        revision.value++
    }

    fun history(filters: TransactionFilters): HistoryFeed {
        val cachedAt = MutableStateFlow<Long?>(null)
        val generation = session.state.value.generation
        val pages =
            Pager(PagingConfig(pageSize = 20, enablePlaceholders = false)) {
                    object : PagingSource<String, TransactionRow>() {
                        override fun getRefreshKey(
                            state: PagingState<String, TransactionRow>
                        ): String? = null

                        override suspend fun load(
                            params: LoadParams<String>
                        ): LoadResult<String, TransactionRow> {
                            if (session.state.value.generation != generation)
                                return LoadResult.Invalid()
                            return try {
                                val limit = params.loadSize.coerceAtMost(100)
                                val query =
                                    listOf(
                                        filters.type,
                                        filters.accountId?.toString(),
                                        filters.currency,
                                        filters.from,
                                        filters.to,
                                        filters.search,
                                        limit.toString(),
                                        params.key,
                                    )
                                val response =
                                    cache.transactions(query) {
                                        service.call { auth ->
                                            service.api.transactions(
                                                auth,
                                                filters.type,
                                                filters.accountId,
                                                filters.currency,
                                                filters.from,
                                                filters.to,
                                                filters.search,
                                                limit,
                                                params.key,
                                            )
                                        }
                                    }
                                if (session.state.value.generation != generation)
                                    return LoadResult.Invalid()
                                if (params.key == null) cachedAt.value = response.cachedAt
                                else
                                    response.cachedAt?.let { time ->
                                        cachedAt.value = minOf(cachedAt.value ?: time, time)
                                    }
                                val page = response.value
                                LoadResult.Page(
                                    page.items,
                                    prevKey = null,
                                    nextKey = page.next_cursor,
                                )
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                LoadResult.Error(error)
                            }
                        }
                    }
                }
                .flow
        return HistoryFeed(pages, cachedAt)
    }
}
