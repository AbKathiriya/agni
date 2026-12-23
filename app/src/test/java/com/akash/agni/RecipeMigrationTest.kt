package com.akash.agni

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.RecipeItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Version 3 as Room recorded it (app/schemas), with food rows, opened by today's builder: up to 5. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RecipeMigrationTest {

    private val context = RuntimeEnvironment.getApplication()
    private var db: AgniDatabase? = null

    @After
    fun close() {
        db?.close()
        context.deleteDatabase("agni.db")
    }

    @Test
    fun fromVersion3KeepsFoodAndAddsRecipes() = runBlocking {
        val schema = JSONObject(File("schemas/com.akash.agni.data.AgniDatabase/3.json").readText()).getJSONObject("database")
        val entities = schema.getJSONArray("entities")
        val file = context.getDatabasePath("agni.db")
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                old.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (n in 0 until indices.length()) {
                    old.execSQL(indices.getJSONObject(n).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            old.execSQL("INSERT INTO foods VALUES (1, 'My shaak', '', 'My foods', 'katori', 120.0, 3.0, 9.0, 8.0, 1, 4)")
            old.execSQL("INSERT INTO food_logs VALUES (1, 20000, 'LUNCH', 1, 'My shaak', 'katori', 2.0, 120.0, 3.0, 9.0, 8.0, 5)")
            old.execSQL("INSERT INTO saved_meals VALUES (1, 'Usual', 'LUNCH')")
            old.execSQL("INSERT INTO saved_meal_items VALUES (1, 1, 1, 2.0)")
            old.version = 3
        }

        // Room compares every table with the entities after the migrations and throws if one differs.
        val opened = AgniDatabase.build(context).also { db = it }

        assertEquals(4, opened.foods().byId(1)!!.useCount)
        assertEquals(240.0, opened.foodLogs().forRangeOnce(20000, 20000).single().kcal, 1e-9)
        assertEquals(2.0, opened.foodExtras().itemsOf(1).single().servings, 1e-9)
        assertEquals(emptyList<RecipeItem>(), opened.foodExtras().recipeItems().first())
        val item = RecipeItem(foodId = 1, name = "Oil", amount = 2.0, unit = "tbsp", kcal = 248.0, protein = 0.0, carbs = 0.0, fat = 28.0, makes = 4.0)
        opened.foodExtras().insertRecipe(listOf(item))
        assertEquals(item.copy(id = 1), opened.foodExtras().recipeItems().first().single())
    }
}
