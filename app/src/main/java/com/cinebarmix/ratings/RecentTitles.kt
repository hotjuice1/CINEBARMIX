package com.cinebarmix.ratings

// Legacy bookmarks have no timestamp. Stable sorting preserves their catalog order.
internal fun recentTitles(items: List<RatedTitle>, lastSeen: Map<String, Long>): List<RatedTitle> =
    items.filter { it.title.key in lastSeen }.sortedByDescending { lastSeen[it.title.key] }
