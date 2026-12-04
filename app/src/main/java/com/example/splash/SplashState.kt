package com.example.splash

import com.example.storage.CharacterAsset
import kotlin.random.Random

data class SplashColumnPlan(
  val assets: List<CharacterAsset>,
  val scrollUp: Boolean,
  val speedMultiplier: Float,
)

data class SplashSessionPlan(
  val columns: List<SplashColumnPlan>,
  val heroAsset: CharacterAsset,
) {
  companion object {
    private const val COLUMN_COUNT = 3

    fun create(
      allSplashImages: List<CharacterAsset>,
      random: Random = Random.Default,
    ): SplashSessionPlan? {
      if (allSplashImages.isEmpty()) return null

      val shuffled = allSplashImages.shuffled(random)
      val buckets = List(COLUMN_COUNT) { mutableListOf<CharacterAsset>() }
      shuffled.forEachIndexed { index, asset ->
        buckets[index % COLUMN_COUNT].add(asset)
      }

      // Ensure every column has at least one asset even if N < 3
      for (col in 0 until COLUMN_COUNT) {
        if (buckets[col].isEmpty()) {
          buckets[col].add(shuffled[col % shuffled.size])
        }
      }

      val directions = List(COLUMN_COUNT) { random.nextBoolean() }
      val speedMultipliers = listOf(0.95f, 1.12f, 1.02f).shuffled(random)

      val columns =
        List(COLUMN_COUNT) { col ->
          SplashColumnPlan(
            assets = buckets[col],
            scrollUp = directions[col],
            speedMultiplier = speedMultipliers[col],
          )
        }

      val hero = allSplashImages[random.nextInt(allSplashImages.size)]
      return SplashSessionPlan(columns = columns, heroAsset = hero)
    }
  }
}
