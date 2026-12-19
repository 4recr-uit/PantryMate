# Kitchen membership

In Kitchen members, a member can choose **Leave kitchen**. The owner can use
the menu beside another member to remove them or transfer ownership.
The owner must transfer ownership before leaving; a sole owner can delete
the kitchen from My kitchens instead.

Leaving and removing a member offer two choices:

- Keep their personal pantry items as Shared. These items increment their
  revision so an old edit cannot overwrite the ownership change.
- Delete their personal pantry items. Shared items and other members' items
  remain in the kitchen.

Shopping assignments represent the buyer, so the departing person's shopping
items stay in the list and become unassigned in both cases.

Membership removal, pantry cleanup and shopping unassignment use one Firestore
transaction. Ownership transfer changes both roles in one transaction. The
existing kitchen listener updates roles and removes inaccessible kitchens.
Ingredient and shopping assignment writes recheck that the assigned member
still exists, preventing a stale form from assigning items to a departed user.

## Firebase setup

Publish the full repository `firestore.rules` in Firebase Console before testing
these features. This change does not deploy rules automatically.

New kitchens store `ownerId`. Transferring ownership also writes this field,
so existing kitchens work without manual migration. The `members` roles remain
the source used to check permissions. Rules validate that only the current owner
can transfer and that exactly the old and new owner's roles change.

