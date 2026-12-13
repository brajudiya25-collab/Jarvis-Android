package com.example.jarvis

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings

internal fun Context.performAssistantAction(action: AssistantAction): String {
    val intent = when (action) {
        is AssistantAction.OpenUrl -> Intent(Intent.ACTION_VIEW, Uri.parse(action.url))
        is AssistantAction.SearchWeb -> Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search").buildUpon()
                .appendQueryParameter("q", action.query)
                .build(),
        )
        is AssistantAction.SetAlarm -> Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, action.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        is AssistantAction.SetTimer -> Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis timer")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        is AssistantAction.DialNumber -> Intent(
            Intent.ACTION_DIAL,
            Uri.fromParts("tel", action.number, null),
        )
        is AssistantAction.ComposeSms -> Intent(
            Intent.ACTION_SENDTO,
            Uri.fromParts("smsto", action.number, null),
        ).putExtra("sms_body", action.message)
        is AssistantAction.Navigate -> Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:0,0").buildUpon()
                .appendQueryParameter("q", action.destination)
                .build(),
        )
        is AssistantAction.CreateEvent -> Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, action.title)
        AssistantAction.OpenCamera -> Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        AssistantAction.OpenSettings -> Intent(Settings.ACTION_SETTINGS)
        AssistantAction.OpenCalculator -> Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_APP_CALCULATOR)
        is AssistantAction.OpenApp -> return openInstalledApp(action.name)
    }

    return if (startSafely(intent)) {
        successMessage(action)
    } else {
        "I couldn't find an app to complete that action."
    }
}

private fun Context.openInstalledApp(name: String): String {
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val apps = packageManager.queryIntentActivities(launcherIntent, 0)
        .map { result ->
            result.activityInfo.packageName to result.loadLabel(packageManager).toString()
        }
        .distinctBy { it.first }
    val match = apps.firstOrNull { it.second.equals(name, ignoreCase = true) }
        ?: apps.firstOrNull { it.second.startsWith(name, ignoreCase = true) }
        ?: apps.firstOrNull { it.second.contains(name, ignoreCase = true) }
        ?: return "I couldn't find an installed app named $name."

    val launchIntent = packageManager.getLaunchIntentForPackage(match.first)
        ?: return "I couldn't open ${match.second}."
    return if (startSafely(launchIntent)) "Opening ${match.second}."
    else "I couldn't open ${match.second}."
}

private fun Context.startSafely(intent: Intent): Boolean {
    return try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

private fun successMessage(action: AssistantAction): String = when (action) {
    is AssistantAction.OpenUrl -> "Opening ${action.label}."
    is AssistantAction.SearchWeb -> "Searching the web for ${action.query}."
    is AssistantAction.SetAlarm -> "Opening your clock app to set the alarm."
    is AssistantAction.SetTimer -> "Opening your clock app to set the timer."
    is AssistantAction.DialNumber -> "Opening the dialer. Review the number before calling."
    is AssistantAction.ComposeSms -> "Opening a message draft. Review it before sending."
    is AssistantAction.Navigate -> "Opening directions to ${action.destination}."
    is AssistantAction.CreateEvent -> "Opening your calendar to add ${action.title}."
    AssistantAction.OpenCamera -> "Opening the camera."
    AssistantAction.OpenSettings -> "Opening system settings."
    AssistantAction.OpenCalculator -> "Opening the calculator."
    is AssistantAction.OpenApp -> "Opening ${action.name}."
}
