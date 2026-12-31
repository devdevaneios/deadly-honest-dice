# DataStore Preferences -- proto-based serialization reflects on schema classes
-keep class androidx.datastore.preferences.protobuf.** { *; }

# kotlinx.coroutines -- uses AtomicReferenceFieldUpdater reflection on these volatile field
# names in production code paths -- required for correctness, not just debug tooling; do not
# remove for release builds.
-keepclassmembernames class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.**
