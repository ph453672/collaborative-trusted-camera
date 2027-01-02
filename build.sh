#!/usr/bin/env bash
set -Eeuo pipefail

cd "$(dirname "$(readlink -f "$0")")"
[[ -f .env ]] || { echo "Copy .env.example to .env first" >&2; exit 1; }
set -a; . ./.env; set +a

usage() {
    cat <<USAGE
Usage: $0 <command>

  test      Run all tests that need no phone
  keys      Create the CA, server and app keys in keys/ and enter them in the sources
  server    Build the server and restart it if it is running
  viewer    Build the website
  apk       Build the signed app: dist/apk/ctc.apk
  apk-test  Build a test app for measurements: dist/ctc-test.apk
            CAPTURE_FROM_STREAM=off    single photos instead of a frame of the camera stream
            SHUTTER_COMPENSATION=off   with single photos: no compensation of the shutter latency
            PARALLEL_ROLES=off         either witness or prover, never both at once
            PROOF_INTERVAL_S=30        seconds between two proof requests
  simulate  Run two simulated phones against the running server, from login to published scene
            (writes to the blockchain, about 0.04 POL)
USAGE
}

in_builder() {
    docker build -q -t ctc-builder --build-arg BUILD_UID="$(id -u)" --build-arg BUILD_GID="$(id -g)" builder > /dev/null
    docker run --rm --name ctc-builder --memory 5g \
        -v "$PWD:/workspace" -v ctc-gradle:/home/builder/.gradle \
        -e GOOGLE_MAPS_KEY -e SERVER_KEYSTORE_PASSWORD -e APP_KEYSTORE_PASSWORD \
        -e APP_VERSION_CODE -e APP_VERSION_NAME -e TEST_BUILD \
        -e CAPTURE_FROM_STREAM -e SHUTTER_COMPENSATION -e PARALLEL_ROLES -e PROOF_INTERVAL_S \
        -e UPLOAD_STORE_FILE -e UPLOAD_STORE_PASSWORD -e UPLOAD_KEY_ALIAS -e UPLOAD_KEY_PASSWORD \
        -e CTC_TEST_USERS -e ATTESTATION_TEST_DIR \
        ctc-builder "$@"
}

gradle() {
    in_builder ./gradlew --no-daemon --console=plain "$@"
}

install_file() {
    mkdir -p "$(dirname "$2")"
    cp "$1" "$2.new"
    mv "$2.new" "$2"
}

apk() {
    export APP_VERSION_CODE="$(($(date +%s) / 60))"
    export APP_VERSION_NAME="$(date +%Y.%m.%d-%H%M)${TEST_BUILD:+-test}"
    export UPLOAD_STORE_FILE=/workspace/keys/app.p12 UPLOAD_KEY_ALIAS=ctc
    export UPLOAD_STORE_PASSWORD="$APP_KEYSTORE_PASSWORD" UPLOAD_KEY_PASSWORD="$APP_KEYSTORE_PASSWORD"

    gradle :app:assembleRelease
    install_file app/build/outputs/apk/release/app-release.apk "$1"
    echo "==> $1, version $APP_VERSION_NAME"
}

server() {
    gradle :api:bootJar
    install_file api/build/libs/api-0.0.1-SNAPSHOT.jar dist/server/api.jar
    [[ -z "$(docker ps -q --filter name='^ctc-api$')" ]] || docker restart ctc-api > /dev/null
}

viewer() {
    mkdir -p dist/viewer
    docker run --rm --name ctc-viewer-builder --memory 3g -u "$(id -u):$(id -g)" \
        -v "$PWD/web:/source:ro" -v "$PWD/dist/viewer:/target" \
        -e GOOGLE_MAPS_KEY -e HOME=/tmp -e NG_CLI_ANALYTICS=false \
        node:22-slim sh -euc '
            cp -r /source /tmp/viewer && cd /tmp/viewer
            sed -i "s/GOOGLE_MAPS_KEY/$GOOGLE_MAPS_KEY/" src/environments/environment.ts
            npm ci --no-audit --no-fund
            npm run build
            find /target -mindepth 1 -delete
            cp -r dist/viewer/browser/. /target/'
}

start_api() {
    docker compose -f docker-compose.yml "$@" up -d --no-deps --wait ctc-api
}

simulate() {
    CTC_TEST_USERS="$(in_builder python3 -c '
import json
users = json.load(open("keys/cc-users-0.json"))["users"][:2]
print(",".join(u["username"] + ":" + u["credentials"][0]["value"] for u in users))')"
    export CTC_TEST_USERS ATTESTATION_TEST_DIR=/workspace/keys/simulation

    [[ -f keys/simulation/root.pem ]] || in_builder bash -euc '
        mkdir -p keys/simulation
        openssl ecparam -genkey -name prime256v1 -noout | openssl pkcs8 -topk8 -nocrypt -out keys/simulation/root.key
        openssl req -x509 -new -key keys/simulation/root.key -days 3650 -subj "/CN=CTC Simulation" -out keys/simulation/root.pem'

    # The server accepts simulated phones only until this script ends
    trap 'start_api' EXIT
    start_api -f docker-compose.simulation.yml
    gradle :api:test --tests '*SimulatedPhonesTest' --rerun --info \
        | grep --line-buffered -E '^ *==>|FAILED|PASSED|SKIPPED|Error|^BUILD|^e: '
}

case "${1:-}" in
    test) gradle :shared:test :api:test :app:testReleaseUnitTest ;;
    keys) in_builder bash builder/generate-keys.sh ;;
    server | viewer | simulate) "$1" ;;
    apk) apk dist/apk/ctc.apk ;;
    apk-test) TEST_BUILD=on; export TEST_BUILD; apk dist/ctc-test.apk ;;
    *) usage; exit 1 ;;
esac
