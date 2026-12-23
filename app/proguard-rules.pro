# Keep generic signatures & annotations required by Gson and Retrofit.
-keepattributes Signature, *Annotation*
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Keep all Gson-serialized domain models, network DTOs, and local JSON wrappers intact
# so persisted DataStore/file JSON and API payloads keep exact field names under R8.
-keep class com.alara.core.model.** { *; }
-keep class com.alara.core.network.dto.** { *; }
-keep class com.alara.core.network.ApiErrors$ProblemDto { *; }
-keep class com.alara.core.storage.AccountStore$AccountListJson { *; }
-keep class com.alara.core.storage.VehicleCacheStore$CacheJson { *; }
-keep class com.alara.core.storage.VehicleHistoryStore$HistoryJson { *; }
-keep class com.alara.core.storage.VehicleSpecStore$SpecJson { *; }
-keep class com.alara.core.data.WeatherClient$OpenMeteoResponse { *; }
-keep class com.alara.core.data.WeatherClient$Current { *; }
