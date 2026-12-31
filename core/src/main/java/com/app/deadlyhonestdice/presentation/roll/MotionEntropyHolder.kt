package com.app.deadlyhonestdice.presentation.roll

/**
 * Process-scoped home for the single [MotionEntropySource] (H-01 fix, 03-REVIEW.md).
 *
 * The source MUST outlive Activity recreation. The [RollViewModel] — whose injected
 * [MotionClientSeedProvider] reads this source's pool via `poolSnapshot` — survives
 * config changes through the `ViewModelStore`, but a `remember { MotionEntropySource() }`
 * dies with the composition. After a routine Wear recreation (font-scale, ambient, locale;
 * `MainActivity` declares no `configChanges`) the new composition would build a NEW source
 * and register THAT, while the surviving ViewModel keeps snapshotting the OLD, orphaned
 * pool — motion silently drops to SecureRandom-only (SENSOR-03 defeated, no crash, no
 * signal) for the rest of the session.
 *
 * Pinning the source here keeps the instance the composition registers and the instance
 * the ViewModel reads identical across recreation. Only the OBJECT is app-scoped: the
 * listener stays lifecycle-scoped (register on RESUME / unregister on PAUSE in
 * [CeremonyScreen]) so there is no background sensor drain (SENSOR-05), and `resetPool()`
 * at the Committed transition still clears any pre-recreation motion before the next roll.
 */
object MotionEntropyHolder {
    val source: MotionEntropySource = MotionEntropySource()
}
