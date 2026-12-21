package com.veyra.app.presentation.bank

import androidx.lifecycle.ViewModel
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.AccountDeviceService
import com.veyra.app.data.remote.TransactionRow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

data class TransactionFilters(
    val type: String? = null,
    val currency: String? = null,
    val accountId: Long? = null,
    val from: String? = null,
    val to: String? = null,
    val search: String? = null,
)

@HiltViewModel
class TransactionHistoryViewModel
@Inject
constructor(private val service: AccountDeviceService, private val session: SessionStore) :
    ViewModel() {
    fun history(
        filters: TransactionFilters
    ): kotlinx.coroutines.flow.Flow<PagingData<TransactionRow>> {
        val generation = session.state.value.generation
        return Pager(PagingConfig(pageSize = 20, enablePlaceholders = false)) {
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
                            val page =
                                service.call { auth ->
                                    service.api.transactions(
                                        auth,
                                        filters.type,
                                        filters.accountId,
                                        filters.currency,
                                        filters.from,
                                        filters.to,
                                        filters.search,
                                        params.loadSize.coerceAtMost(100),
                                        params.key,
                                    )
                                }
                            if (session.state.value.generation != generation)
                                return LoadResult.Invalid()
                            LoadResult.Page(page.items, prevKey = null, nextKey = page.next_cursor)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            LoadResult.Error(error)
                        }
                    }
                }
            }
            .flow
    }
}
