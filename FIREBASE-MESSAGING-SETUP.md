# Firebase private messaging — Radar Khabar

The website's private-contact feature uses Firebase Authentication (email/password)
and Cloud Firestore. Do not commit Firebase service-account keys or
google-services.json.

## Deploy Firestore rules

1. Open Firebase Console: https://console.firebase.google.com/
2. Select project **radar-khabar**.
3. Open **Firestore Database → Rules**.
4. Replace the rules with the contents of `firestore.rules`, then click **Publish**.

## Set up the site owner/admin

1. In Firebase Console, open **Authentication → Users** and sign in/create the
   account that will be the site's owner.
2. Copy that account's **UID** (not the email).
3. In **Firestore Database → Data**, create collection `admins` and a document
   whose document ID is exactly that UID. Add a field `role` of type string,
   value `admin` (the rules use document existence as the admin marker).
4. Do not make `admins` writable from the website.

The owner/admin UID is not embedded in the public website. A visitor can read
only their own thread; the admin can read and reply to all user threads.
Messages cannot be edited or deleted by clients. Never store passwords or
banking details in messages.

If sign-in fails, check **Authentication → Sign-in method → Email/Password**
is enabled and **Authentication → Settings → Authorized domains** includes
`mo30manam-bit.github.io`.
