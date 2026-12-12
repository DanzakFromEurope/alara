# Keep generic signatures & annotations required by Gson and Retrofit.
-keepattributes Signature, *Annotation*
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Keep all Gson-serialized domain models, network DTOs, and local JSON wrappers intact
# so persisted DataStore/file JSON and API payloads keep exact field names under R8.
-keep class com.bettermyskoda.core.model.** { *; }
-keep class com.bettermyskoda.core.network.dto.** { *; }
-keep class com.bettermyskoda.core.network.ApiErrors$ProblemDto { *; }
-keep class com.bettermyskoda.core.storage.AccountStore$AccountListJson { *; }
-keep class com.bettermyskoda.core.storage.VehicleCacheStore$CacheJson { *; }
-keep class com.bettermyskoda.core.storage.VehicleHistoryStore$HistoryJson { *; }
-keep class com.bettermyskoda.core.storage.VehicleSpecStore$SpecJson { *; }
-keep class com.bettermyskoda.core.data.WeatherClient$OpenMeteoResponse { *; }
-keep class com.bettermyskoda.core.data.WeatherClient$Current { *; }
