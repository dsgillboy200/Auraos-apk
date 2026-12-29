# AuraOS — Android + Samsung DeX Multi-WebView APK Wrapper

Ready-to-compile Kotlin Android wrapper for **AuraOS** (`https://dsgillboy200.github.io/index.html`) with **Samsung DeX desktop support** and a **dual-layer native WebView overlay** that bypasses iframe `X-Frame-Options` / `CSP` restrictions with persistent logins.

## Features
- **Main WebView:** Loads `https://dsgillboy200.github.io/index.html` with JS, DOM Storage, persistent Cookies (`CookieManager`), file chooser (`onShowFileChooser`), camera/mic permission forwarding, back-button history, and DeX Desktop User-Agent toggle.
- **Native Overlay Browser (`window.AuraNative`):**
  - `window.AuraNative.openInApp(url, title)` — Opens HTTPS sites (Google, YouTube, Instagram, Facebook, X, WhatsApp Web, Gmail, etc.) inside a real native Android WebView overlay with a slim top bar (Back, Forward, Reload, Desktop/Mobile UA toggle, Open External, Close `×`).
  - `window.AuraNative.closeOverlay()` — Closes overlay cleanly.
  - `window.AuraNative.isDexMode()` — Detects Samsung DeX / desktop mode safely.
  - `window.AuraNative.toggleDesktopUA()` — Toggles Desktop/Mobile User-Agent and reloads.
- **Automatic Popup Handling:** Intercepts `target="_blank"` / `onCreateWindow` links and routes HTTPS URLs directly into the overlay.
- **Security:** `usesCleartextTraffic="false"`, strict `https://` validation inside `openInApp` (blocks `javascript:`, `file:`, `data:`, `content:` schemes), and safe external intent handling for `tel:`, `mailto:`, etc.
- **Samsung DeX Ready:** `resizeableActivity="true"`, `configChanges` prevents reloads when rotating or entering/exiting DeX, freeform window sizing metadata (`1280dp × 800dp` default).

---

## Path A — Phone Only (No PC Needed via GitHub Actions)
1. Unzip `AuraOS-Android-DeX-Project.zip` on your phone (or use GitHub mobile/web upload).
2. Create a **new GitHub repository** (for example `auraos-dex-apk`).
3. Upload all project files **including `.github/workflows/build-apk.yml`** to the root of the repo.
4. Open the **Actions** tab on GitHub → select **Build AuraOS DeX Debug APK** → click **Run workflow** (or wait for the automatic push build).
5. When the green checkmark appears, scroll to **Artifacts** → download **`AuraOS-DeX-Debug-APK`**.
6. Unzip it to get `app-debug.apk` and install on your Samsung phone / DeX (allow "Install unknown apps" once for your browser/Files app).

## Path B — PC (Android Studio)
1. Unzip `AuraOS-Android-DeX-Project.zip`.
2. Open the folder in **Android Studio**.
3. Wait for Gradle Sync to finish (uses `compileSdk 35`, `targetSdk 35`, `minSdk 26`, JDK 17).
4. Connect your Samsung phone (USB Debugging ON) and click **Run ▶** (or **Build → Build Bundle(s) / APK(s) → Build APK(s)**).

## AuraOS Browser Hub JS Hook Example
```js
function openBrowserSite(url, title) {
  if (window.AuraNative && typeof window.AuraNative.openInApp === 'function') {
    window.AuraNative.openInApp(url, title || 'Browser');
  } else {
    window.open(url, '_blank', 'noopener');
  }
}
```

## Important Note About Google OAuth Inside WebViews
Google blocks some **Google Sign-In / OAuth** flows inside embedded Android WebViews (`disallowed_useragent` policy). For **YouTube Private Draft Upload** or sensitive Google Account sign-ins, tap the **Open External** icon in the overlay top bar to use **Chrome / Samsung Internet** (or use a Chrome Custom Tab). Regular browsing, persistent cookies, and most web apps work directly inside the native overlay.
