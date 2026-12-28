package com.magpie.android.ui.models

object ModelsSectionLayout {

    data class SectionMeta(
        val providerId: String,
        val modelCount: Int,
        val expanded: Boolean,
    )

    fun headerKey(providerId: String): String = "header_$providerId"

    fun isExpanded(
        providerId: String,
        hasActiveFilter: Boolean,
        expandedIds: Set<String>,
        collapsedOverrideIds: Set<String>,
    ): Boolean = if (hasActiveFilter) {
        providerId !in collapsedOverrideIds
    } else {
        providerId in expandedIds
    }

    fun toggleExpanded(
        providerId: String,
        hasActiveFilter: Boolean,
        expandedIds: Set<String>,
        collapsedOverrideIds: Set<String>,
    ): Pair<Set<String>, Set<String>> = if (hasActiveFilter) {
        val nextCollapsed = if (providerId in collapsedOverrideIds) {
            collapsedOverrideIds - providerId
        } else {
            collapsedOverrideIds + providerId
        }
        expandedIds to nextCollapsed
    } else {
        val nextExpanded = if (providerId in expandedIds) {
            expandedIds - providerId
        } else {
            expandedIds + providerId
        }
        nextExpanded to collapsedOverrideIds
    }

    fun computeHeaderIndices(sections: List<SectionMeta>): Map<String, Int> {
        val indices = LinkedHashMap<String, Int>(sections.size)
        var cursor = 0
        for (section in sections) {
            indices[section.providerId] = cursor
            cursor += if (!section.expanded) {
                1
            } else {
                // 1 stickyHeader + either 1 empty placeholder or modelCount lazy rows
                1 + maxOf(1, section.modelCount)
            }
        }
        return indices
    }

    fun isHeaderPinned(
        headerIndex: Int,
        firstVisibleItemIndex: Int,
        firstVisibleItemScrollOffset: Int,
    ): Boolean = firstVisibleItemIndex > headerIndex ||
        (firstVisibleItemIndex == headerIndex && firstVisibleItemScrollOffset > 0)

    fun shouldScrollToHeaderOnCollapse(
        headerIndex: Int,
        firstVisibleItemIndex: Int,
        firstVisibleItemScrollOffset: Int,
    ): Boolean = isHeaderPinned(headerIndex, firstVisibleItemIndex, firstVisibleItemScrollOffset)
}
