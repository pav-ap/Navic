/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.di

import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.dsl.module
import paige.navic.domain.work.ArtistMetadataWorker
import paige.navic.domain.work.DownloadMigrationWorker
import paige.navic.domain.work.DownloadWorker
import paige.navic.domain.work.LibrarySyncWorker
import paige.navic.domain.work.SyncActionWorker

val workerModule = module {
	workerOf(::ArtistMetadataWorker)
	workerOf(::DownloadWorker)
	workerOf(::DownloadMigrationWorker)
	workerOf(::LibrarySyncWorker)
	workerOf(::SyncActionWorker)
}
