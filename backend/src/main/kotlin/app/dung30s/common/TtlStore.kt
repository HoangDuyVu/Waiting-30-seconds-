package app.dung30s.common

import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Short-lived in-memory state (a check between its two phases, a Giờ vàng case, a drill).
 * Message text lives only here, never in the database, and is gone after [ttl].
 */
class TtlStore<V : Any>(private val ttl: Duration, private val maxEntries: Int = 5000) {
  private data class Entry<V>(val value: V, val expires: Instant)

  private val map = ConcurrentHashMap<String, Entry<V>>()

  fun put(key: String, value: V) {
    if (map.size > maxEntries) sweep()
    map[key] = Entry(value, Instant.now().plus(ttl))
  }

  fun get(key: String): V? {
    val e = map[key] ?: return null
    if (e.expires.isBefore(Instant.now())) {
      map.remove(key)
      return null
    }
    return e.value
  }

  fun remove(key: String) {
    map.remove(key)
  }

  private fun sweep() {
    val now = Instant.now()
    map.entries.removeIf { it.value.expires.isBefore(now) }
  }
}
