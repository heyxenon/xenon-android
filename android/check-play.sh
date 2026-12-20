#!/bin/sh
# Fails if the play builds have what Google Play doesn't allow xenon: run it
# after ./gradlew :app:assemblePlayDebug :watch:assemblePlayDebug. It reads
# each merged manifest, and the APK's code for an accessibility service.
set -eu
cd "$(dirname "$0")"
forbidden='MANAGE_EXTERNAL_STORAGE|READ_EXTERNAL_STORAGE|QUERY_ALL_PACKAGES|BIND_ACCESSIBILITY_SERVICE|REQUEST_INSTALL_PACKAGES|UPDATE_PACKAGES_WITHOUT_USER_ACTION|REQUEST_IGNORE_BATTERY_OPTIMIZATIONS|USE_EXACT_ALARM|USE_FULL_SCREEN_INTENT|REMOTE_MESSAGING|remoteMessaging|specialUse|SPECIAL_USE|FOREGROUND_SERVICE_CAMERA'
failed=0
for module in app watch; do
	manifest=$(find "$module/build/intermediates/merged_manifest/playDebug" -name AndroidManifest.xml 2>/dev/null | head -n 1)
	apk=$(find "$module/build/outputs/apk/play/debug" -name '*.apk' 2>/dev/null | head -n 1)
	if [ -z "$manifest" ] || [ -z "$apk" ]; then
		echo "$module: build its play debug app first" >&2
		exit 2
	fi
	if grep -nE "$forbidden" "$manifest"; then
		echo "$module: the play manifest has the above" >&2
		failed=1
	fi
	if unzip -p "$apk" 'classes*.dex' | grep -aoE 'ScreenService|Landroid/accessibilityservice/AccessibilityService;' | sort -u | grep .; then
		echo "$module: the play app's code has the above" >&2
		failed=1
	fi
done
exit $failed
