# baresip+ M3

Unofficial builds of [baresip+](https://github.com/juha-h/baresip-studio), the SIP client
for Android with audio and video calls, with a custom **Material 3** colour scheme,
typography and shapes. Builds are made automatically for every upstream baresip+ release,
signed, and published here and in a self-hosted F-Droid repository. The app installs next
to the official baresip+ (application ID `re.giope.baresipplus.m3`).

All credit for the app goes to Juha Heinanen and the baresip project. The native libraries
are taken unchanged from the official upstream release APK of the same version. How the
fork works: [CUSTOM.md](../CUSTOM.md).

## Install from the F-Droid repository

[![Add the repository](https://giopera.github.io/baresip-plus-m3/qr.png)](https://giopera.github.io/baresip-plus-m3/repo?fingerprint=13222F3C4E1A049F78EF75A3EB586AD7D40A57F0CDC3E298D2967B69CD34F763)

Repository URL (with the signing key fingerprint):

```
https://giopera.github.io/baresip-plus-m3/repo?fingerprint=13222F3C4E1A049F78EF75A3EB586AD7D40A57F0CDC3E298D2967B69CD34F763
```

- **F-Droid**: open the link above on your phone, or scan the QR code, then confirm
  *Add repository*. Alternatively: Settings → Repositories → **+**, and paste the URL. Then
  search for *baresip+ M3*.
- **Droid-ify**: Settings → Repositories → **+** → paste the URL. The fingerprint is
  filled in from the link, or paste
  `13222F3C4E1A049F78EF75A3EB586AD7D40A57F0CDC3E298D2967B69CD34F763`.
- **Neo Store**: Settings → Repositories → **+** → paste the URL and the fingerprint.

For updates that install without prompting, enable the client's automatic install option
(F-Droid: *Automatically install updates*; Droid-ify: *Auto-update apps*). Install the app
from that client so it can update it.

## Alternative: Obtainium or plain downloads

[Obtainium](https://github.com/ImranR98/Obtainium) can track this repository's
[GitHub Releases](https://github.com/giopera/baresip-plus-m3/releases) directly: add
`https://github.com/giopera/baresip-plus-m3` as an app source. Each release also has the APK,
its SHA-256 checksum, and a link to the exact source tag it was built from.

APK signing certificate SHA-256:
`015fbbbec9e2063c1e708873cc1e772ff71dd36e75d9a95b0947f58ae02f4770`

## License

BSD-3-Clause, like upstream (see [LICENSE](../LICENSE)).
