# The libraries bring their own keep rules (Health Services, Play services, Compose), and the
# services and activities in the manifest are kept by the build. Add a rule here only for code that is found
# by name at run time.

# Names stay as they are. The repo is public, so hiding them gains nothing, and a crash log from the phone
# can be read without a mapping file.
-dontobfuscate
