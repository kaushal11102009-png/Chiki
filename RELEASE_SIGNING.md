# Chiki release signing setup

The GitHub Actions workflow compiles a debug APK on every push. A signed release is published only after the repository owner configures the four signing secrets below.

## One-time signing key creation

On a trusted computer with Java JDK installed, run:

```bash
keytool -genkeypair -v -keystore chiki-release.jks -alias chiki -keyalg RSA -keysize 2048 -validity 10000
```

Keep the resulting `chiki-release.jks` and both passwords in a safe private backup. **Never commit this file to Git or send it in chat.** Losing it means future updates cannot be signed with the same identity.

## Create the Base64 value

Linux/macOS/Git Bash:
```bash
base64 -w 0 chiki-release.jks
```

PowerShell:
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("chiki-release.jks"))
```

Copy the complete Base64 output privately.

## Add GitHub Actions secrets

Open the repository on GitHub:
**Settings → Secrets and variables → Actions → New repository secret**

Create these exact names:

| Secret name | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Complete Base64 output from the previous step |
| `ANDROID_KEY_ALIAS` | `chiki` (or the alias chosen during key creation) |
| `ANDROID_KEY_PASSWORD` | Password for the key |
| `ANDROID_STORE_PASSWORD` | Password for the keystore |

Do not put passwords or the keystore in source files, commits, issues, or chat messages.

## Publish

After all four secrets exist, open **Actions → Android Build and Release → Run workflow** (or push a commit to `main`). A successful run builds the signed release APK and creates/updates the GitHub Release `v1.0.0`.

## Current workflow guarantees and limits

- Debug compilation is checked by CI.
- Release signing is intentionally skipped when any required secret is missing.
- The workflow does not generate or replace your private signing key.
- Keep the same keystore, alias, and passwords for every future update.
