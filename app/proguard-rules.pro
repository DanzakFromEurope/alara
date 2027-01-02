# Keep generic signatures & annotations required by Gson and Retrofit.
-keepattributes Signature, *Annotation*
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Keep all Gson-serialized domain models, network DTOs, local stores, and cloud sync payloads
# so persisted JSON, cloud sync files, and API payloads keep exact field names under R8.
-keep class com.alara.core.model.** { *; }
-keep class com.alara.core.network.dto.** { *; }
-keep class com.alara.core.network.ApiErrors$ProblemDto { *; }
-keep class com.alara.core.storage.** { *; }
-keep class com.alara.app.sync.** { *; }
-keep class com.alara.app.data.** { *; }
-keep class com.alara.app.navigation.SavedPlace { *; }
-keep class com.alara.app.navigation.ServiceEntry { *; }
-keep class com.alara.core.data.WeatherClient$OpenMeteoResponse { *; }
-keep class com.alara.core.data.WeatherClient$Current { *; }
