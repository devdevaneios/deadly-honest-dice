package com.app.deadlyloudmouthdice.presentation.roll

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.app.deadlyloudmouthdice.data.DataStoreRollStore
import com.app.deadlyloudmouthdice.data.rollDataStore
import com.app.deadlyloudmouthdice.logic.ProvablyFairRNG

/**
 * Bridges an application [Context] to a DataStore-backed [RollViewModel] WITHOUT
 * a DI framework (a DI framework would bloat the APK against REL-02).
 *
 * Pass the APPLICATION context (`LocalContext.current.applicationContext`) so the
 * DataStore is process-scoped, never tied to an Activity.
 *
 * The [clientSeedProvider] is injected rather than hardcoded, so the caller
 * chooses the entropy seam: production wires a [MotionClientSeedProvider] backed by the
 * hoisted [MotionEntropySource]; tests can inject a deterministic provider. The
 * [RollViewModel] API is unchanged — only the injected provider differs at construction.
 */
class RollViewModelFactory(
    private val appContext: Context,
    private val clientSeedProvider: ClientSeedProvider,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val store = DataStoreRollStore(appContext.rollDataStore)
        return RollViewModel(
            rng = ProvablyFairRNG(),
            store = store,
            clientSeedProvider = clientSeedProvider,
        ) as T
    }
}
