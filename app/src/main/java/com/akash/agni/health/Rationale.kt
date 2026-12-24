package com.akash.agni.health

/** One kind of health data Agni asks for: what it is, what it is used for, and the permissions behind it. */
data class HealthDataUse(val title: String, val why: String, val permissions: List<String>)

private fun read(name: String) = "android.permission.health.READ_$name"
private fun write(name: String) = "android.permission.health.WRITE_$name"

/** Every health permission in the manifest, in words. A test keeps the two the same. */
val HEALTH_DATA_USES = listOf(
    HealthDataUse(
        "Steps and distance", "Read, to show your walking and your step goal.",
        listOf(read("STEPS"), read("DISTANCE")),
    ),
    HealthDataUse(
        "Calories burned", "Read, to show what a day and a workout used.",
        listOf(read("ACTIVE_CALORIES_BURNED"), read("TOTAL_CALORIES_BURNED")),
    ),
    HealthDataUse("Heart rate", "Read, to show your heart rate in workouts.", listOf(read("HEART_RATE"))),
    HealthDataUse(
        "Workouts", "Read, to count what your watch recorded. Written, so other apps see your Agni workouts.",
        listOf(read("EXERCISE"), write("EXERCISE")),
    ),
    HealthDataUse(
        "Weight", "Read and written, so that a weigh-in is entered only once.",
        listOf(read("WEIGHT"), write("WEIGHT")),
    ),
    HealthDataUse(
        "Sleep", "Read only if you allow it, so the coach knows about a short night, also when it checks in the background.",
        listOf(read("SLEEP"), read("HEALTH_DATA_IN_BACKGROUND")),
    ),
    HealthDataUse("Meals", "Written, so other apps see what you logged.", listOf(write("NUTRITION"))),
)

/** When data can leave the phone. Keep it true: each line is a path in the code or in Android. */
val LEAVES_THE_PHONE = listOf(
    "Your export and weekly backup files go where you save them.",
    "If Android's phone backup is on, it copies the app's data to your Google account.",
    "Apps you allow in Health Connect, such as Samsung Health, can read what Agni writes there.",
    "Your phone and watch share the plan and workouts through Google's Wear OS link. When they are apart, this can pass through Google's servers.",
)

val OTHER_NETWORK_USE = listOf(
    "Update check and download: Agni asks GitHub for a newer build. No health data is sent.",
    "Exercise videos: YouTube opens inside Agni with a search for the exercise name. Google sees that search.",
    "Speaking instead of typing: your phone's speech service turns your voice into text, and may send the audio to its maker.",
)
