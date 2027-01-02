FROM eclipse-temurin:17-jdk-noble

RUN apt-get update \
    && apt-get install -y --no-install-recommends openssl python3 unzip \
    && rm -rf /var/lib/apt/lists/*

ENV ANDROID_HOME=/opt/android-sdk

ARG CMDLINE_TOOLS=commandlinetools-linux-17093898_latest.zip
ARG CMDLINE_TOOLS_SHA1=004febf4fc1c08a429c3a8bb9811ce5b48c69652

RUN curl -fsSL -o /tmp/tools.zip "https://dl.google.com/android/repository/${CMDLINE_TOOLS}" \
    && echo "${CMDLINE_TOOLS_SHA1}  /tmp/tools.zip" | sha1sum -c - \
    && mkdir -p "$ANDROID_HOME/cmdline-tools" \
    && unzip -q /tmp/tools.zip -d "$ANDROID_HOME/cmdline-tools" \
    && mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest" \
    && rm /tmp/tools.zip

RUN yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses > /dev/null \
    && "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" \
        "platforms;android-36" "build-tools;35.0.0" "platform-tools"

ARG BUILD_UID=1000
ARG BUILD_GID=1000
ENV HOME=/home/builder GRADLE_USER_HOME=/home/builder/.gradle
RUN mkdir -p /home/builder/.gradle /home/builder/.android \
    && chown -R "$BUILD_UID:$BUILD_GID" /home/builder "$ANDROID_HOME"
USER $BUILD_UID:$BUILD_GID

WORKDIR /workspace
