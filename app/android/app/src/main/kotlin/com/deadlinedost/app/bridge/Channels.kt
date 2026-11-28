package com.deadlinedost.app.bridge

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.deadlinedost.app.data.Repository
import com.deadlinedost.app.data.Settings as AppSettings
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

object Channels {
    private var eventSink: EventChannel.EventSink? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun configure(activity: Activity, messenger: BinaryMessenger) {
        val repository = Repository(activity.applicationContext)
        val settings = AppSettings(activity.applicationContext)

        val methodChannel = MethodChannel(messenger, "deadline_dost/core")
        val eventChannel = EventChannel(messenger, "deadline_dost/events")

        eventChannel.setStreamHandler(object : EventChannel.StreamHandler {
            override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                eventSink = events
            }

            override fun onCancel(arguments: Any?) {
                eventSink = null
            }
        })

        methodChannel.setMethodCallHandler { call, result ->
            try {
                when (call.method) {
                    "getStatus" -> {
                        val enabledPackages = NotificationManagerCompat
                            .getEnabledListenerPackages(activity)
                        val listenerEnabled = enabledPackages.contains(activity.packageName)

                        val notificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                                    android.content.pm.PackageManager.PERMISSION_GRANTED
                        } else {
                            true
                        }

                        val settingsConfigured = settings.apiUrl != null && settings.accessCode != null

                        result.success(mapOf(
                            "listenerEnabled" to listenerEnabled,
                            "notificationPermission" to notificationPermission,
                            "settingsConfigured" to settingsConfigured
                        ))
                    }

                    "openNotificationAccess" -> {
                        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        activity.startActivity(intent)
                        result.success(null)
                    }

                    "openExactAlarmSettings" -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val intent = Intent(
                                android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
                            )
                            activity.startActivity(intent)
                        }
                        result.success(null)
                    }

                    "requestNotificationPermission" -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            activity.requestPermissions(
                                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                                1001
                            )
                        }
                        result.success(true)
                    }

                    "saveSettings" -> {
                        val args = call.arguments as Map<*, *>
                        settings.apiUrl = args["apiUrl"] as? String
                        settings.accessCode = args["accessCode"] as? String
                        result.success(null)
                    }

                    "listGroups" -> {
                        val groups = repository.listGroups()
                        result.success(groups.map { g ->
                            mapOf(
                                "groupKey" to g.groupKey,
                                "name" to g.name,
                                "enabled" to g.enabled
                            )
                        })
                    }

                    "setGroupEnabled" -> {
                        val args = call.arguments as Map<*, *>
                        val key = args["key"] as String
                        val enabled = args["enabled"] as Boolean
                        repository.setGroupEnabled(key, enabled)
                        notifyChange()
                        result.success(null)
                    }

                    "listMessages" -> {
                        val messages = repository.listMessages()
                        result.success(messages.map { m ->
                            mapOf(
                                "id" to m.id,
                                "dedupeKey" to m.dedupeKey,
                                "groupKey" to m.groupKey,
                                "sender" to m.sender,
                                "text" to m.text,
                                "sentAt" to m.sentAt,
                                "status" to m.status
                            )
                        })
                    }

                    "listTasks" -> {
                        val tasks = repository.listTasks()
                        result.success(tasks.map { t ->
                            mapOf(
                                "id" to t.id,
                                "groupKey" to t.groupKey,
                                "type" to t.type,
                                "course" to t.course,
                                "title" to t.title,
                                "dueAt" to t.dueAt,
                                "status" to t.status,
                                "confirmed" to t.confirmed,
                                "updatedAt" to t.updatedAt
                            )
                        })
                    }

                    "submitPastedMessage" -> {
                        val args = call.arguments as Map<*, *>
                        val text = args["text"] as String
                        if (text.isBlank()) {
                            result.error("INVALID", "Text is empty", null)
                            return@setMethodCallHandler
                        }
                        val normalisedText = com.deadlinedost.app.capture.MessageParser.normaliseText(text)
                        val timestamp = System.currentTimeMillis()
                        val dedupeKey = com.deadlinedost.app.capture.MessageParser.dedupeKey(
                            "manual", "user", timestamp, normalisedText
                        )
                        repository.insertMessage(dedupeKey, "manual", "user", text, timestamp)
                        notifyChange()
                        result.success(null)
                    }

                    else -> result.notImplemented()
                }
            } catch (e: Exception) {
                result.error("ERROR", e.message, e.stackTraceToString())
            }
        }
    }

    fun notifyChange() {
        mainHandler.post {
            eventSink?.success("change")
        }
    }
}
