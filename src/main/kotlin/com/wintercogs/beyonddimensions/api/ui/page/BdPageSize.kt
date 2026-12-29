package com.wintercogs.beyonddimensions.api.ui.page

/**
 * Page size in dp; the window animates to this size when switching pages.
 * If a custom-sized page is shorter than the vertical tabs, the window still reserves tab height (up to the main page height), leaving space below the page.
 */
sealed interface BdPageSize {
    /** Same size as the main page; scroll within the page if content does not fit */
    data object Main : BdPageSize

    /** Fixed width and height; fit within the screen and scroll inside the page if it does not fit */
    data class Fixed(val width: Int, val height: Int) : BdPageSize

    /**
     * Size to content, up to [maxWidth] and [maxHeight] (limited only by the screen when null), with overflow scrolling inside the page.
     * The outer content must have a definite size and cannot use fillMaxSize or weight; the window changes with content size.
     */
    data class Content(val maxWidth: Int? = null, val maxHeight: Int? = null) : BdPageSize
}
