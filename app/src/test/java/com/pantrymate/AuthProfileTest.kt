package com.pantrymate

import androidx.lifecycle.ViewModelStore
import com.pantrymate.data.model.AuthUser
import com.pantrymate.data.model.UserData
import com.pantrymate.data.repo.AuthDataSource
import com.pantrymate.data.repo.ProfileDataSource
import com.pantrymate.viewmodel.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthProfileTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val auth = FakeAuth()
    private val profiles = FakeProfiles()
    private val anhTuan = UserData("user-1", "anhtuan@example.com", "Anh Tuan")

    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun cleanup() { store.clear(); Dispatchers.resetMain() }
    private fun model() = AuthViewModel(auth, profiles).also { store.put("auth", it) }

    @Test fun restoredSessionLoadsFirestoreName() = runTest(dispatcher) {
        auth.current = AuthUser(anhTuan.uid, anhTuan.email)
        auth.ids.value = anhTuan.uid
        profiles.profile = anhTuan
        val vm = model()
        runCurrent()
        assertEquals(anhTuan, vm.uiState.value.profile)
        assertEquals(AuthState.Authenticated(anhTuan.uid), vm.uiState.value.authState)
    }

    @Test fun loginWaitsForProfileBeforePublishingAuthenticatedState() = runTest(dispatcher) {
        profiles.profile = anhTuan
        profiles.gate = CompletableDeferred()
        val vm = model()
        runCurrent()
        vm.login(anhTuan.email, "password")
        runCurrent()
        assertTrue(vm.uiState.value.isLoading)
        assertNull(vm.uiState.value.profile)
        assertFalse(vm.uiState.value.authState is AuthState.Authenticated)
        profiles.gate!!.complete(Unit)
        runCurrent()
        assertEquals("Anh Tuan", vm.uiState.value.profile?.displayName)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test fun missingProfileSignsOutInsteadOfShowingDemoIdentity() = runTest(dispatcher) {
        val vm = model()
        runCurrent()
        vm.login(anhTuan.email, "password")
        runCurrent()
        assertNull(auth.current)
        assertNull(vm.uiState.value.profile)
        assertEquals(AuthState.Unauthenticated, vm.uiState.value.authState)
    }

    @Test fun failedRestoreClearsSession() = runTest(dispatcher) {
        auth.current = AuthUser(anhTuan.uid, anhTuan.email)
        auth.ids.value = anhTuan.uid
        profiles.fail = true
        val vm = model()
        runCurrent()
        assertNull(auth.current)
        assertNull(vm.uiState.value.profile)
        assertEquals(AuthState.Unauthenticated, vm.uiState.value.authState)
    }

    @Test fun signupSavesNameAndReturnsToSignedOutState() = runTest(dispatcher) {
        val vm = model()
        runCurrent()
        vm.signup(anhTuan.email, "password", " Anh Tuan ")
        runCurrent()
        assertEquals(anhTuan, profiles.profile)
        assertTrue(auth.verificationSent)
        assertNull(vm.uiState.value.profile)
        assertEquals(AuthState.Unauthenticated, vm.uiState.value.authState)
    }

    @Test fun changingAccountClearsLocalEditsAndNeverFallsBackToAlex() = runTest(dispatcher) {
        val vm = PantryViewModel(
            object : com.pantrymate.data.repo.KitchenRepo() {
                val kitchens = mutableMapOf<String, com.pantrymate.data.model.Kitchen>()
                override fun observeKitchens(uid: String) = kotlinx.coroutines.flow.flow {
                    emit(listKitchens(uid))
                }
                override suspend fun listKitchens(uid: String) = listOfNotNull(kitchens[uid])
                override suspend fun createKitchen(uid: String, name: String) =
                    com.pantrymate.data.model.Kitchen("id", name, "id").also { kitchens[uid] = it }
                override suspend fun joinKitchen(uid: String, code: String) = kitchens[uid]
            }
        )
        store.put("pantry", vm)
        vm.authenticated("Anh Tuan", anhTuan.email, anhTuan.uid)
        vm.createKitchen("Private kitchen")
        runCurrent()
        vm.authenticated("Anh Tuan", anhTuan.email, anhTuan.uid)
        assertTrue(vm.state.value.kitchens.any { it.name == "Private kitchen" })
        vm.authenticated("", "second@example.com", "user-2")
        assertFalse(vm.state.value.kitchens.any { it.name == "Private kitchen" })
        assertEquals("second", vm.state.value.displayName)
        vm.demo()
        assertEquals("Alex Morgan", vm.state.value.displayName)
        vm.authenticated("Anh Tuan", anhTuan.email, anhTuan.uid)
        assertEquals("Anh Tuan", vm.state.value.displayName)
        assertFalse(vm.state.value.demo)
    }

    private class FakeAuth : AuthDataSource {
        val ids = MutableStateFlow<String?>(null)
        var current: AuthUser? = null
        var verificationSent = false
        override fun observeAuthState() = ids
        override fun getCurrentUser() = current
        override suspend fun login(email: String, password: String) =
            AuthUser("user-1", email).also { current = it; ids.value = it.uid }
        override suspend fun signup(email: String, password: String) = login(email, password)
        override fun logout() { current = null; ids.value = null }
        override suspend fun sendEmailVerification() { verificationSent = true }
        override suspend fun rollbackSignup() { logout() }
    }

    private class FakeProfiles : ProfileDataSource {
        var profile: UserData? = null
        var fail = false
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun getProfile(uid: String): UserData? {
            gate?.await()
            if (fail) error("offline")
            return profile
        }
        override suspend fun createProfile(user: UserData) { profile = user }
        override suspend fun deleteUser(uid: String) { profile = null }
    }
}
