# Folio

Private, offline-first Android document reader, instant full-text search engine, editor, and format converter for PDF, Word (`.docx`), Text, Markdown, CSV, HTML, RTF, ODT, EPUB, and scanned images (via bundled offline Tesseract OCR).

Ships with **zero Google Play Services** and **zero internet permissions**, so it works on standard Android and Huawei / GMS-free devices alike.

## Building with GitHub Actions

A workflow is preconfigured at `.github/workflows/build-android.yml`. It runs automatically on every push to `main`/`master` and can also be triggered manually from the **Actions** tab (**Build Folio Android App** → **Run workflow**).

### 1. Ready-to-Install Debug APK (No setup required)
Every workflow run builds and uploads **`Folio-debug-apk`** under the run's **Artifacts** section. Download, unzip, and install it directly on any Android or Huawei phone.

### 2. Optional Signed Release APK & AAB (Play Store / Huawei AppGallery)
To also generate signed release builds (`Folio-release-apk` and `Folio-release-aab`), add these three repository secrets under **Settings → Secrets and variables → Actions**:

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded contents of your upload keystore (`.jks` with alias `upload`) |
| `STORE_PASSWORD` | Your keystore password |
| `KEY_PASSWORD` | Your key password |

Once those secrets are set, the workflow automatically produces both signed release APK and AAB artifacts alongside the debug APK.
