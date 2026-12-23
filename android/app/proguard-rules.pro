# Gson DTOs are reflected by field name; obfuscating them breaks every API call.
-keep class com.tandem.mobile.data.** { *; }
-keep class com.tandem.mobile.notifications.StoredWorkReminder { *; }
-keepattributes Signature
-keepattributes *Annotation*
