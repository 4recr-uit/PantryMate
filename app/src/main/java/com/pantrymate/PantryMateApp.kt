package com.pantrymate

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.pantrymate.notifications.ExpiryNotifications
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings

class PantryMateApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Language.initialize(this)
        Appearance.apply(this)
        if (FirebaseApp.initializeApp(this) != null) {
            installAppCheck()
            FirebaseFirestore.getInstance().firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                .build()
            ExpiryNotifications.createChannel(this)
            FirebaseAuth.getInstance().addAuthStateListener { auth ->
                val user = auth.currentUser
                if (user?.isEmailVerified == true) ExpiryNotifications.start(this, user.uid)
                else ExpiryNotifications.stop(this)
            }
        }
    }
}
