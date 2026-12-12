# Android 0.5.0 release candidate

## Device checks still required

- Predictive back and shared bounds need a real launcher and gesture check. A test can detect a lingering chat node while a stale graphics layer may only be visible in a screenshot.
- Test the upgrade from 0.4.3, TalkBack, contrast, 200% fonts, hardware keyboard focus, Gemini calls, Bluetooth and wired headset routing. Headsets connected during a call may require toggling Speaker. Older Android versions rely on system routing.
- Verify screen-off calls and notification actions on Android 14 and later. If notifications are disabled, return to the call screen to end capture. Leaving that screen ends the call.
- The benchmark generator requires a paired device. This candidate retains the hand-written baseline profile.

## External dependencies

- Direct email stays off until the workspace advertises `sealedConnect: true` on `GET /api/email`. This is a proposed contract. The server must add `email.connect` to `SealPurpose`, accept a sealed envelope on `POST /api/email/accounts`, unseal with an empty target and validate address and password before connecting. Current strict plaintext-only servers can still use sealed request cards. Custom mail hosts need desktop setup.
- FCM requires a Firebase Android registration for `bot.dusk.nativeapp` (separate registrations for suffixed packages), build inputs `DUSK_FCM_APP_ID`, `DUSK_FCM_API_KEY`, `DUSK_FCM_PROJECT_ID` and `DUSK_FCM_SENDER_ID`, and a relay or workspace sender on that project. Unconfigured builds retain event-stream notices. Encrypted push previews and the mobile heartbeat remain open.
- The owner of dusk.bot must add `bot.dusk.nativeapp` to `https://dusk.bot/.well-known/assetlinks.json` with relation `delegate_permission/common.handle_all_urls` and SHA-256 fingerprints of the distributed release and Play app-signing certificates. The existing mobile package entry cannot verify the native package.
- Slack returns need a setup started on the original workspace by an admin. Native provisioning and separate app-token sign-ins remain open. ChatGPT plan sign-in requires the host computer because the server denies remote browser PKCE. OAuth survives rotation, but process death requires restarting. No automatic localhost listener.
- Play publication still requires a developer account, upload signing, Play app signing and review of microphone service use. The Play build excludes the APK installer permission and updater entry point.
- First-run AI consent needs a product and legal decision. Desktop control lease renewal remains open.

See [VERIFY.md](VERIFY.md) for the release checks and [PARITY.md](PARITY.md) for feature coverage.
