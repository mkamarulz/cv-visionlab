# VisionLab Release Artifacts

This directory stores packaged Android builds, metadata, and integrity checksums for **VisionLab**.

## Contents

- `VisionLab-debug.apk` — Universal debug build (includes on-device ML Kit native libraries across ABIs).
- `output-metadata.json` — AGP build output metadata (version code, version name, variant, APK filename).
- `SHA256SUMS.txt` — SHA-256 verification checksums for each artifact.

## Verifying Checksums

```bash
sha256sum -c SHA256SUMS.txt
```

## GitHub Push Note (Git LFS & Releases)

The universal debug APK is ~230 MB because Google ML Kit bundles native inference libraries for multiple CPU architectures.

- **GitHub's standard push limit is 100 MB per file.** `.gitattributes` configures **Git LFS** for `release/*.apk` and `release/*.aab` so large binaries can be tracked safely:
  ```bash
  git lfs install
  git lfs track "release/*.apk" "release/*.aab"
  ```
- **GitHub Releases** supports binary assets up to **2 GB** per file. Pushing a version tag (e.g., `git tag v1.0.0 && git push origin v1.0.0`) triggers `.github/workflows/android-ci.yml` to build, test, analyze with **Android CLI**, upload `release/` artifacts, and publish a GitHub Release automatically.

## Signed Production Releases

To produce signed release APK/AAB files in CI, add the following repository secrets in **GitHub → Settings → Secrets and variables → Actions**:

- `KEYSTORE_BASE64` — Base64-encoded upload keystore (`.jks`)
- `STORE_PASSWORD` — Keystore password
- `KEY_PASSWORD` — Upload key password
