package com.akash.agni.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * One ingredient of a recipe food: the [amount] that goes into the pot and what that amount holds. [makes]
 * is how many katoris the pot gives, the same on every row of a food. The food row holds the result per
 * katori, so logs and quick meals need nothing from here.
 */
@Entity(tableName = "recipe_items", indices = [Index("foodId")])
data class RecipeItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val foodId: Long,
    val name: String,
    val amount: Double,
    val unit: String,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    @ColumnInfo(defaultValue = "1") val makes: Double = 1.0,
)

/** What the Food screen needs beyond the plain food queries. */
@Dao
interface FoodExtrasDao {
    @Query("SELECT * FROM foods ORDER BY useCount DESC, name")
    fun foods(): Flow<List<Food>>

    @Query("UPDATE foods SET useCount = MAX(useCount - 1, 0) WHERE id = :foodId")
    suspend fun unbumpUse(foodId: Long)

    @Query("DELETE FROM food_logs WHERE id = :id")
    suspend fun deleteLog(id: Long)

    /** Items in the order he put them: they are written in that order. */
    @Query("SELECT * FROM saved_meal_items ORDER BY id")
    fun quickItems(): Flow<List<SavedMealItem>>

    @Query("SELECT * FROM saved_meal_items WHERE savedMealId = :mealId ORDER BY id")
    suspend fun itemsOf(mealId: Long): List<SavedMealItem>

    @Update
    suspend fun update(meal: SavedMeal)

    @Query("SELECT * FROM recipe_items ORDER BY id")
    fun recipeItems(): Flow<List<RecipeItem>>

    @Insert
    suspend fun insertRecipe(items: List<RecipeItem>)

    @Query("DELETE FROM recipe_items WHERE foodId = :foodId")
    suspend fun deleteRecipe(foodId: Long)
}
