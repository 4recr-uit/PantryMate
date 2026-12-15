package com.pantrymate

import android.app.Application
import com.google.firebase.FirebaseApp

class PantryMateApp : Application() {

    override fun onCreate() {
        super.onCreate()

        FirebaseApp.initializeApp(this)
    }
}