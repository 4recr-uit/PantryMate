package com.pantrymate.notifications

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.pantrymate.data.model.Inventory
import com.pantrymate.data.model.expiryAlerts
import com.pantrymate.data.repo.KitchenRepo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

class ExpiryWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        if (FirebaseApp.getApps(applicationContext).isEmpty()) return Result.success()
        val uid = inputData.getString(ExpiryNotifications.EXTRA_UID) ?: return Result.success()
        val session = inputData.getString(ExpiryNotifications.SESSION) ?: return Result.success()
        fun current() = ExpiryNotifications.isCurrent(applicationContext, uid, session)
        if (!current() || !ExpiryNotifications.canNotify(applicationContext)) return Result.success()
        try {
            val user = FirebaseAuth.getInstance().currentUser ?: return Result.success()
            user.reload().await()
            user.getIdToken(true).await()
            if (!user.isEmailVerified) {
                ExpiryNotifications.stop(applicationContext, uid, session)
                return Result.success()
            }
            if (!current()) return Result.success()
            val kitchens = KitchenRepo().listKitchens(uid)
            ExpiryNotifications.retainKitchens(applicationContext, uid, kitchens.map { it.id }.toSet(), session)
            var failed = false
            for (kitchen in kitchens) {
                if (!current()) return Result.success()
                try {
                    val snapshot = FirebaseFirestore.getInstance().collection("inventories")
                        .whereEqualTo("kitchen_id", kitchen.id).get(Source.SERVER).await()
                    val ingredients = snapshot.toObjects(Inventory::class.java).flatMap { it.ingredients }
                    ExpiryNotifications.show(applicationContext, uid, session, kitchen, ingredients.expiryAlerts(uid))
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        // The user may have left or been removed since the kitchen query.
                        ExpiryNotifications.show(applicationContext, uid, session, kitchen, emptyList())
                    } else {
                        Log.w("ExpiryWorker", "Could not read pantry for expiry reminders", e)
                        failed = true
                    }
                }
            }
            return if (failed && runAttemptCount < 3) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            ExpiryNotifications.stop(applicationContext, uid, session)
            return Result.success()
        } catch (e: Exception) {
            Log.w("ExpiryWorker", "Could not refresh expiry reminders", e)
            return if (current() && runAttemptCount < 3) Result.retry() else Result.success()
        }
    }
}
