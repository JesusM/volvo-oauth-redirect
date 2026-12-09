# VolController

A Kotlin Multiplatform app (Android and iOS, Compose Multiplatform UI) to see and control a Volvo
car through the [Volvo Connected Vehicle API](https://developer.volvocars.com/apis/connected-vehicle/v2/).

This repository also hosts, on GitHub Pages, the two public pages the Volvo developer portal asks for:

- `index.html`: the OAuth redirect page, `https://jesusm.github.io/volvo-oauth-redirect/`. Volvo ID
  sends the user back here and the page forwards a well-formed response to the app through
  `com.jesusm.volcontroller://oauth2redirect`. The app checks the `state` against the one it saved.
- `terms/index.html`: the terms and conditions.

## Layout

| Folder | What it holds |
|---|---|
| `shared/` | Sign-in (authorization code + PKCE, token refresh), API client, view model and Compose screens |
| `androidApp/` | Android entry point and the app-link intent filter |
| `iosApp/` | SwiftUI entry point; Xcode project generated with XcodeGen |

## Credentials

Register the app in the Volvo Cars developer portal with the redirect URI above. The app signs in
through the new Volvo ID service (`auth.volvocars.com`), so it needs an application created after
Volvo's Keycloak migration: its client ID starts with `vid-dc-`. Clients starting with `dc-` belong to
the old service, which stops on 31 January 2027. Give the application the scopes listed in
`VolvoConfig.DEFAULT_SCOPES` (Connected Vehicle and Energy APIs). Then:

- **Android**: add `volvo.clientId`, `volvo.clientSecret` and `volvo.apiKey` to `local.properties`.
- **iOS**: copy `iosApp/Configuration/Secrets.xcconfig.example` to `Secrets.xcconfig` and fill it in.

Neither file is committed.

To build an Android APK on GitHub instead, add the repository secrets `VOLVO_CLIENT_ID`,
`VOLVO_CLIENT_SECRET` and `VOLVO_API_KEY` (Settings > Secrets and variables > Actions), then run the
**Android APK** workflow from the Actions tab and download `volcontroller-debug-apk` from the run.
The repository is public, so anyone signed in to GitHub can download that APK and read the client
secret out of it; it is kept for three days.

## Build

```sh
./gradlew :shared:jvmTest                # shared unit tests, no device needed
./gradlew :androidApp:assembleDebug      # needs the Android SDK with platform 37.2 (ANDROID_HOME or local.properties)
cd iosApp && xcodegen && open VolController.xcodeproj   # on a Mac
```

## Known gaps

- Tokens are encrypted with an Android Keystore key on Android and kept in the Keychain on iOS;
  neither store has been exercised on a real device yet.
- The client secret ships inside the app, which the Volvo portal allows for this kind of app but
  can be extracted from the binary.
