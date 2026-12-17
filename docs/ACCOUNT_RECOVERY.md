# Password reset and email verification

Login offers **Forgot password?**. The user enters their email, receives the
Firebase reset link, chooses a new password on Firebase's page, and signs in
again. The app shows the same success message for unregistered addresses.

After a successful password login, unverified users see **Verify your email**
instead of entering the kitchen. They can resend the verification email, check
verification after opening the link, or sign out to use another account. This
also applies when restoring an unverified session after restarting the app.
The verification check reloads the Firebase user and refreshes their ID token
before loading their profile and kitchen data.

Signup still sends a verification email. If account and profile creation succeed
but email delivery fails, the account remains available: sign in and resend the
verification email. No new Firestore fields or Android libraries are needed.

Publish the updated `firestore.rules` before using the app. Kitchen, pantry and
shopping access requires the Firebase Auth `email_verified` claim. A user may
still create and read their own profile before verification, as signup needs it.

Use real inboxes to check password reset and verification delivery, including the
spam folder. Existing unverified accounts must verify before accessing kitchens.
Firebase handles the email links; the app does not need a custom link handler.

Firebase API reference: https://firebase.google.com/docs/auth/android/manage-users
