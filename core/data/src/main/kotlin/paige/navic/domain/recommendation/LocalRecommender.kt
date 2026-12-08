/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.domain.recommendation

import paige.navic.database.dao.SongDao
import paige.navic.database.entity.QueueSong
import paige.navic.database.entity.SongEntity
import paige.navic.database.entity.toQueueSong
import paige.navic.database.mapper.toDomainModel
import kotlin.math.pow

class LocalRecommender(
	private val songDao: SongDao
) {
	suspend fun getRecommendationForSeeds(
		seedIds: List<String>,
		excludeIds: List<String>,
		skippedIds: Set<String> = emptySet()
	): QueueSong? {
		val orderedIds = seedIds.distinct().take(RecommenderConfig.MAX_SEEDS)
		val byId = songDao.getSongsByIds(orderedIds).associateBy { it.songId }
		val seeds = orderedIds.mapNotNull { byId[it] }
		val exclude = (excludeIds.takeLast(RecommenderConfig.MAX_EXCLUDE) + orderedIds).distinct()
		if (seeds.isEmpty()) return randomSong(exclude)

		val weights = RecommenderConfig.SEED_WEIGHTS.take(seeds.size)
		val profile = TasteProfile.build(seeds, weights)

		val candidates = mutableMapOf<String, SongEntity>()

		seeds.filter { it.artistId.isNotEmpty() }
			.distinctBy { it.artistId }
			.take(2)
			.forEach { seed ->
				songDao.getRecommendationCandidatesByArtist(
					artistId = seed.artistId,
					artistName = seed.artistName.orEmpty(),
					excludeIds = exclude,
					limit = RecommenderConfig.CANDIDATES_PER_QUERY
				).forEach { candidates[it.songId] = it }
			}

		profile.genres.entries.sortedByDescending { it.value }.take(3).forEach { (genre, _) ->
			songDao.getRecommendationCandidatesByGenre(
				genreKeyword = genre,
				excludeIds = exclude,
				limit = RecommenderConfig.CANDIDATES_PER_QUERY
			).forEach { candidates[it.songId] = it }
		}

		val coWeights = mutableMapOf<String, Double>()
		val coSeeds = seeds.take(3)
		coSeeds.forEachIndexed { i, seed ->
			songDao.getCoOccurringSongIds(seed.songId, exclude, limit = RecommenderConfig.CANDIDATES_PER_QUERY)
				.forEach { id -> coWeights[id] = (coWeights[id] ?: 0.0) + weights[i] }
		}
		val coTotal = weights.take(coSeeds.size).sum()
		if (coWeights.isNotEmpty()) {
			songDao.getSongsByIds(coWeights.keys.toList()).forEach { candidates[it.songId] = it }
		}

		if (candidates.size < 10) {
			songDao.getRecommendationPool(exclude, limit = 50)
				.forEach { candidates.putIfAbsent(it.songId, it) }
		}
		if (candidates.isEmpty()) return randomSong(exclude)

		val recentArtists = seeds.take(3).map { artistKey(it) }

		val scored = candidates.values.map { c ->
			val cGenres = c.tagSet { it.genres.ifEmpty { listOfNotNull(it.genre) } }
			val cMoods = c.tagSet { it.moods }

			var sim = 0.0
			sim += RecommenderConfig.W_GENRE * (if (cGenres.isEmpty() || profile.genres.isEmpty()) RecommenderConfig.MISSING_DATA_VALUE
			else overlap(profile.genres, cGenres))
			sim += RecommenderConfig.W_MOOD * (if (cMoods.isEmpty() || profile.moods.isEmpty()) RecommenderConfig.MISSING_DATA_VALUE
			else overlap(profile.moods, cMoods))
			sim += RecommenderConfig.W_ARTIST * (profile.artists[artistKey(c)] ?: 0.0)
			sim += RecommenderConfig.W_COOCCUR * ((coWeights[c.songId] ?: 0.0) / coTotal).coerceIn(0.0, 1.0)
			sim += RecommenderConfig.W_YEAR * yearScore(profile.year, c.year)
			sim += RecommenderConfig.W_BPM * bpmScore(profile.bpm, c.bpm)

			var pref = 0.0
			if (c.starredAt != null) pref += 0.05
			if ((c.userRating ?: 0) >= 4) pref += 0.06
			if (c.playCount > 5) pref += 0.04
			var score = sim * (1.0 + pref)

			val repeats = recentArtists.count { it == artistKey(c) }
			score *= RecommenderConfig.ARTIST_REPEAT_FACTOR.pow(repeats.toDouble())

			if (c.songId in skippedIds) score *= RecommenderConfig.SKIPPED_FACTOR

			c to score
		}

		val maxScore = scored.maxOf { it.second }
		if (maxScore <= 0.0) return scored.random().first.toDomainModel().toQueueSong()

		val pool = scored.sortedByDescending { it.second }
			.take(RecommenderConfig.TOP_N)
			.filter { it.second >= maxScore * 0.4 }

		val picked = pickWeighted(pool) { it.second * it.second }.first
		return picked.toDomainModel().toQueueSong()
	}

	private suspend fun randomSong(excludeIds: List<String> = emptyList()): QueueSong? {
		return if (excludeIds.isNotEmpty()) {
			songDao.getRandomSongsListExcluding(1, excludeIds).firstOrNull()
				?: songDao.getRandomSongsList(1).firstOrNull()
		} else {
			songDao.getRandomSongsList(1).firstOrNull()
		}
	}
}
