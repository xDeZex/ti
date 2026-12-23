# Source me: . tools/dev/env.sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export ANDROID_HOME=$HOME/Android/Sdk
# Own adb server: another adb server may be running on the default port 5037.
export ANDROID_ADB_SERVER_PORT=5038
export GRADLE_OPTS="-Dorg.gradle.daemon=false"
export PATH=$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
