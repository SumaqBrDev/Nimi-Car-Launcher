package com.antigravity.nimilauncher.service

import android.service.notification.NotificationListenerService

/**
 * Intentionally empty. Granting notification access to this component is what allows
 * [android.media.session.MediaSessionManager.getActiveSessions] to return other apps' players.
 */
class MediaNotificationListener : NotificationListenerService()
