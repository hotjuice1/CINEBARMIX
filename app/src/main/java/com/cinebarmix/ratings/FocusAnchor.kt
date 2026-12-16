package com.cinebarmix.ratings

internal data class FocusAnchor(
    val screen: String, val row: String, val key: String, val index: Int,
    val firstVisible: Int, val horizontalOffset: Int, val verticalOffset: Int
) {
    fun resolve(keys: List<String>): Int? {
        if (keys.isEmpty()) return null
        return keys.indexOf(key).takeIf { it >= 0 } ?: index.coerceIn(keys.indices)
    }
}
