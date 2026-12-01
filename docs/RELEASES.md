# Android releases

## Release Candidate channel

Release Candidates are published as GitHub prereleases with tags such as `v0.1.7-rc.1`.
The Android workflow builds the `release` variant, runs `testReleaseUnitTest`, signs the APK,
and attaches it to the GitHub Release. Pushes and pull requests build and test the release
variant but do not publish an APK.

## Permanent signing key

The APK signing key must remain the same for every version installed over an existing
installation. Never regenerate or replace this key after the first signed RC is distributed.

The repository requires these Actions secrets:

- `MOJASZKOLA_KEYSTORE_BASE64`: base64-encoded JKS keystore.
- `MOJASZKOLA_KEYSTORE_PASSWORD`: keystore and key password.

The alias is fixed to `mojaszkola`. The keystore file is materialized only in the runner's
temporary directory and is not committed to the repository.

Configure the two secrets under GitHub repository Settings → Secrets and variables → Actions.
Then push a tag matching `v*` to publish a release. Tags containing `-rc.` are marked as
pre-releases automatically.

## First transition from debug

The existing debug APK was signed with an ephemeral CI debug key. Android cannot install
the permanent-key release APK over it because the signatures differ. The first transition
to the release channel therefore requires uninstalling the debug build once. Subsequent
release updates preserve the application data and Librus sessions, provided the signing key
is kept unchanged.
