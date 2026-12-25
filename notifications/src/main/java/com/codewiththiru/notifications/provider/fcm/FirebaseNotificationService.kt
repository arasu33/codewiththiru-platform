package com.codewiththiru.notifications.provider.fcm

import com.codewiththiru.notifications.provider.AndroidNotificationProvider
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class FirebaseNotificationService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val payload = NotificationParser.parse(message)
        val provider = AndroidNotificationProvider(applicationContext)
        serviceScope.launch {
            provider.showNotification(payload)
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Override or hook token refresh propagation in consumer apps as needed
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
