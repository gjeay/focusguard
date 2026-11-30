package app.focusguard.service

import android.service.notification.NotificationListenerService

/**
 * Empty on purpose. Android only shows which app is playing audio (media sessions) to apps with
 * "Notification access", and this service is what that access is granted to. FocusGuard never reads
 * the notifications themselves: it only asks which media player is playing.
 */
class MediaListenerService : NotificationListenerService()
