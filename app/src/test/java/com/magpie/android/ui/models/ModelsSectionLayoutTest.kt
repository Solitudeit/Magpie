package com.magpie.android.ui.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsSectionLayoutTest {

    @Test
    fun togglesExpandedStateInBothDefaultBrowseAndFilteredModes() {
        // Default browse mode: collapsed initially
        assertFalse(
            ModelsSectionLayout.isExpanded(
                providerId = "trae",
                hasActiveFilter = false,
                expandedIds = emptySet(),
                collapsedOverrideIds = emptySet(),
            ),
        )
        val (expandedAfterOpen, collapsedAfterOpen) = ModelsSectionLayout.toggleExpanded(
            providerId = "trae",
            hasActiveFilter = false,
            expandedIds = emptySet(),
            collapsedOverrideIds = emptySet(),
        )
        assertTrue("trae" in expandedAfterOpen)
        assertTrue(collapsedAfterOpen.isEmpty())

        // Filtered / search mode: expanded by default, but tapping sticky header collapses it
        assertTrue(
            ModelsSectionLayout.isExpanded(
                providerId = "trae",
                hasActiveFilter = true,
                expandedIds = emptySet(),
                collapsedOverrideIds = emptySet(),
            ),
        )
        val (_, collapsedInFilter) = ModelsSectionLayout.toggleExpanded(
            providerId = "trae",
            hasActiveFilter = true,
            expandedIds = emptySet(),
            collapsedOverrideIds = emptySet(),
        )
        assertFalse(
            ModelsSectionLayout.isExpanded(
                providerId = "trae",
                hasActiveFilter = true,
                expandedIds = emptySet(),
                collapsedOverrideIds = collapsedInFilter,
            ),
        )
    }

    @Test
    fun computesExactLazyColumnHeaderIndicesAcrossCollapsedAndExpandedSections() {
        val sections = listOf(
            ModelsSectionLayout.SectionMeta(providerId = "p1", modelCount = 3, expanded = false),
            ModelsSectionLayout.SectionMeta(providerId = "p2", modelCount = 4, expanded = true),
            ModelsSectionLayout.SectionMeta(providerId = "p3", modelCount = 0, expanded = true),
            ModelsSectionLayout.SectionMeta(providerId = "p4", modelCount = 2, expanded = false),
        )

        val indices = ModelsSectionLayout.computeHeaderIndices(sections)
        // p1 collapsed: index 0 (1 item)
        // p2 expanded with 4 models: header at 1, models at 2..5 (5 items)
        // p3 expanded with 0 models: header at 6, empty placeholder at 7 (2 items)
        // p4 collapsed: index 8
        assertEquals(0, indices["p1"])
        assertEquals(1, indices["p2"])
        assertEquals(6, indices["p3"])
        assertEquals(8, indices["p4"])
    }

    @Test
    fun detectsWhenStickyHeaderIsPinnedAndNeedsScrollBackOnCollapse() {
        // Header at index 1, viewport is at index 4 (scrolled deep inside provider's model list)
        assertTrue(
            ModelsSectionLayout.isHeaderPinned(
                headerIndex = 1,
                firstVisibleItemIndex = 4,
                firstVisibleItemScrollOffset = 0,
            ),
        )
        assertTrue(
            ModelsSectionLayout.shouldScrollToHeaderOnCollapse(
                headerIndex = 1,
                firstVisibleItemIndex = 4,
                firstVisibleItemScrollOffset = 0,
            ),
        )

        // Header at index 1, viewport is at index 1 with positive scroll offset
        assertTrue(
            ModelsSectionLayout.isHeaderPinned(
                headerIndex = 1,
                firstVisibleItemIndex = 1,
                firstVisibleItemScrollOffset = 24,
            ),
        )

        // Header at index 1, viewport is still above it (index 0)
        assertFalse(
            ModelsSectionLayout.isHeaderPinned(
                headerIndex = 1,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 100,
            ),
        )
        assertFalse(
            ModelsSectionLayout.shouldScrollToHeaderOnCollapse(
                headerIndex = 1,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 100,
            ),
        )
    }

    @Test
    fun usesSingleStableHeaderKeyAcrossCollapsedAndExpandedStates() {
        assertEquals("header_trae", ModelsSectionLayout.headerKey("trae"))
    }
}
