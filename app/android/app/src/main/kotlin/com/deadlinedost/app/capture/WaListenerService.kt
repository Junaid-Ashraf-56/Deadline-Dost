package com.deadlinedost.app.capture

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.deadlinedost.app.bridge.Channels
import com.deadlinedost.app.data.Repository
import com.deadlinedost.app.work.InboxWorker
import android.app.Notification

class WaListenerService : NotificationListenerService() {
    companion object {
        private const val TAG = "WaListener"
        private val WA_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")
    }

    private lateinit var repository: Repository

    override fun onListenerConnected() {
        super.onListenerConnected()
        repository = Repository(applicationContext)
        Log.d(TAG, "Listener connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.d(TAG, "Listener disconnected, requesting rebind")
        requestRebind(ComponentName(this, WaListenerService::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Only process WhatsApp packages
        if (sbn.packageName !in WA_PACKAGES) return
        
        val notification = sbn.notification ?: return
        
        // Ignore group summary notifications
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        
        // Extract messaging style
        val style = NotificationCompat.MessagingStyle
            .extractMessagingStyleFromNotification(notification) ?: return
        
        val conversationTitle = style.conversationTitle?.toString() ?: return
        if (conversationTitle.isBlank()) return
        
        val cleanedName = MessageParser.cleanGroupName(conversationTitle)
        val groupKey = MessageParser.groupKey(cleanedName)
        
        // Always save the group name so it appears in the list
        repository.insertGroupIfNew(groupKey, cleanedName)
        
        // If group not enabled, save no messages
        if (!repository.isGroupEnabled(groupKey)) return
        
        val user = style.user
        var insertedAny = false
        
        for (message in style.messages) {
            val text = message.text?.toString() ?: continue
            if (text.isBlank()) continue
            
            val person = message.person
            
            // Ignore user's own messages
            if (person != null && user != null) {
                val personKey = person.key
                val userKey = user.key
                if (personKey != null && userKey != null) {
                    if (personKey == userKey) continue
                } else {
                    // When either key is missing, compare names
                    val personName = person.name?.toString() ?: ""
                    val userName = user.name?.toString() ?: ""
                    if (personName.isNotEmpty() && personName == userName) continue
                }
            }
            
            // Apply keyword filter
            if (!KeywordFilter.matches(text)) continue
            
            val sender = person?.name?.toString()
                ?: person?.key?.toString()
                ?: "unknown"
            
            val normalisedText = MessageParser.normaliseText(text)
            val timestamp = message.timestamp
            val dedupeKey = MessageParser.dedupeKey(groupKey, sender, timestamp, normalisedText)
            
            val inserted = repository.insertMessage(dedupeKey, groupKey, sender, text, timestamp)
            if (inserted) {
                Log.d(TAG, "Captured message from $groupKey")
                insertedAny = true
            }
        }
        
        // Start the worker to process new messages
        if (insertedAny) {
            InboxWorker.enqueue(applicationContext)
            Channels.notifyChange()
        }
    }
}
