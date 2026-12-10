/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import paige.navic.database.entity.FeedbackEntity

@Dao
interface FeedbackDao {
	@Query("SELECT * FROM FeedbackEntity")
	suspend fun getAllFeedback(): List<FeedbackEntity>

	@Upsert
	suspend fun upsertFeedback(entity: FeedbackEntity)

	@Upsert
	suspend fun upsertAll(entities: List<FeedbackEntity>)

	@Query("DELETE FROM FeedbackEntity WHERE `key` = :key")
	suspend fun deleteFeedback(key: String)

	@Query("DELETE FROM FeedbackEntity WHERE `key` IN (:keys)")
	suspend fun deleteFeedbackKeys(keys: List<String>)

	@Query("DELETE FROM FeedbackEntity")
	suspend fun clearAllFeedback()
}
