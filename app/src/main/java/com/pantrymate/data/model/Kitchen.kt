package com.pantrymate.data.model

data class Kitchen(
    val id: String = "",
    val name: String = "",
    val code: String = "",
    val members: Map<String, KitchenMember> = emptyMap(),
    val ownerId: String = ""
) {
    @get:com.google.firebase.firestore.Exclude
    val memberCount get() = members.size

    fun removeMember(actor: String, target: String): Kitchen {
        val caller = checkNotNull(members[actor])
        val member = checkNotNull(members[target])
        check(actor == target || caller.role == "Owner")
        check(member.role != "Owner") { "Transfer ownership before leaving" }
        return copy(members = members - target)
    }

    fun transferOwnership(actor: String, target: String): Kitchen {
        val caller = checkNotNull(members[actor])
        val successor = checkNotNull(members[target])
        check(caller.role == "Owner" && actor != target && successor.role == "Member")
        return copy(ownerId = target, members = members + mapOf(
            actor to caller.copy(role = "Member"),
            target to successor.copy(role = "Owner")
        ))
    }
}
