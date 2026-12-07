#!/usr/bin/env bash

# Source this from an Actions step so adb and the cleanup trap remain in scope.
azmusic_avd="$1"
azmusic_emulator_log="$2"
export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$RUNNER_TEMP/android-sdk}}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
mkdir -p "$ANDROID_HOME/cmdline-tools"

azmusic_sdkmanager="$(find "$ANDROID_HOME/cmdline-tools" -path '*/bin/sdkmanager' -type f | sort -V | tail -1)"
if [ -z "$azmusic_sdkmanager" ]; then
    azmusic_cli_zip="$RUNNER_TEMP/azmusic-android-cli.zip"
    curl --fail --location --silent --show-error --retry 3 \
        https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip -o "$azmusic_cli_zip"
    printf '%s  %s\n' '004febf4fc1c08a429c3a8bb9811ce5b48c69652' "$azmusic_cli_zip" | sha1sum --check --status
    mkdir -p "$RUNNER_TEMP/azmusic-android-cli"
    unzip -q "$azmusic_cli_zip" -d "$RUNNER_TEMP/azmusic-android-cli"
    mv "$RUNNER_TEMP/azmusic-android-cli/cmdline-tools" "$ANDROID_HOME/cmdline-tools/azmusic-ci"
    azmusic_sdkmanager="$ANDROID_HOME/cmdline-tools/azmusic-ci/bin/sdkmanager"
fi

export PATH="$(dirname "$azmusic_sdkmanager"):$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
sudo chown "$USER" /dev/kvm
(set +o pipefail; yes | "$azmusic_sdkmanager" --sdk_root="$ANDROID_HOME" --licenses > /dev/null)
"$azmusic_sdkmanager" --sdk_root="$ANDROID_HOME" "platform-tools" "emulator" "system-images;android-34;default;x86_64"
printf 'no\n' | avdmanager create avd --name "$azmusic_avd" --package "system-images;android-34;default;x86_64" --force
emulator -avd "$azmusic_avd" -no-window -no-snapshot -no-audio -no-boot-anim -gpu swiftshader_indirect \
    > "$azmusic_emulator_log" 2>&1 &
azmusic_emulator_pid=$!
export ANDROID_SERIAL=emulator-5554
trap 'adb emu kill >/dev/null 2>&1 || kill "$azmusic_emulator_pid" 2>/dev/null || true' EXIT
adb start-server
for ((azmusic_attempt=0; azmusic_attempt < 90; azmusic_attempt++)); do
    if ! kill -0 "$azmusic_emulator_pid" 2>/dev/null; then break; fi
    if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; then
        adb shell input keyevent 82
        return 0
    fi
    sleep 3
done
tail -60 "$azmusic_emulator_log"
return 1
