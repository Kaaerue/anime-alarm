const fs = require("fs");
const path = require("path");

const rootDir = path.resolve(__dirname, "..");
const srcJavaDir = path.join(rootDir, "native-android", "java", "com", "kaaerue", "animealarm");
const destJavaDir = path.join(rootDir, "android", "app", "src", "main", "java", "com", "kaaerue", "animealarm");
const manifestPath = path.join(rootDir, "android", "app", "src", "main", "AndroidManifest.xml");

if (!fs.existsSync(manifestPath)) {
  console.error("AndroidManifest.xml tidak ditemukan. Jalankan 'npx cap add android' terlebih dahulu.");
  process.exit(1);
}

// 1. Salin semua file Java native ke proyek Android
fs.mkdirSync(destJavaDir, { recursive: true });
const javaFiles = fs.readdirSync(srcJavaDir).filter((f) => f.endsWith(".java"));
for (const file of javaFiles) {
  fs.copyFileSync(path.join(srcJavaDir, file), path.join(destJavaDir, file));
  console.log(`Copied native Java: ${file}`);
}

// 2. Patch AndroidManifest.xml secara idempoten
let manifest = fs.readFileSync(manifestPath, "utf8");

const permissionsBlock = `
    <!-- Native Anime Alarm Permissions -->
    <uses-permission android:name="android.permission.USE_EXACT_ALARM" />
    <uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
    <uses-permission android:name="android.permission.USE_FULL_SCREEN_INTENT" />
    <uses-permission android:name="android.permission.VIBRATE" />
`;

const componentsBlock = `
        <!-- Native Anime Alarm Components -->
        <activity
            android:name=".AlarmRingingActivity"
            android:exported="false"
            android:excludeFromRecents="true"
            android:launchMode="singleInstance"
            android:showWhenLocked="true"
            android:turnScreenOn="true"
            android:theme="@style/Theme.AppCompat.NoActionBar" />

        <service
            android:name=".AlarmRingingService"
            android:enabled="true"
            android:exported="false"
            android:foregroundServiceType="mediaPlayback" />

        <receiver
            android:name=".AlarmReceiver"
            android:enabled="true"
            android:exported="false" />

        <receiver
            android:name=".BootReceiver"
            android:enabled="true"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
            </intent-filter>
        </receiver>
`;

if (!manifest.includes('android.permission.USE_EXACT_ALARM')) {
  manifest = manifest.replace('<application', `${permissionsBlock}\n    <application`);
  console.log("Injected permissions into AndroidManifest.xml");
}

if (!manifest.includes('android:name=".AlarmRingingActivity"')) {
  manifest = manifest.replace('</application>', `${componentsBlock}\n    </application>`);
  console.log("Injected receivers, service, and ringing activity into AndroidManifest.xml");
}

fs.writeFileSync(manifestPath, manifest, "utf8");
console.log("Native Android AlarmManager setup completed successfully!");
