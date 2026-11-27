package com.storagetinder.app.engine

import com.storagetinder.app.model.MediaItem
import kotlin.random.Random

/**
 * Music-player-style shuffled playback queue using Fisher-Yates shuffling.
 * Supports advancing, peeking upcoming cards, reshuffling remaining items,
 * and reinserting an item at the front for instant Undo.
 */
class ShuffleQueue(
    private val random: Random = Random.Default
) {
    private val queue = ArrayDeque<MediaItem>()

    fun load(items: List<MediaItem>, shuffle: Boolean = true) {
        queue.clear()
        if (items.isEmpty()) return
        val mutable = items.toMutableList()
        if (shuffle) {
            fisherYatesShuffle(mutable)
        }
        queue.addAll(mutable)
    }

    fun current(): MediaItem? = queue.firstOrNull()

    fun peekNext(count: Int = 3): List<MediaItem> {
        if (count <= 0) return emptyList()
        return queue.take(count)
    }

    fun advance(): MediaItem? {
        if (queue.isEmpty()) return null
        return queue.removeFirst()
    }

    fun reinsertAtFront(item: MediaItem) {
        queue.addFirst(item)
    }

    fun reinsertManyAndShuffle(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val combined = queue.toMutableList().apply { addAll(items) }
        fisherYatesShuffle(combined)
        queue.clear()
        queue.addAll(combined)
    }

    fun reshuffleRemaining() {
        if (queue.size <= 1) return
        val list = queue.toMutableList()
        fisherYatesShuffle(list)
        queue.clear()
        queue.addAll(list)
    }

    fun remainingCount(): Int = queue.size

    fun isEmpty(): Boolean = queue.isEmpty()

    private fun fisherYatesShuffle(list: MutableList<MediaItem>) {
        for (i in list.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = list[i]
            list[i] = list[j]
            list[j] = tmp
        }
    }
}
