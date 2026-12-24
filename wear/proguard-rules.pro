# The libraries bring their own keep rules (Health Services, Play services, Compose), and the
# services and activities in the manifest are kept by the build. Add a rule here only for code that is found
# by name at run time.

# Names stay as they are. The repo is public, so hiding them gains nothing, and a crash log from the phone
# can be read without a mapping file.
-dontobfuscate

# Health Services sends its answers as protobuf messages, and the protobuf runtime finds their fields by name.
# Without this the answer can't be read, the call never returns, and no workout starts.
-keepclassmembers class androidx.health.services.client.proto.** { <fields>; }
