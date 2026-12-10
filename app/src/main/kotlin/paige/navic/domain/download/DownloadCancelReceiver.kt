/*
 * Navic - https://codeberg.org/paige/Navic
 * Copyright (c) 2026 paige & contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package paige.navic.domain.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import paige.navic.core.common.util.Logger
import paige.navic.domain.manager.session.DownloadManager

class DownloadCancelReceiver : BroadcastReceiver(), KoinComponent {
	private val downloadManager: DownloadManager by inject()

	override fun onReceive(context: Context, intent: Intent) {
		if (intent.action != ACTION_CANCEL_DOWNLOADS) return

		runCatching {
			downloadManager.cancelAllActiveDownloads()
		}.onFailure {
			Logger.e("DownloadCancelReceiver", "could not cancel downloads", it)
		}
	}

	companion object {
		const val ACTION_CANCEL_DOWNLOADS = "paige.navic.action.CANCEL_DOWNLOADS"
	}
}
