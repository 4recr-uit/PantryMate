# Ingredient expiry reminders

The app uses Android Jetpack WorkManager to check all kitchens belonging to the
signed-in, email-verified user about once every 24 hours when connected to the
network. No Firebase Cloud Messaging, backend scheduler or new Firestore fields
are required.

Only shared ingredients and the current user's personal ingredients are included.
Items must have a positive quantity and a valid expiry date. Expired ingredients,
items expiring today, and items expiring within three days appear in reminders.
The Home expiry count and in-app alerts use the same ownership filter.

Each kitchen has one notification containing expired/expiring counts and up to
five ingredient names. A kitchen alerts at most once per local calendar day on
each device. Further checks update an existing notification silently; dismissing
it prevents it from reappearing that day. Empty or inaccessible kitchens have
their notification removed.

Opening the app, changing the selected pantry's contents, or changing kitchen
membership also queues a check after a short delay. Notification taps wait for
authentication and membership loading, then open the matching kitchen's alerts.
A tap for a different account or an inaccessible kitchen displays a message.

Android 13+ asks for notification permission after login. If permission is denied
or the notification channel is disabled, the in-app alerts screen provides
**Enable expiry reminders** to request permission again or open system settings.
In-app expiry lists continue to work without notification permission.

Signing out or switching accounts cancels reminders and removes old notifications.
Foreground membership updates remove notifications for kitchens the user leaves,
is removed from, or that are deleted. When the app is closed, those changes are
checked on the next background run. Workers recheck authentication and membership
and cannot publish for a previous login session.

Android may delay background work for battery or network reasons. This is not an
exact-time alarm, and a force-stopped app must be opened again before background
reminders resume. Reminder preferences store only session IDs, kitchen IDs and
dates of sent notifications; no pantry contents are saved for offline use. They
are excluded from backup and device transfer.

References:

- [WorkManager scheduling](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work)
- [Notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission)
