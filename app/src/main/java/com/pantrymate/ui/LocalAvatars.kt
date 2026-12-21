package com.pantrymate.ui

import com.pantrymate.R

internal data class LocalAvatar(val id: Int, val drawable: Int, val label: Int)

internal object LocalAvatars {
    // IDs are saved in Firestore. Keep their meaning stable across app versions.
    val options = listOf(
        LocalAvatar(0, 0, R.string.avatar_initials),
        LocalAvatar(1, R.drawable.avatar_avocado, R.string.avatar_avocado),
        LocalAvatar(2, R.drawable.avatar_tomato, R.string.avatar_tomato),
        LocalAvatar(3, R.drawable.avatar_carrot, R.string.avatar_carrot),
        LocalAvatar(4, R.drawable.avatar_broccoli, R.string.avatar_broccoli),
        LocalAvatar(5, R.drawable.avatar_mushroom, R.string.avatar_mushroom),
        LocalAvatar(6, R.drawable.avatar_lemon, R.string.avatar_lemon),
        LocalAvatar(7, R.drawable.avatar_strawberry, R.string.avatar_strawberry),
        LocalAvatar(8, R.drawable.avatar_pumpkin, R.string.avatar_pumpkin),
        LocalAvatar(9, R.drawable.avatar_egg, R.string.avatar_egg),
        LocalAvatar(10, R.drawable.avatar_peas, R.string.avatar_peas)
    )
}
