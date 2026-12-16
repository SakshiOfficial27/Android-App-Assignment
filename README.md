# ContactSync
Android (Java) app with Firebase login, roles, record CRUD and contact sync.

## Project setup
1. Open the folder in Android Studio (JDK 17, Android SDK 34).
2. Add `app/google-services.json` (below), then let Gradle sync.
3. Run on a device or emulator (Android 7.0+).
4. APK: Build > Build APK(s), output in `app/build/outputs/apk/debug/`.

## Firebase configuration
1. Create a Firebase project and add an Android app with package `com.gt.contactsync`.
2. Download `google-services.json` into `app/`.
3. Authentication > Sign-in method: enable Email/Password.
4. Create a Firestore database.
5. Paste `firestore.rules` into Firestore > Rules and publish.
6. First admin: register in the app, then set `role` to `admin` on your `users/{uid}` document in the console. Later admins can be assigned in the app.

## Architecture
Simple Activity-based design with Firestore as the data layer.
- `BaseActivity`: auth guard and loading/toast helpers
- `LoginActivity`: register, login by email or username, FCM token
- `MainActivity`: dashboard, sync status, role-based navigation, logout
- `ListActivity`: RecyclerView with search and filter for records, contacts and users (admin)
- `SyncWorker`: manual and 15-minute background sync with WorkManager
- `TokenService`: refreshed FCM tokens

Data: `users/{uid}` (profile, role, fcmToken, lastSync), `users/{uid}/records`, `users/{uid}/contacts`, `usernames/{name}`.

Session: Firebase Auth keeps the user signed in until logout.
Duplicates: the normalised phone number is the contact's document ID.

## Known limitations
- Sync adds and updates contacts; deletions on the phone are not removed from the cloud.
- Contacts without a phone number are skipped.
- Username login lets anyone who knows a username look up its email. A Cloud Function would avoid this.
- Background sync starts working once contacts permission has been granted.

## Libraries
Firebase Auth, Firestore, Cloud Messaging (BoM 33.5.1), AndroidX AppCompat, RecyclerView, WorkManager, Material Components.

## Screenshots
Add to `screenshots/`: login, dashboard, records, delete dialog, contacts, sync progress, admin users.
