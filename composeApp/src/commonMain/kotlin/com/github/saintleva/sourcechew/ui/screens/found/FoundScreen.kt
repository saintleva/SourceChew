package com.github.saintleva.sourcechew.ui.screens.found

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.saintleva.sourcechew.domain.models.FoundBase
import com.github.saintleva.sourcechew.domain.pagination.SearchMetadata
import com.github.saintleva.sourcechew.ui.common.PaginatedList
import com.github.saintleva.sourcechew.ui.common.standardSearchPaginatedSlots
import org.jetbrains.compose.resources.stringResource
import sourcechew.composeapp.generated.resources.Res
import sourcechew.composeapp.generated.resources.found_items

import com.github.saintleva.sourcechew.ui.screens.PaginatedViewModel

@Composable
fun <FoundItem: FoundBase> FoundScreen(
    modifier: Modifier = Modifier,
    viewModel: PaginatedViewModel<FoundItem>,
    itemsTitle: String? = null,
    showMetadata: Boolean = true,
    itemContent: @Composable (FoundItem) -> Unit
) {
    PaginatedList(
        viewModel = viewModel,
        modifier = modifier,
        slots = standardSearchPaginatedSlots(viewModel),
        key = { it.id }
    ) { item, globalIndex, _, _, page ->
        if (globalIndex == 0 && showMetadata && itemsTitle != null) {
            val meta = page.metadata as? SearchMetadata
            meta?.let { MetadataHeader(it, itemsTitle = itemsTitle) }
        }
        itemContent(item)
    }
}

@Composable
private fun MetadataHeader(
    metadata: SearchMetadata,
    itemsTitle: String
) {
    Text(
        text = "$itemsTitle: ${metadata.totalCount}",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}
