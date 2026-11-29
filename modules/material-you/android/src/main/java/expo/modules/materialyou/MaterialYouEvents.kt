package expo.modules.materialyou

/**
 * Tiny bridge that lets the notification listener (a system-bound service)
 * push events into the Expo module without holding a hard reference to it.
 */
object MaterialYouEvents {
  @Volatile
  var emitter: ((String, Map<String, Any?>) -> Unit)? = null

  fun emit(name: String, payload: Map<String, Any?>) {
    emitter?.invoke(name, payload)
  }
}
