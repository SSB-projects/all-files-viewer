# AllView — Lightweight All-in-One Android File Viewer

## Supported Formats
- **PDF** (`.pdf`) — Native Android `PdfRenderer` with pinch-to-zoom
- **Office** (`.docx`, `.xlsx`, `.pptx`) — Fast offline XML-to-HTML viewer
- **Data** (`.csv`, `.parquet`) — Scrollable 2D table & Parquet schema/metadata viewer
- **Text & Code** (`.txt`, `.md`, `.json`, `.xml`, `.log`, etc.) — Line-numbered text viewer
- **Images** (`.jpg`, `.png`, `.webp`, etc.) — Zoomable image viewer

## Features
- **Open With -> Always**: Registered in Android's system file chooser.
- **In-App Default App Router**: Tap the **Open In** icon in the top bar to set whether a specific file extension always opens in AllView or forwards directly to another installed app.

## How to Build Your Free `.apk` with GitHub Actions
1. Create a new repository on GitHub.
2. Upload all files from this zip to the repository (make sure `.github/workflows/build-apk.yml` is included).
3. Go to the **Actions** tab in your GitHub repository.
4. Wait ~2 minutes for **Build AllView APK** to finish with a green checkmark.
5. Click the completed run and download **AllView-debug-apk** under **Artifacts**.
6. Unzip and install `app-debug.apk` on your Android phone.
