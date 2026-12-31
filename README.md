# NearConnect

Nearby Bluetooth Low Energy (BLE) discovery and mutual-consent Instagram handle exchange app.

## Project Structure

- `nearconnect-backend/` — Spring Boot 3 (Java 17+) REST API + Flyway + PostgreSQL + Firebase Admin SDK
- `nearconnect-app/` — Flutter mobile app (Android first, iOS-ready)
- `docker-compose.yml` — Local PostgreSQL 16 database

---

## 1. Start PostgreSQL & Spring Boot Backend

1. Start PostgreSQL:
   ```powershell
   docker compose up -d
   ```
2. Set optional environment variables (required for full Google OAuth audience check and FCM push):
   - `GOOGLE_CLIENT_IDS` — Comma-separated Google OAuth Client IDs (from Google Cloud / Firebase)
   - `FIREBASE_CREDENTIALS_PATH` — Path to Firebase service account JSON
   - `JWT_SECRET` — Random 64+ byte string for production
3. Run the backend:
   ```powershell
   mvn -f nearconnect-backend\pom.xml spring-boot:run
   ```
   The API listens on `0.0.0.0:8080`. Find your PC's local Wi-Fi IPv4 address using `ipconfig` (e.g. `192.168.1.50`).

---

## 2. Configure & Run Flutter App on Two Real Android Phones

1. Install Flutter SDK if not already installed, and inside `nearconnect-app/` run:
   ```powershell
   flutter create . --platforms=android,ios --org=com.nearconnect
   flutter pub get
   ```
   *(Running `flutter create .` generates Gradle wrapper/iOS runner boilerplate while preserving our `lib/`, `pubspec.yaml`, `AndroidManifest.xml`, and `Info.plist` — or review diffs if prompted).*
2. Add your `google-services.json` (downloaded from Firebase Console for package `com.nearconnect.nearconnect_app`) into `nearconnect-app/android/app/google-services.json`, and uncomment `id("com.google.gms.google-services")` in `nearconnect-app/android/app/build.gradle.kts`.
3. Enable **USB Debugging** on **Phone A** and **Phone B**, connect both to the same Wi-Fi as your PC, and run:
   ```powershell
   flutter run --dart-define=API_BASE_URL=http://<YOUR_PC_IP>:8080 --dart-define=GOOGLE_SERVER_CLIENT_ID=<YOUR_WEB_CLIENT_ID> -d <DEVICE_ID_A>
   flutter run --dart-define=API_BASE_URL=http://<YOUR_PC_IP>:8080 --dart-define=GOOGLE_SERVER_CLIENT_ID=<YOUR_WEB_CLIENT_ID> -d <DEVICE_ID_B>
   ```

---

## 3. Two-Phone Testing Checklist

1. **Onboarding & Privacy**: Sign in with two different Google accounts, confirm 18+, enter display names and Instagram usernames.
2. **BLE Discovery (Screen On & Screen Off)**: Turn **Discoverable** ON on both phones. Verify both display names appear with `Near`/`Far` distance, and turn both screens off for 1–2 minutes to confirm the Android foreground service keeps discovery active.
3. **BLE Packet Privacy**: Scan with a generic BLE inspector (e.g., *nRF Connect*) and verify only the Service UUID and a random 6-byte hex ID appear—no names or Instagram handles.
4. **Mutual Consent Flow**: Tap **Connect** on Phone A → verify Phone B gets the push notification with **Accept** and **Decline** → tap **Accept** → verify both phones reveal the Instagram username and **Open Instagram** opens `https://instagram.com/<username>`.
5. **Safety**: Test **Block**, **Report**, hourly request limit (10/hr → HTTP `429`), and **Delete Account**.
