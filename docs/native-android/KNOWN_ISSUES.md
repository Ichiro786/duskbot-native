# Android 0.5.0 release candidate

## Device checks still required

- Predictive back and shared bounds need a real launcher and gesture check. A test can detect a lingering chat node while a stale graphics layer may only be visible in a screenshot.
- Test the upgrade from 0.4.3, TalkBack, contrast, 200% fonts, hardware keyboard focus, Gemini calls, Bluetooth and wired headset routing. Headsets connected during a call may require toggling Speaker. Older Android versions rely on system routing.
- Backgrounding ends a call. Continuing capture requires a microphone foreground service, an ongoing notification and device validation.
- The benchmark generator requires a paired device. This candidate retains the hand-written baseline profile.

## External dependencies

- Direct email setup remains blocked. The server’s strict email schema requires a plaintext password and rejects extra fields. Add sealed credential support on the server first. The sealed chat card and already-connected mailboxes remain available.
- FCM registration requires all four Firebase build identifiers, an app registration for the package, a workspace sender and a device delivery test. Unconfigured builds retain event-stream notifications.
- Verified HTTPS links require site publication of the release certificate fingerprint and Android verification. Slack links open the plugin without completing the OAuth exchange. A thread-only link may lack a resolved conversation during cold start.
- First-run AI consent needs a product and legal decision. Desktop control lease renewal remains open.

See [VERIFY.md](VERIFY.md) for the release checks and [PARITY.md](PARITY.md) for feature coverage.
