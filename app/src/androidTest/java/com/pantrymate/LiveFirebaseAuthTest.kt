package com.pantrymate

import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.pantrymate.data.model.UserData
import com.pantrymate.data.repo.AuthRepo
import com.pantrymate.data.repo.ProfileRepo
import com.pantrymate.viewmodel.AuthState
import com.pantrymate.viewmodel.AuthViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Explicit opt-in only: creates and deletes a disposable account in the configured project. */
@RunWith(AndroidJUnit4::class)
class LiveFirebaseAuthTest {
    @Test fun firestoreProfileSurvivesLoginAndSessionRestore() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveFirebase") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = FirebaseApp.initializeApp(
            instrumentation.targetContext, FirebaseApp.getInstance().options,
            "auth-test-" + UUID.randomUUID()
        )
        val firebaseAuth = FirebaseAuth.getInstance(app)
        val auth = AuthRepo(firebaseAuth)
        val profiles = ProfileRepo(FirebaseFirestore.getInstance(app))
        val email = "pantrymate-test-" + UUID.randomUUID() + "@example.com"
        val password = UUID.randomUUID().toString()
        val store = ViewModelStore()
        var created = false
        var uid: String? = null
        try {
            withTimeout(60_000) {
                val user = auth.signup(email, password)
                uid = user.uid
                created = true
                val expected = UserData(user.uid, email, "Anh Tuan")
                profiles.createProfile(expected)
                lateinit var vm: AuthViewModel
                instrumentation.runOnMainSync {
                    vm = AuthViewModel(auth, profiles)
                    store.put("auth", vm)
                }
                val restored = vm.uiState.first { it.authState != AuthState.Initializing }
                assertEquals(expected, restored.profile)
                instrumentation.runOnMainSync { vm.logout() }
                assertNull(vm.uiState.value.profile)
                instrumentation.runOnMainSync { vm.login(email, password) }
                val loggedIn = vm.uiState.first { !it.isLoading }
                assertEquals(AuthState.Authenticated(user.uid), loggedIn.authState)
                assertEquals("Anh Tuan", loggedIn.profile?.displayName)
                assertEquals(email, loggedIn.profile?.email)
            }
        } finally {
            instrumentation.runOnMainSync { store.clear() }
            try {
                if (created) withTimeout(30_000) {
                    if (firebaseAuth.currentUser == null) auth.login(email, password)
                    try {
                        profiles.deleteUser(requireNotNull(uid))
                    } finally {
                        firebaseAuth.currentUser?.delete()?.await()
                    }
                }
            } finally {
                app.delete()
            }
        }
    }
}
