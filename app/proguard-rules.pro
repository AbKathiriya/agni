# The libraries bring their own keep rules (Room, Health Connect, DataStore, Coil, Play services), and the
# services and activities in the manifest are kept by the build. Add a rule here only for code that is found
# by name at run time.

# Names stay as they are. The repo is public, so hiding them gains nothing, and a crash log from the phone
# can be read without a mapping file.
-dontobfuscate

# ML Kit finds its parts by name and creates them by reflection (camera form check).
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

# Health Connect sends protobuf messages below Android 14, and their fields are found by name.
-keepclassmembers class androidx.health.platform.client.proto.** { <fields>; }

# The pose detector's native code registers all its native methods when it loads, by name, and aborts the app
# if one is gone. R8 9 (AGP 9) removes those that no Java code calls.
-keepclasseswithmembers class com.google.** { native <methods>; }
