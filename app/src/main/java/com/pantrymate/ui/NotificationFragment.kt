package com.pantrymate.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.pantrymate.MainActivity
import com.pantrymate.R
import com.pantrymate.data.model.expiryAlerts
import com.pantrymate.databinding.FragmentNotificationBinding
import com.pantrymate.notifications.ExpiryNotifications
import com.pantrymate.viewmodel.DataLoadState
import kotlinx.coroutines.flow.combine

class NotificationFragment : BindingFragment<FragmentNotificationBinding>(FragmentNotificationBinding::inflate) {
    private fun ingredientAdapter() = InventoryIngredientAdapter(
        click = { openIngredient(vm, it.id) },
        menu = { row, _ -> showIngredientMenu(vm, row) }
    )
    private val expiredRows = ingredientAdapter()
    private val soonRows = ingredientAdapter()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.expiredList.layoutManager = LinearLayoutManager(requireContext())
        binding.expiredList.adapter = expiredRows
        binding.soonList.layoutManager = LinearLayoutManager(requireContext())
        binding.soonList.adapter = soonRows
        binding.retry.setOnClickListener { vm.loadInventory() }
        binding.permissionAction.setOnClickListener {
            if (ExpiryNotifications.canNotify(requireContext()) || Build.VERSION.SDK_INT < 26) {
                val intent = if (Build.VERSION.SDK_INT >= 26)
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName)
                else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${requireContext().packageName}"))
                startActivity(intent)
            } else (requireActivity() as MainActivity).enableExpiryReminders()
        }
        observe { combine(vm.state, vm.inventoryState) { _, _ -> Unit }.collect { render() } }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val load = vm.inventoryState.value
        val ready = load == DataLoadState.Ready
        val alerts = if (ready) vm.state.value.current.ingredients.expiryAlerts(vm.currentMemberId) else emptyList()
        val expired = alerts.filter { it.days < 0 }
        val soon = alerts.filter { it.days >= 0 }
        expiredRows.submitList(expired.map { toIngredientRow(vm, it, RowKind.NOTIFICATION, compactExpiry = true) })
        soonRows.submitList(soon.map { toIngredientRow(vm, it, RowKind.NOTIFICATION, compactExpiry = true) })
        binding.expiredGroup.isVisible = expired.isNotEmpty()
        binding.soonGroup.isVisible = soon.isNotEmpty()
        binding.expiredCount.text = resources.getQuantityString(R.plurals.expiry_item_count, expired.size, expired.size)
        binding.soonCount.text = resources.getQuantityString(R.plurals.expiry_item_count, soon.size, soon.size)
        binding.emptyState.isVisible = ready && alerts.isEmpty()
        binding.loading.isVisible = load == DataLoadState.Loading
        binding.status.isVisible = !ready
        binding.status.setText(if (load == DataLoadState.Loading) R.string.loading else R.string.error_title)
        binding.retry.isVisible = load == DataLoadState.Error
        val enabled = ExpiryNotifications.canNotify(requireContext())
        binding.permissionStatus.setText(if (enabled) R.string.expiry_permission_on else R.string.expiry_permission_off)
        binding.permissionAction.setText(if (enabled) R.string.expiry_open_settings else R.string.enable_expiry_reminders)
    }

    override fun onDestroyView() {
        binding.expiredList.adapter = null
        binding.soonList.adapter = null
        super.onDestroyView()
    }
}
