#!/bin/sh
# Fails if the play builds have what Google Play doesn't allow xenon, or lack
# the start after a restart or an update: run it after
# ./gradlew :app:assemblePlayDebug :watch:assemblePlayDebug. It reads each
# merged manifest, and the APK's code for an accessibility service, and that
# the APK has native libraries for ABIS (default arm64-v8a, which CI builds;
# for a release, ABIS="arm64-v8aarmeabi-v7a" for the app; the watch needs arm64-v8a).
# Files come only from folders the person picks and the photo picker, so no storage or media permission.
# docs/play-declarations.md has the Play Console declaration for each kept type and permission.
set -eu
cd "$(dirname "$0")"
forbidden='USE_FULL_SCREEN_INTENT|MANAGE_EXTERNAL_STORAGE|READ_EXTERNAL_STORAGE|WRITE_EXTERNAL_STORAGE|READ_MEDIA_|QUERY_ALL_PACKAGES|BIND_ACCESSIBILITY_SERVICE|REQUEST_INSTALL_PACKAGES|UPDATE_PACKAGES_WITHOUT_USER_ACTION|REQUEST_IGNORE_BATTERY_OPTIMIZATIONS|USE_EXACT_ALARM|BIND_VPN_SERVICE'
required='RECEIVE_BOOT_COMPLETED MY_PACKAGE_REPLACED'
failed=0
abis=${ABIS:-arm64-v8a}
for module in app watch; do
	manifest=$(find "$module/build/intermediates/merged_manifest/playDebug" -name AndroidManifest.xml 2>/dev/null | head -n 1)
	apk=$(find "$module/build/outputs/apk/play/debug" -name '*.apk' 2>/dev/null | head -n 1)
	if [ -z "$manifest" ] || [ -z "$apk" ]; then
		echo "$module: build its play debug app first" >&2
		exit 2
	fi
	# Each foreground service type has its own Play Console declaration and video.
	if [ "$module" = app ]; then
		types='connectedDevice mediaProjection microphone'
		banned="$forbidden|ACCESS_BACKGROUND_LOCATION|BODY_SENSORS|android\.permission\.health\."
	else
		types='connectedDevice microphone'
		# heart_rate and steps read the watch's sensors only while asked; nothing in the background.
		banned="$forbidden|ACCESS_BACKGROUND_LOCATION|BODY_SENSORS_BACKGROUND"
	fi
	if grep -oE 'android\.permission\.health\.[A-Z_]+' "$manifest" | grep -v 'READ_HEART_RATE$'; then
		echo "$module: the play manifest has the above health permissions" >&2
		failed=1
	fi
	if grep -nE "$banned" "$manifest"; then
		echo "$module: the play manifest has the above" >&2
		failed=1
	fi
	allowed=FOREGROUND_SERVICE
	for type in $types; do
		allowed="$allowed $(echo "FOREGROUND_SERVICE_$type" | sed 's/\([a-z]\)\([A-Z]\)/\1_\2/g' | tr '[:lower:]' '[:upper:]')"
	done
	for found in $(grep -oE 'foregroundServiceType="[^"]*"' "$manifest" | cut -d'"' -f2 | tr '|' '\n' | sort -u); do
		if ! echo " $types " | grep -q " $found "; then
			echo "$module: the play manifest has the foreground service type $found" >&2
			failed=1
		fi
	done
	for found in $(grep -oE 'android\.permission\.FOREGROUND_SERVICE[A-Z_]*' "$manifest" | sed 's/.*\.//' | sort -u); do
		if ! echo " $allowed " | grep -q " $found "; then
			echo "$module: the play manifest has $found" >&2
			failed=1
		fi
	done
	for need in $required; do
		if ! grep -q "$need" "$manifest"; then
			echo "$module: the play manifest lacks $need" >&2
			failed=1
		fi
	done
	for abi in $([ "$module" = app ] && echo "$abis" || echo arm64-v8a); do
		if ! unzip -l "$apk" "lib/$abi/*" | grep -q "lib/$abi/"; then
			echo "$module: the APK has no libraries for $abi" >&2
			failed=1
		fi
	done
	unzip -l "$apk" 'lib/*' | grep -oE 'lib/[^/]+/' | sort | uniq -c
	if unzip -p "$apk" 'classes*.dex' | grep -aoE 'ScreenService|Landroid/accessibilityservice/AccessibilityService;' | sort -u | grep .; then
		echo "$module: the play app's code has the above" >&2
		failed=1
	fi
done
exit $failed
