#!/bin/sh
# Fails if the play builds have what Google Play doesn't allow xenon, or lack
# the start after a restart or an update: run it after
# ./gradlew :app:assemblePlayDebug :watch:assemblePlayDebug. It reads each
# merged manifest, and the APK's code for an accessibility service, and that
# the APK has native libraries for ABIS (default arm64-v8a, which CI builds;
# for a release, ABIS="arm64-v8aarmeabi-v7a" for the app; the watch needs arm64-v8a).
set -eu
cd "$(dirname "$0")"
forbidden='USE_FULL_SCREEN_INTENT|MANAGE_EXTERNAL_STORAGE|READ_EXTERNAL_STORAGE|QUERY_ALL_PACKAGES|BIND_ACCESSIBILITY_SERVICE|REQUEST_INSTALL_PACKAGES|UPDATE_PACKAGES_WITHOUT_USER_ACTION|REQUEST_IGNORE_BATTERY_OPTIMIZATIONS|USE_EXACT_ALARM|specialUse|SPECIAL_USE|FOREGROUND_SERVICE_CAMERA'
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
	if grep -nE "$forbidden" "$manifest"; then
		echo "$module: the play manifest has the above" >&2
		failed=1
	fi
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
