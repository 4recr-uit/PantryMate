package com.pantrymate

import androidx.lifecycle.ViewModelStore
import com.pantrymate.data.model.*
import com.pantrymate.data.repo.*
import com.pantrymate.viewmodel.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class KitchenSyncTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val remote = FakeKitchens()
    private val inventories = FakeInventory()
    private val shopping = FakeShopping()
    private lateinit var vm: PantryViewModel
    private fun kitchen(id: String, vararg uids: String) = Kitchen(
        id, id, id, uids.associateWith { KitchenMember(it, it, if (it == "owner") "Owner" else "Member") }
    )

    @Before fun setup() {
        Dispatchers.setMain(dispatcher)
        vm = PantryViewModel(remote, inventories, shopping)
        store.put("pantry", vm)
    }
    @After fun cleanup() { store.clear(); Dispatchers.resetMain() }

    @Test fun newMemberUpdatesSelectedKitchenWithoutRefreshOrRestartingDataListeners() = runTest(dispatcher) {
        remote.data.value = listOf(kitchen("first", "owner"), kitchen("second", "owner"))
        vm.authenticated("Owner", "owner@example.com", "owner")
        runCurrent()
        vm.selectKitchen("second")
        runCurrent()
        vm.inventoryQuery = "milk"
        val inventoryStarts = inventories.starts
        val shoppingStarts = shopping.starts
        remote.data.value = listOf(kitchen("first", "owner"), kitchen("second", "owner", "new-member"))
        runCurrent()
        assertEquals("second", vm.state.value.selected)
        assertEquals(2, vm.state.value.kitchen.memberCount)
        assertEquals(setOf("owner", "new-member"), vm.members.map { it.id }.toSet())
        assertEquals("milk", vm.inventoryQuery)
        assertEquals("Milk", vm.state.value.current.ingredients.single().name)
        assertEquals(inventoryStarts, inventories.starts)
        assertEquals(shoppingStarts, shopping.starts)
        assertEquals(1, remote.active)
    }

    @Test fun anotherKitchenMembershipUpdatesWithoutChangingSelection() = runTest(dispatcher) {
        remote.data.value = listOf(kitchen("first", "owner"), kitchen("second", "owner"))
        vm.authenticated("Owner", "owner@example.com", "owner")
        runCurrent()
        remote.data.value = listOf(kitchen("first", "owner"), kitchen("second", "owner", "new-member"))
        runCurrent()
        assertEquals("first", vm.state.value.selected)
        assertEquals(2, vm.state.value.kitchens.last().memberCount)
    }

    @Test fun switchingAccountStopsOldSubscription() = runTest(dispatcher) {
        remote.data.value = listOf(kitchen("first", "owner"), kitchen("other", "other-user"))
        vm.authenticated("Owner", "owner@example.com", "owner")
        runCurrent()
        vm.authenticated("Other", "other@example.com", "other-user")
        runCurrent()
        assertEquals(1, remote.active)
        assertEquals(listOf("other"), vm.state.value.kitchens.map { it.id })
        remote.data.value = remote.data.value + kitchen("private", "owner")
        runCurrent()
        assertEquals(listOf("other"), vm.state.value.kitchens.map { it.id })
    }

    @Test fun demoStopsAllRemoteSubscriptions() = runTest(dispatcher) {
        remote.data.value = listOf(kitchen("first", "owner"))
        vm.authenticated("Owner", "owner@example.com", "owner")
        runCurrent()
        vm.demo()
        runCurrent()
        val before = vm.state.value
        remote.data.value = listOf(kitchen("different", "owner"))
        runCurrent()
        assertEquals(0, remote.active)
        assertEquals(0, inventories.active)
        assertEquals(0, shopping.active)
        assertEquals(before, vm.state.value)
    }

    @Test fun removedKitchenSelectsRemainingKitchenAndRestartsItsData() = runTest(dispatcher) {
        remote.data.value = listOf(kitchen("first", "owner"), kitchen("second", "owner"))
        vm.authenticated("Owner", "owner@example.com", "owner")
        runCurrent()
        vm.inventoryQuery = "milk"
        remote.data.value = listOf(kitchen("second", "owner"))
        runCurrent()
        assertEquals("second", vm.state.value.selected)
        assertEquals("", vm.inventoryQuery)
        assertEquals("second", inventories.lastKitchen)
        assertEquals(1, inventories.active)
        assertEquals(1, shopping.active)
    }

    @Test fun listenerFailureCanBeRetriedWithoutDuplicatingSubscriptions() = runTest(dispatcher) {
        remote.fail = true
        vm.authenticated("Owner", "owner@example.com", "owner")
        runCurrent()
        assertEquals(DataLoadState.Error, vm.loadState.value)
        remote.fail = false
        remote.data.value = listOf(kitchen("first", "owner"))
        vm.refresh()
        runCurrent()
        assertEquals(DataLoadState.Ready, vm.loadState.value)
        assertEquals(1, remote.active)
        assertEquals("first", vm.state.value.selected)
    }

    @Test fun clearingViewModelReleasesSubscriptions() = runTest(dispatcher) {
        remote.data.value = listOf(kitchen("first", "owner"))
        vm.authenticated("Owner", "owner@example.com", "owner")
        runCurrent()
        store.clear()
        runCurrent()
        assertEquals(0, remote.active)
        assertEquals(0, inventories.active)
        assertEquals(0, shopping.active)
    }

    @Test fun ownerDeletionUpdatesEveryMembersKitchenList() = runTest(dispatcher) {
        remote.data.value = listOf(kitchen("shared", "owner", "member"))
        vm.authenticated("Owner", "owner@example.com", "owner")
        val memberVm = PantryViewModel(remote, FakeInventory(), FakeShopping())
        store.put("member", memberVm)
        memberVm.authenticated("Member", "member@example.com", "member")
        runCurrent()
        var success: Boolean? = null
        vm.deleteKitchen("shared") { success = it }
        runCurrent()
        assertEquals(true, success)
        assertTrue(vm.state.value.kitchens.isEmpty())
        assertTrue(memberVm.state.value.kitchens.isEmpty())
        assertEquals("", memberVm.state.value.selected)
        assertTrue(vm.deletingKitchens.value.isEmpty())
    }

    @Test fun memberCannotRequestDeletion() = runTest(dispatcher) {
        remote.data.value = listOf(kitchen("shared", "owner", "member"))
        vm.authenticated("Member", "member@example.com", "member")
        runCurrent()
        var success: Boolean? = null
        assertFalse(vm.canDeleteKitchen("shared"))
        vm.deleteKitchen("shared") { success = it }
        runCurrent()
        assertEquals(false, success)
        assertEquals(0, remote.deleteCalls)
        assertEquals(1, vm.state.value.kitchens.size)
    }

    @Test fun failedDeleteKeepsKitchenAndAllowsRetry() = runTest(dispatcher) {
        remote.data.value = listOf(kitchen("shared", "owner"))
        vm.authenticated("Owner", "owner@example.com", "owner")
        runCurrent()
        remote.deleteFailure = true
        var success: Boolean? = null
        vm.deleteKitchen("shared") { success = it }
        runCurrent()
        assertEquals(false, success)
        assertEquals(1, vm.state.value.kitchens.size)
        assertTrue(vm.deletingKitchens.value.isEmpty())
        remote.deleteFailure = false
        vm.deleteKitchen("shared") { success = it }
        runCurrent()
        assertEquals(true, success)
        assertTrue(vm.state.value.kitchens.isEmpty())
    }

    @Test fun repeatedDeleteDoesNotSendDuplicateRequests() = runTest(dispatcher) {
        remote.data.value = listOf(kitchen("shared", "owner"))
        vm.authenticated("Owner", "owner@example.com", "owner")
        runCurrent()
        remote.deleteGate = CompletableDeferred()
        vm.deleteKitchen("shared") {}
        runCurrent()
        var duplicate: Boolean? = null
        vm.deleteKitchen("shared") { duplicate = it }
        runCurrent()
        assertEquals(false, duplicate)
        assertEquals(1, remote.deleteCalls)
        remote.deleteGate!!.complete(Unit)
        runCurrent()
        assertTrue(vm.deletingKitchens.value.isEmpty())
    }

    @Test fun deletionResultDoesNotChangeNewAccountSession() = runTest(dispatcher) {
        remote.data.value = listOf(kitchen("shared", "owner"), kitchen("private", "other"))
        vm.authenticated("Owner", "owner@example.com", "owner")
        runCurrent()
        remote.deleteGate = CompletableDeferred()
        var callback = false
        vm.deleteKitchen("shared") { callback = true }
        runCurrent()
        vm.authenticated("Other", "other@example.com", "other")
        runCurrent()
        remote.deleteGate!!.complete(Unit)
        runCurrent()
        assertFalse(callback)
        assertEquals(listOf("private"), vm.state.value.kitchens.map { it.id })
    }

    @Test fun demoDeletionIsLocalAndOwnerOnly() = runTest(dispatcher) {
        vm.demo()
        runCurrent()
        assertTrue(vm.canDeleteKitchen("maple"))
        assertFalse(vm.canDeleteKitchen("loft"))
        vm.deleteKitchen("maple") {}
        runCurrent()
        assertEquals(0, remote.deleteCalls)
        assertEquals(listOf("loft"), vm.state.value.kitchens.map { it.id })
        assertFalse("maple" in vm.state.value.data)
    }
    private class FakeKitchens : KitchenRepo() {
        val data = MutableStateFlow<List<Kitchen>>(emptyList())
        var fail = false
        var active = 0
        var deleteCalls = 0
        var deleteFailure = false
        var deleteGate: CompletableDeferred<Unit>? = null
        override suspend fun deleteKitchen(uid: String, kitchenId: String) {
            deleteCalls++
            deleteGate?.await()
            check(!deleteFailure)
            check(data.value.first { it.id == kitchenId }.members[uid]?.role == "Owner")
            data.value = data.value.filterNot { it.id == kitchenId }
        }
        override fun observeKitchens(uid: String) = flow {
            if (fail) error("permission denied")
            active++
            try { data.collect { emit(it.filter { kitchen -> uid in kitchen.members }) } }
            finally { active-- }
        }
    }
    private class FakeInventory : InventoryRepo() {
        var starts = 0
        var active = 0
        var lastKitchen = ""
        override fun observe(kitchenId: String): Flow<Inventory> = flow {
            starts++; active++; lastKitchen = kitchenId
            try {
                emit(Inventory(kitchenId, kitchenId, listOf(Ingredient("milk", "Milk", 1.0, "L", "Fridge", today()))))
                awaitCancellation()
            } finally { active-- }
        }
    }
    private class FakeShopping : ShoppingRepo() {
        var starts = 0
        var active = 0
        override fun observe(kitchenId: String): Flow<Shopping> = flow {
            starts++; active++
            try { emit(Shopping(kitchenId, kitchenId)); awaitCancellation() }
            finally { active-- }
        }
    }
}
