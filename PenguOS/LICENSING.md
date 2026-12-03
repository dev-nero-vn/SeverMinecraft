# PenguOS licensing and source protection

## PenguOS-owned material

Unless a later signed release states otherwise, PenguOS-owned application code, original UI, assets, product scripts, branding and documentation are proprietary and all rights are reserved. Permission to install a binary does not grant permission to redistribute, repackage, reverse engineer for redistribution, or publish modified copies of PenguOS-owned material, except where applicable law gives rights that cannot be waived.

## Third-party software

PRoot is GPL-2.0. noVNC is MPL-2.0. Other bundled libraries, desktop packages, fonts, themes and distro packages have their own licenses. Their license terms continue to apply and must not be hidden by the PenguOS proprietary notice. Include a third-party notices screen and the source/license material required by each license.

## Protection strategy

- Keep product source and signing credentials in a private repository and protected CI secrets.
- Sign release APKs with an owner-controlled upload key stored outside the source repository.
- Enable R8 shrinking/obfuscation for release builds only, while retaining mapping files privately for crash diagnosis.
- Keep server-side signing keys, paid entitlement checks and private service credentials out of the APK.
- Publish checksums and a verified download source.
- Do not deliberately inflate or scramble source code. Obfuscated, unreadable code increases debugging cost and does not prevent determined copying.
- No technical measure can guarantee that an APK will never be copied or reverse-engineered; licensing, controlled source access, signing and a careful release process provide layered protection.
